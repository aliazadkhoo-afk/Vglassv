package com.vglass.app

import android.content.Context
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/**
 * Builds a sing-box JSON config from a server's raw share link.
 * Supports vless / vmess / trojan / shadowsocks / hysteria2.
 * Returns null for unsupported types (wireguard, …) with a reason.
 */
object CoreConfig {

    data class Result(val json: String)

    fun build(ctx: Context, s: VServer): Result? {
        val link = s.link.trim()
        if (!link.contains("://")) return null
        if (isUnsupportedTransport(link)) return null
        val proxy: JSONObject = when {
            link.startsWith("vless://", true) -> vless(link) ?: return null
            link.startsWith("vmess://", true) -> vmess(link) ?: return null
            link.startsWith("trojan://", true) -> trojan(link) ?: return null
            link.startsWith("ss://", true) -> shadowsocks(link) ?: return null
            link.startsWith("hysteria2://", true) || link.startsWith("hy2://", true) -> hysteria2(link) ?: return null
            else -> return null
        }
        proxy.put("tag", "proxy")

        val logPath = java.io.File(ctx.cacheDir, "core.log").absolutePath
        val root = JSONObject()
        root.put("log", JSONObject().put("level", "info").put("output", logPath))
        root.put("dns", JSONObject()
            .put("servers", JSONArray()
                .put(JSONObject()
                    .put("tag", "proxyDns")
                    .put("type", "https")
                    .put("server", "8.8.8.8")
                    .put("server_port", 443)
                    .put("path", "/dns-query")
                    .put("detour", "proxy"))
                .put(JSONObject()
                    .put("tag", "directDns")
                    .put("type", "local")))
            .put("rules", JSONArray()
                .put(JSONObject()
                    .put("outbound", "any")
                    .put("server", "directDns")
                    .put("disable_cache", true)))
            .put("final", "proxyDns"))
        root.put("inbounds", JSONArray()
            .put(JSONObject()
                .put("type", "tun")
                .put("tag", "tun-in")
                .put("interface_name", "tun0")
                .put("address", JSONArray().put("10.8.0.2/32"))
                .put("mtu", 9000)
                .put("auto_route", true)
                .put("strict_route", false)
                .put("stack", "gvisor")))
        root.put("outbounds", JSONArray()
            .put(proxy)
            .put(JSONObject().put("type", "direct").put("tag", "direct"))
            .put(JSONObject().put("type", "block").put("tag", "block")))
        root.put("route", JSONObject()
            .put("rules", JSONArray()
                .put(JSONObject().put("action", "sniff"))
                .put(JSONObject().put("protocol", "dns").put("action", "hijack-dns")))
            .put("final", "proxy")
            .put("auto_detect_interface", true))
        return Result(root.toString())
    }

    // ---------- helpers ----------
    /** sing-box has no xhttp transport (Xray-only): refuse fast with a clear message. */
    private fun isUnsupportedTransport(link: String): Boolean {
        val l = link.lowercase()
        if (l.contains("type=xhttp") || l.contains("net=xhttp")) return true
        if (l.startsWith("vmess://")) {
            return try {
                var b64 = link.substringAfter("://").substringBefore("#").trim()
                    .replace('-', '+').replace('_', '/')
                while (b64.length % 4 != 0) b64 += "="
                JSONObject(String(Base64.decode(b64, Base64.DEFAULT))).optString("net").lowercase() == "xhttp"
            } catch (_: Exception) { false }
        }
        return false
    }


    private fun q(link: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        val qi = link.indexOf('?')
        if (qi < 0) return out
        var end = link.indexOf('#', qi)
        if (end < 0) end = link.length
        for (kv in link.substring(qi + 1, end).split('&')) {
            val i = kv.indexOf('=')
            if (i < 0) continue
            try {
                out[Uri.decode(kv.substring(0, i)).lowercase()] =
                    Uri.decode(kv.substring(i + 1))
            } catch (_: Exception) { }
        }
        return out
    }

    private fun frag(link: String): String {
        val i = link.indexOf('#')
        if (i < 0) return ""
        return try { Uri.decode(link.substring(i + 1)) } catch (_: Exception) { "" }
    }

    private fun tlsObj(p: Map<String, String>, host: String): JSONObject? {
        val sec = (p["security"] ?: p["tls"] ?: "none").lowercase()
        if (sec == "none" || sec == "") return null
        val t = JSONObject().put("enabled", true)
        t.put("server_name", p["sni"] ?: p["peer"] ?: host)
        (p["alpn"] ?: "").split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .takeIf { it.isNotEmpty() }?.let { t.put("alpn", JSONArray(it)) }
        if (p["allowinsecure"] == "1" || p["insecure"] == "1" || p["allow_insecure"] == "1") {
            t.put("insecure", true)
        }
        (p["fp"] ?: p["fingerprint"])?.takeIf { it.isNotEmpty() && it.lowercase() != "none" }?.let {
            t.put("utls", JSONObject().put("enabled", true).put("fingerprint", it))
        }
        if (sec == "reality") {
            val r = JSONObject().put("enabled", true)
            (p["pbk"] ?: p["publickey"] ?: p["public-key"])?.let { r.put("public_key", it) }
            (p["sid"] ?: p["shortid"] ?: p["short-id"])?.let { r.put("short_id", it) }
            t.put("reality", r)
        }
        return t
    }

    private fun transportObj(p: Map<String, String>, host: String): JSONObject? {
        return when ((p["type"] ?: p["net"] ?: "tcp").lowercase()) {
            "ws", "websocket" -> JSONObject().put("type", "websocket")
                .put("path", p["path"] ?: "/")
                .put("headers", JSONObject().put("Host", p["host"] ?: host))
            "grpc", "gun" -> JSONObject().put("type", "grpc")
                .put("service_name", p["servicename"] ?: p["service_name"] ?: "")
            "httpupgrade", "httpupgrage" -> JSONObject().put("type", "httpupgrade")
                .put("host", p["host"] ?: host)
                .put("path", p["path"] ?: "/")
            "xhttp" -> JSONObject().put("type", "xhttp")
                .put("host", p["host"] ?: host)
                .put("path", p["path"] ?: "/")
            "http", "h2" -> JSONObject().put("type", "http")
                .put("host", JSONArray().put(p["host"] ?: host))
                .put("path", p["path"] ?: "/")
            else -> null // raw TCP (also kcp/quic/etc: not supported v1)
        }
    }

    // ---------- protocols ----------

    private fun vless(link: String): JSONObject? {
        return try {
        val u = Uri.parse(link)
        val host = u.host ?: return null
        val port = if (u.port > 0) u.port else 443
        val p = q(link)
        val uuid = u.userInfo ?: return null
        val o = JSONObject()
            .put("type", "vless")
            .put("server", host)
            .put("server_port", port)
            .put("uuid", uuid)
        (p["flow"])?.takeIf { it.isNotEmpty() }?.let { o.put("flow", it) }
        tlsObj(p, host)?.let { o.put("tls", it) }
        transportObj(p, host)?.let { o.put("transport", it) }
        o
    } catch (_: Exception) { null }
    }

    private fun vmess(link: String): JSONObject? {
        return try {
        var b64 = link.substringAfter("://").substringBefore("#").trim()
        b64 = b64.replace('-', '+').replace('_', '/')
        while (b64.length % 4 != 0) b64 += "="
        val jo = JSONObject(String(Base64.decode(b64, Base64.DEFAULT)))
        val host = jo.optString("add")
        if (host.isBlank()) return null
        val p = mapOf(
            "security" to jo.optString("tls"),
            "sni" to jo.optString("sni"),
            "fp" to jo.optString("fp"),
            "alpn" to jo.optString("alpn"),
            "type" to jo.optString("net"),
            "host" to jo.optString("host"),
            "path" to jo.optString("path"),
            "servicename" to jo.optString("path")
        )
        val o = JSONObject()
            .put("type", "vmess")
            .put("server", host)
            .put("server_port", jo.optString("port", "443").toIntOrNull() ?: 443)
            .put("uuid", jo.optString("id"))
            .put("security", jo.optString("scy", "auto").ifBlank { "auto" })
            .put("alter_id", jo.optString("aid", "0").toIntOrNull() ?: 0)
        if (jo.optString("tls") == "tls") {
            tlsObj(p, host)?.let { o.put("tls", it) }
        }
        transportObj(p, host)?.let { o.put("transport", it) }
        o
    } catch (_: Exception) { null }
    }

    private fun trojan(link: String): JSONObject? {
        return try {
        val u = Uri.parse(link)
        val host = u.host ?: return null
        val port = if (u.port > 0) u.port else 443
        val p = q(link)
        val o = JSONObject()
            .put("type", "trojan")
            .put("server", host)
            .put("server_port", port)
            .put("password", u.userInfo ?: "")
        tlsObj(p + mapOf("security" to (p["security"] ?: "tls")), host)?.let { o.put("tls", it) }
        transportObj(p, host)?.let { o.put("transport", it) }
        o
    } catch (_: Exception) { null }
    }

    private fun shadowsocks(link: String): JSONObject? {
        return try {
        var body = link.substringAfter("://").substringBefore("#")
        body = body.substringBefore("?")
        var method = ""
        var password = ""
        var hostPort: String
        val at = body.indexOf('@')
        if (at >= 0) {
            // userinfo [base64] + host:port
            var user = body.substring(0, at)
            hostPort = body.substring(at + 1).substringBefore("/")
            if (!user.contains(':')) {
                user = String(Base64.decode(pad(user), Base64.DEFAULT))
            }
            val c = user.indexOf(':')
            if (c < 0) return null
            method = user.substring(0, c)
            password = user.substring(c + 1)
        } else {
            val decoded = String(Base64.decode(pad(body.substringBefore("/")), Base64.DEFAULT))
            val a2 = decoded.lastIndexOf('@')
            if (a2 < 0) return null
            val user = decoded.substring(0, a2)
            hostPort = decoded.substring(a2 + 1)
            val c = user.indexOf(':')
            if (c < 0) return null
            method = user.substring(0, c)
            password = user.substring(c + 1)
        }
        val hp = hostPort.split(':')
        if (hp.size < 2) return null
        JSONObject()
            .put("type", "shadowsocks")
            .put("server", hp[0])
            .put("server_port", hp[1].toIntOrNull() ?: 443)
            .put("method", method)
            .put("password", password)
    } catch (_: Exception) { null }
    }

    private fun hysteria2(link: String): JSONObject? {
        return try {
        val u = Uri.parse(link)
        val host = u.host ?: return null
        val port = if (u.port > 0) u.port else 443
        val p = q(link)
        val o = JSONObject()
            .put("type", "hysteria2")
            .put("server", host)
            .put("server_port", port)
            .put("password", Uri.decode(u.userInfo ?: u.encodedUserInfo ?: ""))
        val tls = JSONObject().put("enabled", true)
            .put("server_name", p["sni"] ?: p["peer"] ?: host)
        if (p["insecure"] == "1" || p["allowinsecure"] == "1") tls.put("insecure", true)
        o.put("tls", tls)
        if ((p["obfs"] ?: "").lowercase() == "salamander") {
            o.put("obfs", JSONObject()
                .put("type", "salamander")
                .put("password", p["obfs-password"] ?: p["obfs_password"] ?: ""))
        }
        o
    } catch (_: Exception) { null }
    }

    private fun pad(s: String): String {
        var r = s.trim().replace('-', '+').replace('_', '/')
        while (r.length % 4 != 0) r += "="
        return r
    }
}
