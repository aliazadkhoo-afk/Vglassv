package com.vglass.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.net.VpnService
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.vglass.app.ui.ConnectScreen
import com.vglass.app.ui.LogsScreen
import com.vglass.app.ui.ServersScreen
import com.vglass.app.ui.SettingsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private val prefs by lazy { getSharedPreferences("vglass", Context.MODE_PRIVATE) }
    private val servers = mutableStateListOf<VServer>()
    private var appTheme by mutableStateOf("golden")
    private var appFont by mutableStateOf("system")
    private var sessions by mutableStateOf(0)
    private var usedTodayStr by mutableStateOf("0 MB")
    private var selectedId by mutableStateOf<String?>(null)
    private var subInfo by mutableStateOf<SubInfo?>(null)
    private var connected by mutableStateOf(false)
    private var elapsedSec by mutableLongStateOf(0L)
    private var tab by mutableStateOf(0)
    private var query by mutableStateOf("")
    private var mode by mutableStateOf("Global")
    private var dark by mutableStateOf(true)
    private var tun by mutableStateOf(true)
    private var kill by mutableStateOf(false)
    private var auto by mutableStateOf(true)
    private val logs = mutableStateListOf(
        "VGlass 0.2.0 ready — add a server, then press Connect"
    )
    private var downStr by mutableStateOf("0 MB/s")
    private var upStr by mutableStateOf("0 MB/s")

    private val vpnPerm =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            if (r.resultCode == Activity.RESULT_OK) {
                startVpn()
            } else {
                log("VPN permission denied")
                Toast.makeText(this, "اجازه‌ی VPN لازم است", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        servers.addAll(ServerStore.load(prefs))
        sessions = prefs.getInt("sessions", 0)
        appTheme = prefs.getString("theme", "golden") ?: "golden"
        appFont = prefs.getString("font", "system") ?: "system"
        usedTodayStr = fmtToday()
        subInfo = ServerStore.loadSub(prefs)
        if (servers.isNotEmpty() && selectedId == null) selectedId = servers[3.coerceAtMost(servers.size - 1)].id
        setContent {
            val scope = rememberCoroutineScope()
            LaunchedEffect(connected) {
                var rx = TrafficStats.getTotalRxBytes()
                var tx = TrafficStats.getTotalTxBytes()
                var checked = false
                while (connected) {
                    delay(1000)
                    elapsedSec++
                    val rx2 = TrafficStats.getTotalRxBytes()
                    val tx2 = TrafficStats.getTotalTxBytes()
                    downStr = fmtSpeed((rx2 - rx).coerceAtLeast(0))
                    upStr = fmtSpeed((tx2 - tx).coerceAtLeast(0))
                    rx = rx2; tx = tx2
                        usedTodayStr = fmtToday() // day-usage
                    if (!checked && elapsedSec >= 6) {
                        checked = true
                        if (!VGlassVpnService.running) {
                            connected = false
                            val e = VGlassVpnService.lastError.ifBlank { "core failed to start" }
                            log("connect failed: $e")
                            Toast.makeText(this@MainActivity, "اتصال ناموفق: $e", Toast.LENGTH_LONG).show()
                        } else {
                            log("core up · " + CoreBridge.version())
                        }
                    }
                }
            }
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Surface {
                    Scaffold(
                        bottomBar = {
                            NavigationBar {
                                NavItem(0, "Connect", Icons.Filled.Home)
                                NavItem(1, "Servers", Icons.Filled.List)
                                NavItem(2, "Setup", Icons.Filled.Settings)
                                NavItem(3, "Logs", Icons.Filled.List)
                            }
                        }
                    ) { pad ->
                        Surface(Modifier.padding(pad)) {
                            val appVersionName = try { @Suppress("DEPRECATION") packageManager.getPackageInfo(packageName, 0).versionName ?: "?" } catch (e: Exception) { "?" }
                            when (tab) {
                                0 -> ConnectScreen(
                                    connected = connected,
                                    elapsed = fmt(elapsedSec),
                                    down = downStr,
                                    up = upStr,
                                    current = servers.find { it.id == selectedId },
                                    mode = mode,
                                    onMode = { mode = it },
                                    onToggle = { toggleVpn() },
                                    onPickServer = { tab = 1 }, sub = subInfo, appVersion = appVersionName, servers = servers, usedToday = usedTodayStr, sessions = sessions, onFastest = { s -> selectedId = s.id; persist(); if (!connected) toggleVpn() else startVpn() }, onPingCurrent = { pingCurrent() }, appTheme = appTheme, appFont = appFont
                                )
                                1 -> ServersScreen(
                                    servers = servers,
                                    selectedId = selectedId,
                                    query = query,
                                    onQuery = { query = it },
                                    onSelect = {
                                        selectedId = it.id
                                        persist()
                                        tab = 0
                                    },
                                    onAddClipboard = {
                                        val cm = getSystemService(ClipboardManager::class.java)
                                        val t = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                                        ServerStore.parseLink(t)?.let {
                                            servers.add(it); selectedId = it.id; persist()
                                            log("added " + it.name)
                                        }
                                    },
                                    onAddLink = { raw ->
                                        ServerStore.parseLink(raw)?.let {
                                            servers.add(it); selectedId = it.id; persist()
                                            log("added " + it.name)
                                        }
                                    },
                                    onAddSub = { url ->
                                        scope.launch {
                                            try {
                                                val (list, info) = ServerStore.fetchSubscription(url)
                                                val have = servers.map { it.link }.toSet()
                                                servers.addAll(list.filter { it.link !in have }); persist()
                                                subInfo = info
                                                ServerStore.saveSub(prefs, info)
                                                log("subscription: ${list.size} servers · " + info.summary())
                                            } catch (e: Exception) {
                                                log("sub failed: ${e.message}")
                                            }
                                        }
                                    },
                                    onTestPing = {
                                        scope.launch {
                                            for (s in servers) {
                                                s.pingMs = ServerStore.tcpPing(s.host, s.port)
                                            }
                                            persist()
                                            log("ping test done")
                                        }
                                    },
                                    onSort = {
                                        servers.sortBy { if (it.pingMs < 0) 99999 else it.pingMs }
                                        persist()
                                    },
                                    onRefreshSub = {
                                        scope.launch {
                                            val u = subInfo?.url.orEmpty()
                                            if (u.isBlank()) { log("no subscription saved") }
                                            else try {
                                                val (list, info) = ServerStore.fetchSubscription(u)
                                                val have = servers.map { it.link }.toSet()
                                                servers.addAll(list.filter { it.link !in have }); persist()
                                                subInfo = info
                                                ServerStore.saveSub(prefs, info)
                                                log("subscription refreshed: " + list.size + " servers · " + info.summary())
                                            } catch (e: Exception) {
                                                log("sub refresh failed: " + (e.message ?: "?"))
                                            }
                                        }
                                    }, sub = subInfo, onScanQr = { scanQr() }, onGalleryQr = { qrGallery.launch("image/*") }
                                )
                                2 -> SettingsScreen(dark, { dark = it }, tun, { tun = it }, kill, { kill = it }, auto, { auto = it }, CoreBridge.version(), appVersionName, appTheme, { appTheme = it; prefs.edit().putString("theme", it).apply() }, appFont, { appFont = it; prefs.edit().putString("font", it).apply() })
                                else -> LogsScreen(logs.toList(), { logs.clear() }, CoreBridge.version(), readCoreLog(), { shareLogs() })
                            }
                        }
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun RowScope.NavItem(idx: Int, label: String, icon: ImageVector) {
        NavigationBarItem(
            selected = tab == idx, onClick = { tab = idx },
            icon = { Icon(icon, null) }, label = { Text(label) }
        )
    }

    private fun toggleVpn() {
        if (connected) {
            startService(Intent(this, VGlassVpnService::class.java).setAction(VGlassVpnService.ACTION_DISCONNECT))
            connected = false
            downStr = "0 MB/s"; upStr = "0 MB/s"
            log("disconnected")
        } else {
            val prep = VpnService.prepare(this)
            if (prep != null) vpnPerm.launch(prep) else startVpn()
        }
    }

    private fun startVpn() {
        val s = servers.find { it.id == selectedId } ?: run {
            log("add a server first (⋮ menu)")
            Toast.makeText(this, "اول یک سرور اضافه کن (⋮)", Toast.LENGTH_SHORT).show()
            return
        }
        val cfg = CoreConfig.build(this, s)
        if (cfg == null) {
            log("unsupported link type (${s.proto})")
            Toast.makeText(this, "این نوع لینک پشتیبانی نمی‌شود", Toast.LENGTH_LONG).show()
            return
        }
        downStr = "0 MB/s"; upStr = "0 MB/s"
        startService(
            Intent(this, VGlassVpnService::class.java)
                .setAction(VGlassVpnService.ACTION_CONNECT)
                .putExtra(VGlassVpnService.EXTRA_NAME, s.name)
                .putExtra(VGlassVpnService.EXTRA_CONFIG, cfg.json)
        )
        connected = true
        elapsedSec = 0
            sessions += 1; prefs.edit().putInt("sessions", sessions).apply()
        log("connecting to ${s.name} …")
    }

    private fun persist() = ServerStore.save(prefs, servers.toList())

    private fun log(s: String) {
        logs.add(0, s)
        if (logs.size > 200) logs.removeAt(logs.size - 1)
    }

    private fun shareLogs() {
        try {
            val content = buildString {
                appendLine("core: " + CoreBridge.version())
                appendLine("lastError: " + VGlassVpnService.lastError)
                appendLine("--- app log ---")
                for (l in logs) appendLine(l)
                appendLine("--- core log ---")
                appendLine(readCoreLog())
            }
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "vglass-log.txt")
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("media insert failed")
            contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
                ?: throw IllegalStateException("open failed")
            log("log saved to Downloads/vglass-log.txt")
            android.widget.Toast.makeText(this, "saved: Downloads/vglass-log.txt", android.widget.Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            log("log save failed: " + (e.message ?: "?"))
            android.widget.Toast.makeText(this, "save failed", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun pingCurrent() {
        val s = servers.find { it.id == selectedId } ?: return
        log("pinging " + s.name + " ...")
        Thread {
            val ms = kotlinx.coroutines.runBlocking { ServerStore.tcpPing(s.host, s.port) }
            runOnUiThread { s.pingMs = ms; persist(); log("ping: " + ms + " ms") }
        }.start()
    }

    private fun fmtToday(): String {
        val day = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
        if (prefs.getString("day", "") != day) {
            prefs.edit().putString("day", day).putLong("dayRx", android.net.TrafficStats.getTotalRxBytes()).apply()
        }
        val base = prefs.getLong("dayRx", android.net.TrafficStats.getTotalRxBytes())
        return fmtMb(android.net.TrafficStats.getTotalRxBytes() - base)
    }

    private fun fmtMb(b: Long): String = when {
        b <= 0 -> "0 MB"
        b < 1024 * 1024 -> "%d KB".format(b / 1024)
        b < 1024 * 1024 * 1024 -> "%d MB".format(b / 1024 / 1024)
        else -> "%.1f GB".format(b / 1024.0 / 1024.0 / 1024.0)
    }

    private val qrScan = registerForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { res ->
        val c = res.contents?.trim().orEmpty()
        if (c.isNotEmpty()) handleQr(c)
    }
    private val qrGallery = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        Thread {
            try {
                val bmp = if (android.os.Build.VERSION.SDK_INT >= 28)
                    android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(contentResolver, uri))
                else @Suppress("DEPRECATION") android.provider.MediaStore.Images.Media.getBitmap(contentResolver, uri)
                val w = bmp.width
                val h = bmp.height
                val px = IntArray(w * h)
                bmp.getPixels(px, 0, w, 0, 0, w, h)
                val lum = com.google.zxing.RGBLuminanceSource(w, h, px)
                val bin = com.google.zxing.common.HybridBinarizer(lum)
                val txt = com.google.zxing.qrcode.QRCodeReader().decode(com.google.zxing.BinaryBitmap(bin)).text.trim()
                runOnUiThread { handleQr(txt) }
            } catch (e: Exception) {
                runOnUiThread { log("QR read failed"); android.widget.Toast.makeText(this, "QR Ø®ÙˆØ§Ù†Ø¯Ù‡ Ù†Ø´Ø¯", android.widget.Toast.LENGTH_LONG).show() }
            }
        }.start()
    }
    private val camPerm = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) qrScan.launch(qrOpts()) else android.widget.Toast.makeText(this, "Ø§Ø¬Ø§Ø²Ù‡ Ø¯ÙˆØ±Ø¨ÛŒÙ† Ù„Ø§Ø²Ù… Ø§Ø³Øª", android.widget.Toast.LENGTH_LONG).show()
    }
    private fun qrOpts(): com.journeyapps.barcodescanner.ScanOptions {
        return com.journeyapps.barcodescanner.ScanOptions()
            .setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
            .setPrompt("QR Ø³Ø±ÙˆØ± Ø±Ø§ Ø¨Ú¯ÛŒØ±ÛŒØ¯")
            .setBeepEnabled(false)
            .setOrientationLocked(false)
    }
    private fun scanQr() {
        if (checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) qrScan.launch(qrOpts())
        else camPerm.launch(android.Manifest.permission.CAMERA)
    }
    private fun handleQr(text: String) {
        ServerStore.parseLink(text)?.let {
            servers.add(it); selectedId = it.id; persist()
            log("QR added " + it.name)
            android.widget.Toast.makeText(this, "Ø³Ø±ÙˆØ± Ø§Ø¶Ø§ÙÙ‡ Ø´Ø¯", android.widget.Toast.LENGTH_SHORT).show()
        } ?: run {
            log("QR not a server link")
            android.widget.Toast.makeText(this, "Ø§ÛŒÙ† QR Ù„ÛŒÙ†Ú© Ø³Ø±ÙˆØ± Ù†ÛŒØ³Øª", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun readCoreLog(): String = try {
        val f = File(cacheDir, "core.log")
        if (!f.exists()) "(core log empty)"
        else f.readLines().takeLast(60).joinToString("\n").ifBlank { "(core log empty)" }
    } catch (e: Exception) {
        "(unavailable: ${e.message})"
    }

    private fun fmtSpeed(bps: Long): String = when {
        bps <= 0 -> "0 MB/s"
        bps < 1024 * 1024 -> "%d KB/s".format(bps / 1024)
        else -> "%.1f MB/s".format(bps / 1024.0 / 1024.0)
    }

    private fun fmt(s: Long): String {
        val h = s / 3600; val m = (s % 3600) / 60; val x = s % 60
        return "%02d:%02d:%02d".format(h, m, x)
    }
}
