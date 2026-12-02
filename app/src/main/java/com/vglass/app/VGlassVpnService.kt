package com.vglass.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log

/**
 * Real system VPN service, powered by the vglasscore AAR (sing-box).
 *
 * v0.2: establishes a real TUN, hands its fd to the core, and the core
 * routes everything through the selected server. Outbound sockets are
 * protected via the core's protect callback so traffic doesn't loop.
 */
class VGlassVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.vglass.app.CONNECT"
        const val ACTION_DISCONNECT = "com.vglass.app.DISCONNECT"
        const val EXTRA_NAME = "server_name"
        const val EXTRA_CONFIG = "config_json"
        const val NOTIF_ID = 1001
        const val CHANNEL_ID = "vglass_vpn"
        @Volatile var running = false
        @Volatile var connectedSince = 0L
        @Volatile var serverName = ""
        @Volatile var lastError = ""
    }

    private var tun: ParcelFileDescriptor? = null
    private var rawFd: Int = -1

    override fun onCreate() {
        super.onCreate()
        CoreBridge.init { fd ->
            try { protect(fd) } catch (_: Exception) { }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                stopVpn()
                return START_NOT_STICKY
            }
            ACTION_CONNECT -> {
                serverName = intent.getStringExtra(EXTRA_NAME) ?: ""
                val config = intent.getStringExtra(EXTRA_CONFIG).orEmpty()
                if (config.isBlank()) {
                    lastError = "empty config"
                    stopVpn()
                    return START_NOT_STICKY
                }
                Thread { startVpn(config) }.start()
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startVpn(config: String) {
        lastError = ""
        try { CoreBridge.stop() } catch (_: Exception) { } // clean slate
        try { CoreBridge.stop() } catch (_: Exception) { }
        createChannel()
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("VGlass connected")
            .setContentText(serverName.ifBlank { "VPN is on" })
            .setSmallIcon(android.R.drawable.presence_online)
            .setContentIntent(pi)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        try {
            val builder = Builder()
                .addAddress("10.8.0.2", 32)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("8.8.8.8")
                .addDnsServer("1.1.1.1")
                .setSession("VGlass")
                .setConfigureIntent(pi)
            tun = builder.establish() ?: throw IllegalStateException("establish() returned null")
            rawFd = tun!!.detachFd()
            val err = CoreBridge.start(config, rawFd)
            if (err.isNotEmpty()) throw IllegalStateException(err)
            running = true
            connectedSince = System.currentTimeMillis()
            Log.i("VGlass", "core started for $serverName")
        } catch (e: Exception) {
            lastError = e.message ?: e.toString()
            Log.e("VGlass", "core start failed", e)
            closeRawFd()
            stopVpn()
        }
    }

    private fun closeRawFd() {
        try {
            if (rawFd >= 0) ParcelFileDescriptor.adoptFd(rawFd).close()
        } catch (_: Exception) { }
        rawFd = -1
    }

    private fun stopVpn() {
        try { CoreBridge.stop() } catch (_: Exception) { }
        closeRawFd()
        try { tun?.close() } catch (_: Exception) { }
        tun = null
        running = false
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) { }
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL_ID, "VGlass VPN", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NotificationManager::class.java))?.createNotificationChannel(ch)
        }
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }
}
