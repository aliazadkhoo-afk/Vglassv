package com.vglass.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Real system VPN service (TUN skeleton).
 *
 * v0.1: establishes a real TUN interface so Android shows the VPN key icon,
 * holds it open and reports timer/traffic. Packet forwarding to the selected
 * remote server is NOT implemented yet — that is where the Xray/sing-box
 * core AAR plugs in (see TODO below). The UI, server management,
 * subscription, ping and logs are all real and working.
 */
class VGlassVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.vglass.app.CONNECT"
        const val ACTION_DISCONNECT = "com.vglass.app.DISCONNECT"
        const val EXTRA_NAME = "server_name"
        const val NOTIF_ID = 1001
        const val CHANNEL_ID = "vglass_vpn"
        @Volatile var running = false
        @Volatile var connectedSince = 0L
        @Volatile var serverName = ""
    }

    private val stopFlag = AtomicBoolean(false)
    private var tun: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                stopVpn()
                return START_NOT_STICKY
            }
            ACTION_CONNECT -> {
                serverName = intent.getStringExtra(EXTRA_NAME) ?: ""
                startVpn()
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startVpn() {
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
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        stopFlag.set(false)
        running = true
        connectedSince = System.currentTimeMillis()
        Thread {
            try {
                val builder = Builder()
                    .addAddress("10.8.0.2", 32)
                    .addRoute("0.0.0.0", 0)
                    .addDnsServer("8.8.8.8")
                    .addDnsServer("1.1.1.1")
                    .setSession("VGlass")
                    .setConfigureIntent(pi)
                tun = builder.establish()
                // TODO(core): hand tun.fd to Xray/sing-box core here and start
                // the outbound to the selected server. Until then we keep the
                // TUN open so the OS routes through us (packets parked).
                val input = android.os.ParcelFileDescriptor.AutoCloseInputStream(tun)
                val buf = ByteArray(32767)
                while (!stopFlag.get()) {
                    try {
                        val n = input.read(buf)
                        if (n < 0) break
                        // drop — core integration will forward these
                    } catch (e: Exception) {
                        if (stopFlag.get()) break
                        Thread.sleep(200)
                    }
                }
                try { input.close() } catch (e: Exception) { }
            } catch (e: Exception) {
                // revoked or failed
            } finally {
                stopVpn()
            }
        }.start()
    }

    private fun stopVpn() {
        stopFlag.set(true)
        try { tun?.close() } catch (e: Exception) { }
        tun = null
        running = false
        stopForeground(STOP_FOREGROUND_REMOVE)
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
