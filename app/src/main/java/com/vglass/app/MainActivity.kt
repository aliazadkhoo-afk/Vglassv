package com.vglass.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MainActivity : ComponentActivity() {

    private val prefs by lazy { getSharedPreferences("vglass", Context.MODE_PRIVATE) }
    private val servers = mutableListOf<VServer>()
    private var selectedId: String? = null
    private var subInfo: SubInfo? = null
    private var connected = false
    private var elapsedSec = 0L
    private var connectError = ""
    private var pendingConnect = false
    private var connT0 = 0L
    private var lastRx = 0L
    private var lastTx = 0L
    private var downStr = "0 KB/s"
    private val logs = ArrayDeque<String>()
    private lateinit var webView: WebView
    private val handler = Handler(Looper.getMainLooper())
    private var watchDog: Runnable? = null
    private var sessionsBacking = 0

    private val vpnPerm =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            if (r.resultCode == Activity.RESULT_OK) {
                if (pendingConnect) {
                    pendingConnect = false
                    doStartVpn()
                } else {
                    startVpn()
                }
            } else {
                pendingConnect = false
                connectError = "VPN permission denied"
                log("VPN permission denied")
                toast("اجازه‌ی VPN لازم است")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        servers.addAll(ServerStore.load(prefs))
        sessionsBacking = prefs.getInt("sessions", 0)
        subInfo = ServerStore.loadSub(prefs)
        if (servers.isNotEmpty() && selectedId == null) {
            selectedId = servers[3.coerceAtMost(servers.size - 1)].id
        }
        if (logs.isEmpty()) log("VGlass ready — add a server, then press Connect")

        webView = WebView(this)
        setContentView(webView)
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = true
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                val u = req.url.toString()
                if (u.startsWith("file://")) return false
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                    true
                } catch (e: Exception) {
                    true
                }
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onJsPrompt(
                view: WebView, url: String, message: String,
                defaultValue: String, result: JsPromptResult
            ): Boolean {
                val input = EditText(this@MainActivity)
                input.setText(defaultValue)
                input.hint = message
                val wrap = FrameLayout(this@MainActivity)
                wrap.setPadding(48, 24, 48, 8)
                wrap.addView(input)
                AlertDialog.Builder(this@MainActivity)
                    .setMessage(message)
                    .setView(wrap)
                    .setPositiveButton("OK") { _, _ -> result.confirm(input.text.toString()) }
                    .setNegativeButton("Cancel") { _, _ -> result.cancel() }
                    .setOnCancelListener { result.cancel() }
                    .show()
                return true
            }

            override fun onJsAlert(
                view: WebView, url: String, message: String, result: JsResult
            ): Boolean {
                toast(message)
                result.confirm()
                return true
            }
        }
        webView.addJavascriptInterface(VGlassBridge(this), "VGlass")
        webView.loadUrl("file:///android_asset/www/index.html")

        connT0 = 0L
        val rx0 = TrafficStats.getTotalRxBytes()
        val tx0 = TrafficStats.getTotalTxBytes()
        lastRx = rx0
        lastTx = tx0
        watchDog = object : Runnable {
            override fun run() {
                if (connected) {
                    elapsedSec++
                    val rx2 = TrafficStats.getTotalRxBytes()
                    val tx2 = TrafficStats.getTotalTxBytes()
                    downStr = fmtSpeed((rx2 - lastRx).coerceAtLeast(0))
                    lastRx = rx2
                    lastTx = tx2
                    if (elapsedSec >= 6 && !VGlassVpnService.running) {
                        connected = false
                        val e = VGlassVpnService.lastError.ifBlank { "core failed to start" }
                        connectError = e
                        log("connect failed: $e")
                        toastLong("اتصال ناموفق: $e")
                    } else if (elapsedSec == 6L && VGlassVpnService.running) {
                        connectError = ""
                        log("core up · " + CoreBridge.version())
                    }
                    if (elapsedSec > 6 && !VGlassVpnService.running && connected) {
                        connected = false
                        val e = VGlassVpnService.lastError.ifBlank { "connection dropped" }
                        connectError = e
                        log("connect failed: $e")
                    }
                }
                handler.postDelayed(this, 1000)
            }
        }
        handler.postDelayed(watchDog!!, 1000)
    }

    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        watchDog?.let { handler.removeCallbacks(it) }
        super.onDestroy()
    }

    // ---------- VPN control (same logic as before) ----------

    private fun toggleVpn() {
        if (connected) {
            startService(Intent(this, VGlassVpnService::class.java).setAction(VGlassVpnService.ACTION_DISCONNECT))
            connected = false
            downStr = "0 KB/s"
            log("disconnected")
        } else {
            val prep = VpnService.prepare(this)
            if (prep != null) vpnPerm.launch(prep) else startVpn()
        }
    }

    private fun startVpn() {
        val s = servers.find { it.id == selectedId } ?: run {
            log("add a server first")
            toast("اول یک سرور اضافه کن")
            return
        }
        val cfg = CoreConfig.build(this, s)
        if (cfg == null) {
            log("unsupported link type (${s.proto})")
            toastLong("این نوع لینک پشتیبانی نمی‌شود")
            return
        }
        doStartVpn(s, cfg.json)
    }

    private fun doStartVpn() {
        val s = servers.find { it.id == selectedId } ?: run {
            connectError = "add a server first"
            return
        }
        val cfg = CoreConfig.build(this, s) ?: run {
            connectError = "unsupported link type (${s.proto})"
            return
        }
        doStartVpn(s, cfg.json)
    }

    private fun doStartVpn(s: VServer, cfgJson: String) {
        val json = cfgJson
        downStr = "0 KB/s"
        lastRx = TrafficStats.getTotalRxBytes()
        lastTx = TrafficStats.getTotalTxBytes()
        startService(
            Intent(this, VGlassVpnService::class.java)
                .setAction(VGlassVpnService.ACTION_CONNECT)
                .putExtra(VGlassVpnService.EXTRA_NAME, s.name)
                .putExtra(VGlassVpnService.EXTRA_CONFIG, json)
        )
        connected = true
        connectError = ""
        elapsedSec = 0
        connT0 = System.currentTimeMillis()
        sessionsBacking += 1
        prefs.edit().putInt("sessions", sessionsBacking).apply()
        log("connecting to ${s.name} …")
    }

    private fun persist() = ServerStore.save(prefs, servers.toList())

    private fun log(s: String) {
        synchronized(logs) {
            logs.addFirst(s)
            while (logs.size > 200) logs.removeLast()
        }
    }

    private fun toast(s: String) {
        runOnUiThread { Toast.makeText(this, s, Toast.LENGTH_SHORT).show() }
    }

    private fun toastLong(s: String) {
        runOnUiThread { Toast.makeText(this, s, Toast.LENGTH_LONG).show() }
    }

    // ---------- bridge API ----------

    private fun srvJson(s: VServer): JSONObject = JSONObject()
        .put("n", s.name)
        .put("p", s.proto)
        .put("f", s.flag)
        .put("ms", s.pingMs)
        .put("sel", if (s.id == selectedId) 1 else 0)
        .put("_bid", s.id)

    private fun subLinks(): Set<String> {
        val raw = prefs.getString("sublinks", null) ?: return emptySet()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).mapTo(mutableSetOf()) { a.optString(it) }
        } catch (e: Exception) {
            emptySet()
        }
    }

    private fun saveSubLinks(ids: Collection<String>) {
        val a = JSONArray()
        ids.forEach { a.put(it) }
        prefs.edit().putString("sublinks", a.toString()).apply()
    }

    fun uiGetServers(): String {
        val inSub = subLinks()
        val sg = JSONArray()
        val singles = JSONArray()
        val info = subInfo
        val subItems = JSONArray()
        if (info != null && info.url.isNotBlank()) {
            val nm = try {
                (java.net.URI(info.url).host ?: "Subscription").take(24)
            } catch (e: Exception) {
                "Subscription"
            }
            for (s in servers) if (s.link in inSub) subItems.put(srvJson(s))
            if (subItems.length() > 0) {
                sg.put(
                    JSONObject()
                        .put("name", nm)
                        .put("q", info.summary())
                        .put("open", false)
                        .put("items", subItems)
                )
            }
        }
        for (s in servers) if (s.link !in inSub) singles.put(srvJson(s))
        return JSONObject().put("singles", singles).put("subs", sg).toString()
    }

    fun uiPick(id: String): String {
        if (servers.any { it.id == id }) selectedId = id
        return "ok"
    }

    fun uiPingAll(): String {
        val res = runBlocking {
            servers.map { s ->
                async(Dispatchers.IO) { s.id to ServerStore.tcpPing(s.host, s.port, 2000) }
            }.awaitAll()
        }
        val o = JSONObject()
        for ((id, ms) in res) {
            o.put(id, ms)
            servers.find { it.id == id }?.pingMs = ms
        }
        persist()
        log("ping test done")
        return o.toString()
    }

    fun uiConnect(): String {
        if (connected) return "ok:already"
        val s = servers.find { it.id == selectedId } ?: return "error:add a server first"
        val cfg = CoreConfig.build(this, s) ?: return "error:unsupported (${s.proto})"
        val prep = VpnService.prepare(this)
        return if (prep != null) {
            pendingConnect = true
            runOnUiThread { vpnPerm.launch(prep) }
            "NEED_PERMISSION"
        } else {
            doStartVpn(s, cfg.json)
            "ok:${s.name}"
        }
    }

    fun uiDisconnect(): String {
        if (connected) toggleVpn()
        return "ok"
    }

    fun uiState(): String {
        val err = if (!connected) {
            connectError.ifBlank { VGlassVpnService.lastError }
        } else ""
        return JSONObject()
            .put("connected", connected)
            .put("secs", elapsedSec)
            .put("speed", if (connected) downStr else "0 KB/s")
            .put("error", err)
            .toString()
    }

    fun uiAddLink(link: String): String {
        val s = ServerStore.parseLink(link.trim()) ?: return "error:not a server link"
        if (servers.none { it.link == s.link }) servers.add(s)
        selectedId = s.id
        persist()
        log("added " + s.name)
        return "ok:${s.name}"
    }

    fun uiAddSub(url: String): String {
        return try {
            val (list, info) = runBlocking { ServerStore.fetchSubscription(url.trim()) }
            if (list.isEmpty()) return "error:empty subscription"
            val have = servers.map { it.link }.toSet()
            val fresh = list.filter { it.link !in have }
            servers.addAll(fresh)
            subInfo = info
            ServerStore.saveSub(prefs, info)
            saveSubLinks(list.map { it.link })
            if (selectedId == null && servers.isNotEmpty()) {
                selectedId = servers[3.coerceAtMost(servers.size - 1)].id
            }
            persist()
            log("subscription: ${list.size} servers · " + info.summary())
            "ok:${list.size} servers · ${info.summary()}"
        } catch (e: Exception) {
            log("sub failed: ${e.message}")
            "error:${e.message ?: "fetch failed"}"
        }
    }

    fun uiRefreshSub(): String {
        val u = subInfo?.url.orEmpty()
        if (u.isBlank()) return "none"
        return try {
            val (list, info) = runBlocking { ServerStore.fetchSubscription(u) }
            val have = servers.map { it.link }.toSet()
            val fresh = list.filter { it.link !in have }
            servers.addAll(fresh)
            subInfo = info
            ServerStore.saveSub(prefs, info)
            saveSubLinks((subLinks() + list.map { it.link }.toSet()).toList())
            persist()
            log("subscription refreshed: " + list.size + " servers · " + info.summary())
            "ok:${list.size} servers · ${info.summary()}"
        } catch (e: Exception) {
            log("sub refresh failed: " + (e.message ?: "?"))
            "error:${e.message ?: "refresh failed"}"
        }
    }

    fun uiSaveOrder(ids: String): String {
        val order = ids.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (order.isEmpty()) return "ok"
        val byId = servers.associateBy { it.id }
        val rest = servers.filter { it.id !in order.toSet() }
        servers.clear()
        servers.addAll(order.mapNotNull { byId[it] })
        servers.addAll(rest)
        persist()
        return "ok"
    }

    fun uiQuota(): String {
        val info = subInfo
        if (info == null || (info.total <= 0 && info.expire <= 0)) {
            return JSONObject().put("has", false).toString()
        }
        val vol = if (info.total > 0) "%.1f GB left".format(info.leftGb()) else ""
        val d = info.daysLeft()
        val days = if (info.expire > 0) (if (d < 0) "expired" else "$d days left") else ""
        val big = listOf(vol, days).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { info.summary() }
        return JSONObject()
            .put("has", true)
            .put("big", big)
            .put("vol", vol.ifBlank { "—" })
            .put("days", days.ifBlank { "—" })
            .put("frac", info.usedFraction().toDouble())
            .toString()
    }

    fun uiTiles(): String {
        val best = servers.map { it.pingMs }.filter { it >= 0 }.minOrNull() ?: -1
        return JSONObject()
            .put("today", fmtToday())
            .put("sess", sessionsBacking)
            .put("best", best)
            .toString()
    }

    fun uiLogs(): String = synchronized(logs) { logs.joinToString("\n").ifBlank { "(empty)" } }

    fun uiClearLogs(): String {
        synchronized(logs) { logs.clear() }
        return "ok"
    }

    fun uiCopyLog(t: String): String {
        return try {
            val cm = getSystemService(ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText("vglass-log", t))
            saveLogFile(silent = true)
            "ok"
        } catch (e: Exception) {
            "error:${e.message ?: "copy failed"}"
        }
    }

    fun uiAppInfo(): String {
        val v = try {
            @Suppress("DEPRECATION") packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }
        return JSONObject()
            .put("app", v)
            .put("core", CoreBridge.version())
            .toString()
    }

    private fun saveLogFile(silent: Boolean) {
        try {
            val content = buildString {
                appendLine("core: " + CoreBridge.version())
                appendLine("lastError: " + VGlassVpnService.lastError)
                appendLine("--- app log ---")
                appendLine(uiLogs())
                appendLine("--- core log ---")
                appendLine(readCoreLog())
            }
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "vglass-log.txt")
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(
                    android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                    android.os.Environment.DIRECTORY_DOWNLOADS
                )
            }
            val uri = contentResolver.insert(
                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
            ) ?: throw IllegalStateException("media insert failed")
            contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
                ?: throw IllegalStateException("open failed")
            log("log saved to Downloads/vglass-log.txt")
            if (!silent) toastLong("saved: Downloads/vglass-log.txt")
        } catch (e: Exception) {
            log("log save failed: " + (e.message ?: "?"))
            if (!silent) toastLong("save failed")
        }
    }

    private fun readCoreLog(): String = try {
        val f = File(cacheDir, "core.log")
        if (!f.exists()) "(core log empty)"
        else f.readLines().takeLast(60).joinToString("\n").ifBlank { "(core log empty)" }
    } catch (e: Exception) {
        "(unavailable: ${e.message})"
    }

    private fun fmtToday(): String {
        val day = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
        if (prefs.getString("day", "") != day) {
            prefs.edit().putString("day", day).putLong("dayRx", TrafficStats.getTotalRxBytes()).apply()
        }
        val base = prefs.getLong("dayRx", TrafficStats.getTotalRxBytes())
        return fmtMb(TrafficStats.getTotalRxBytes() - base)
    }

    private fun fmtMb(b: Long): String = when {
        b <= 0 -> "0 MB"
        b < 1024 * 1024 -> "%d KB".format(b / 1024)
        b < 1024 * 1024 * 1024 -> "%d MB".format(b / 1024 / 1024)
        else -> "%.1f GB".format(b / 1024.0 / 1024.0 / 1024.0)
    }

    private fun fmtSpeed(bps: Long): String = when {
        bps <= 0 -> "0 KB/s"
        bps < 1024 * 1024 -> "%d KB/s".format(bps / 1024)
        else -> "%.1f MB/s".format(bps / 1024.0 / 1024.0)
    }
}
