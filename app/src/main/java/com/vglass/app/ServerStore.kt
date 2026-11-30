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

object ServerStore {
    private const val KEY = "vglass_servers_v1"

    fun load(prefs: SharedPreferences): MutableList<VServer> {
        val raw = prefs.getString(KEY, null) ?: return defaults()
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
            defaults()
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

    fun defaults(): MutableList<VServer> = mutableListOf(
        VServer(name = "Germany · Frankfurt", proto = "VLESS · Reality · TCP", host = "de1.example.com", port = 443, link = "", flag = "🇩🇪", pingMs = 42, suggested = true),
        VServer(name = "Netherlands · Amsterdam", proto = "VLESS · Reality · gRPC", host = "nl1.example.com", port = 443, link = "", flag = "🇳🇱", pingMs = 55, suggested = true),
        VServer(name = "Türkiye · Istanbul", proto = "VMess · WS · TLS", host = "tr1.example.com", port = 443, link = "", flag = "🇹🇷", pingMs = 71, suggested = true),
        VServer(name = "UAE · Dubai", proto = "Trojan · TLS", host = "ae1.example.com", port = 443, link = "", flag = "🇦🇪", pingMs = 96, suggested = true),
        VServer(name = "Finland · Helsinki", proto = "VLESS · Reality · TCP", host = "fi1.example.com", port = 443, link = "", flag = "🇫🇮", pingMs = 63),
        VServer(name = "France · Paris", proto = "VMess · WS · TLS", host = "fr1.example.com", port = 443, link = "", flag = "🇫🇷", pingMs = 69)
    )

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
    suspend fun fetchSubscription(url: String): List<VServer> =
        withContext(Dispatchers.IO) {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.connect()
            val text = conn.inputStream.bufferedReader().readText()
            conn.disconnect()
            val lines: List<String> = try {
                val decoded = android.util.Base64.decode(text.trim(), android.util.Base64.DEFAULT)
                String(decoded).lines()
            } catch (e: Exception) {
                text.lines()
            }
            lines.mapNotNull { parseLink(it.trim()).takeIf { l -> l?.link?.contains("://") == true } }
        }
}
