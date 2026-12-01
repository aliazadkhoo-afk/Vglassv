package com.vglass.app

import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

data class VServer(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val proto: String,
    val host: String,
    val port: Int,
    val link: String,
    val flag: String = "🌍",
    var pingMs: Int = -1,
    val suggested: Boolean = false
)

data class SubInfo(
    val upload: Long = 0,
    val download: Long = 0,
    val total: Long = 0,
    val expire: Long = 0,
    val url: String = ""
) {
    fun leftGb(): Double = ((total - upload - download).coerceAtLeast(0)) / 1e9
    fun usedFraction(): Float = if (total > 0) ((upload + download).toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    fun daysLeft(): Long = if (expire <= 0) -1 else (expire - System.currentTimeMillis() / 1000) / 86400
    fun summary(): String {
        val parts = mutableListOf<String>()
        if (total > 0) parts.add("%.1f GB left".format(leftGb()))
        if (expire > 0) {
            val d = daysLeft()
            parts.add(if (d < 0) "expired" else "$d days left")
        }
        return parts.joinToString(" · ").ifBlank { "subscription" }
    }
}

object ServerStore {
        private const val KEY = "vglass_servers_v1"
    private const val SUBKEY = "vglass_sub_v1"

    fun load(prefs: SharedPreferences): MutableList<VServer> {
        val raw = prefs.getString(KEY, null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                VServer(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    proto = o.optString("proto"),
                    host = o.optString("host"),
                    port = o.optInt("port", 443),
                    link = o.optString("link"),
                    flag = o.optString("flag", "🌍"),
                    pingMs = o.optInt("pingMs", -1),
                    suggested = o.optBoolean("suggested", false)
                )
            }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    fun save(prefs: SharedPreferences, list: List<VServer>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("proto", s.proto)
                    .put("host", s.host)
                    .put("port", s.port)
                    .put("link", s.link)
                    .put("flag", s.flag)
                    .put("pingMs", s.pingMs)
                    .put("suggested", s.suggested)
            )
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    fun saveSub(prefs: SharedPreferences, s: SubInfo) {
        val o = JSONObject()
            .put("upload", s.upload)
            .put("download", s.download)
            .put("total", s.total)
            .put("expire", s.expire)
            .put("url", s.url)
        prefs.edit().putString(SUBKEY, o.toString()).apply()
    }

    fun loadSub(prefs: SharedPreferences): SubInfo? {
        val raw = prefs.getString(SUBKEY, null) ?: return null
        return try {
            val o = JSONObject(raw)
            SubInfo(upload = o.optLong("upload"), download = o.optLong("download"), total = o.optLong("total"), expire = o.optLong("expire"), url = o.optString("url"))
        } catch (e: Exception) {
            null
        }
    }

    fun parseUserInfo(header: String?, url: String): SubInfo {
        var up = 0L; var down = 0L; var total = 0L; var expire = 0L
        for (part in (header ?: "").split(';')) {
            val kv = part.split('=')
            if (kv.size != 2) continue
            when (kv[0].trim().lowercase()) {
                "upload" -> up = kv[1].trim().toLongOrNull() ?: up
                "download" -> down = kv[1].trim().toLongOrNull() ?: down
                "total" -> total = kv[1].trim().toLongOrNull() ?: total
                "expire" -> expire = kv[1].trim().toLongOrNull() ?: expire
            }
        }
        return SubInfo(upload = up, download = down, total = total, expire = expire, url = url)
    }

    /** Parse a vless/vmess/trojan/ss share link into a VServer. Returns null if unknown. */
    fun parseLink(raw: String): VServer? {
        val link = raw.trim()
        if (!link.contains("://")) return null
        // vmess:// links are base64 JSON, not URIs
        if (link.lowercase().startsWith("vmess://")) return parseVmess(link)
        // ss:// links are often base64 userinfo
        if (link.lowercase().startsWith("ss://")) {
            parseShadowsocks(link)?.let { return it }
        }
        return try {
            val uri = java.net.URI(link)
            val scheme = uri.scheme.lowercase()
            val proto = when (scheme) {
                "vless" -> "VLESS"
                "vmess" -> "VMess"
                "trojan" -> "Trojan"
                "ss", "shadowsocks" -> "Shadowsocks"
                "wireguard", "wg" -> "WireGuard"
                "hysteria2", "hy2" -> "Hysteria2"
                else -> scheme.uppercase()
            }
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 443
            val frag = try { java.net.URLDecoder.decode(uri.fragment ?: "", "UTF-8") } catch (e: Exception) { "" }
            val name = if (frag.isNotBlank()) frag else "$host · $proto"
            VServer(name = name.take(40), proto = proto, host = host, port = port, link = link, flag = flagFor(host))
        } catch (e: Exception) {
            null
        }
    }

    private fun parseVmess(link: String): VServer? {
        return try {
            val b64 = link.substringAfter("vmess://").trim()
            val json = String(android.util.Base64.decode(b64, android.util.Base64.DEFAULT))
            val o = JSONObject(json)
            val host = o.optString("add")
            if (host.isBlank()) return null
            val port = o.optString("port", "443").toIntOrNull() ?: 443
            val name = o.optString("ps").ifBlank { "$host · VMess" }
            VServer(name = name.take(40), proto = "VMess", host = host, port = port, link = link, flag = flagFor(host))
        } catch (e: Exception) {
            null
        }
    }

    private fun parseShadowsocks(link: String): VServer? {
        return try {
            var rest = link.substringAfter("ss://")
            val frag = rest.substringAfter("#", "")
            rest = rest.substringBefore("#")
            // userinfo may be base64 (method:password) or plain
            val atSplit = rest.split("@")
            val (hostPort, name) = if (atSplit.size >= 2) {
                atSplit.last() to frag
            } else {
                // whole thing base64-encoded: method:password@host:port
                val decoded = String(android.util.Base64.decode(rest, android.util.Base64.DEFAULT))
                decoded.substringAfter("@") to frag
            }
            val host = hostPort.substringBefore(":")
            val port = hostPort.substringAfter(":", "443").toIntOrNull() ?: 443
            if (host.isBlank()) return null
            val label = try { java.net.URLDecoder.decode(name, "UTF-8") } catch (e: Exception) { name }
            VServer(
                name = (label.ifBlank { "$host · Shadowsocks" }).take(40),
                proto = "Shadowsocks", host = host, port = port, link = link, flag = flagFor(host)
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun flagFor(host: String): String {
        val h = host.lowercase()
        return when {
            h.endsWith(".de") || h.contains("germany") || h.contains("frankfurt") -> "🇩🇪"
            h.endsWith(".nl") || h.contains("amsterdam") -> "🇳🇱"
            h.contains("turk") || h.contains("istanbul") -> "🇹🇷"
            h.contains("dubai") || h.contains("ae") -> "🇦🇪"
            h.endsWith(".fi") -> "🇫🇮"
            h.endsWith(".fr") || h.contains("paris") -> "🇫🇷"
            h.endsWith(".us") || h.contains("york") -> "🇺🇸"
            h.contains("iran") || h.endsWith(".ir") -> "🇮🇷"
            else -> "🌍"
        }
    }

    /** TCP connect latency in ms, -1 on failure. */
    suspend fun tcpPing(host: String, port: Int, timeoutMs: Int = 3000): Int =
        withContext(Dispatchers.IO) {
            try {
                val s = Socket()
                val t0 = System.currentTimeMillis()
                s.connect(InetSocketAddress(host, port), timeoutMs)
                val dt = (System.currentTimeMillis() - t0).toInt()
                s.close()
                dt
            } catch (e: Exception) {
                -1
            }
        }

    /** Fetch a subscription URL (base64 lines or plain links). */
    suspend fun fetchSubscription(url: String): Pair<List<VServer>, SubInfo> =
        withContext(Dispatchers.IO) {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.connect()
            var info: SubInfo? = null
            for ((k, v) in conn.headerFields) {
                if (k == null) continue
                if (k.equals("subscription-userinfo", ignoreCase = true)) {
                    info = parseUserInfo(v?.firstOrNull(), url)
                    break
                }
            }
            val text = conn.inputStream.bufferedReader().readText()
            conn.disconnect()
            val lines: List<String> = try {
                val decoded = android.util.Base64.decode(text.trim(), android.util.Base64.DEFAULT)
                String(decoded).lines()
            } catch (e: Exception) {
                text.lines()
            }
            val servers = lines.mapNotNull { parseLink(it.trim()).takeIf { l -> l?.link?.contains("://") == true } }
            Pair(servers, info ?: SubInfo(url = url))
        }
}
