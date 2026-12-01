package com.vglass.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vglass.app.SubInfo
import com.vglass.app.VServer

fun pingColor(ping: Int): Color = when {
    ping < 0 -> Color.Gray
    ping < 100 -> Color(0xFF16A34A)
    ping < 200 -> Color(0xFF4ADE80)
    ping < 400 -> Color(0xFFEAB308)
    else -> Color(0xFFEF4444)
}

// ---------------- THEMES (copied from review page) ----------------

data class AppTheme(
    val bg0: Color, val bg1: Color, val bg2: Color,
    val text: Color, val acc: Color, val acc2: Color,
    val card: Color, val line: Color,
    val logo1: Color, val logo2: Color, val logoTx: Color
)

val AppThemes = mapOf(
    "graphite" to AppTheme(
        Color(0xFF17171C), Color(0xFF232329), Color(0xFF101014),
        Color(0xFFF2F2F6), Color(0xFFE8E8EC), Color(0xFF8E8E96),
        Color(0x0AFFFFFF), Color(0x33FFFFFF),
        Color(0xFFFFFFFF), Color(0xFF8E8E96), Color(0xFF111111)
    ),
    "silver" to AppTheme(
        Color(0xFFD7D8DE), Color(0xFFEFEFF3), Color(0xFFC9CAD2),
        Color(0xFF191920), Color(0xFF3A3A42), Color(0xFF8E8E96),
        Color(0x80FFFFFF), Color(0x1A000000),
        Color(0xFFFFFFFF), Color(0xFF8E8E96), Color(0xFF111111)
    ),
    "ocean" to AppTheme(
        Color(0xFF04121F), Color(0xFF0A2A44), Color(0xFF030A12),
        Color(0xFFEEF6FF), Color(0xFF38BDF8), Color(0xFF818CF8),
        Color(0x0AFFFFFF), Color(0x33FFFFFF),
        Color(0xFF38BDF8), Color(0xFF1E40AF), Color(0xFFFFFFFF)
    ),
    "violet" to AppTheme(
        Color(0xFF150A26), Color(0xFF2C1650), Color(0xFF0B0616),
        Color(0xFFF5EFFF), Color(0xFFC084FC), Color(0xFFF472B6),
        Color(0x0AFFFFFF), Color(0x33FFFFFF),
        Color(0xFFC084FC), Color(0xFFDB2777), Color(0xFFFFFFFF)
    ),
    "emerald" to AppTheme(
        Color(0xFF04150F), Color(0xFF0A2E22), Color(0xFF020A07),
        Color(0xFFECFDF5), Color(0xFF34D399), Color(0xFF6EE7B7),
        Color(0x0AFFFFFF), Color(0x33FFFFFF),
        Color(0xFF34D399), Color(0xFF065F46), Color(0xFFFFFFFF)
    ),
    "golden" to AppTheme(
        Color(0xFF171006), Color(0xFF2B2110), Color(0xFF0C0803),
        Color(0xFFFDF6E3), Color(0xFFE3B93C), Color(0xFF8A6A14),
        Color(0x0AFFFFFF), Color(0x33FFFFFF),
        Color(0xFFF6D878), Color(0xFF8A6A14), Color(0xFF231A05)
    ),
    "onyx" to AppTheme(
        Color(0xFF000000), Color(0xFF0B0B0E), Color(0xFF000000),
        Color(0xFFF2F2F6), Color(0xFFFAFAFA), Color(0xFF71717A),
        Color(0x0AFFFFFF), Color(0x33FFFFFF),
        Color(0xFFFAFAFA), Color(0xFF52525B), Color(0xFF000000)
    )
)

fun themeOf(name: String): AppTheme = AppThemes[name] ?: AppThemes["golden"]!!

fun fontOf(name: String): FontFamily = when (name) {
    "tahoma" -> FontFamily.SansSerif
    "serif" -> FontFamily.Serif
    else -> FontFamily.Default
}

fun fontWtOf(name: String): FontWeight? = if (name == "syslight") FontWeight.Light else null

@Composable
fun GlassCard(th: AppTheme, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier.then(Modifier.border(1.dp, th.line, RoundedCornerShape(22.dp))),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = th.card),
        elevation = CardDefaults.cardElevation(0.dp)
    ) { content() }
}

// ---------------- CONNECT (golden home copy) ----------------

@Composable
fun ConnectScreen(
    connected: Boolean,
    elapsed: String,
    down: String,
    up: String,
    current: VServer?,
    servers: List<VServer>,
    usedToday: String,
    sessions: Int,
    sub: SubInfo?,
    mode: String,
    onMode: (String) -> Unit,
    onToggle: () -> Unit,
    onPickServer: () -> Unit,
    onFastest: (VServer) -> Unit,
    onPingCurrent: () -> Unit,
    appVersion: String,
    appTheme: String,
    appFont: String
) {
    val th = themeOf(appTheme)
    val ff = fontOf(appFont)
    val fw = fontWtOf(appFont)
    val base = LocalTextStyle.current.copy(fontFamily = ff, fontWeight = fw ?: FontWeight.Normal, color = th.text)
    ProvideTextStyle(base) {
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(th.bg0, th.bg1, th.bg2)))
        ) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(th.logo1, th.logo2))),
                        contentAlignment = Alignment.Center
                    ) { Text("⌁", fontSize = 17.sp, color = th.logoTx, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(10.dp))
                    Text("VGlass", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "v" + appVersion, fontSize = 10.sp, color = th.text.copy(alpha = 0.65f),
                        modifier = Modifier.border(1.dp, th.text.copy(alpha = 0.35f), RoundedCornerShape(99.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                GlassCard(th, Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (connected) "Connected · " + elapsed else "Disconnected",
                            fontSize = 17.sp, fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(th, if (connected) down else "idle")
                            Pill(th, if (connected) up else "0 KB/s")
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Global", "Direct", "Auto").forEach { m ->
                                val sel = m == mode
                                Text(
                                    m, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    color = if (sel) th.logoTx else th.text.copy(alpha = 0.6f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (sel) Brush.linearGradient(listOf(th.acc, th.acc2)) else Brush.linearGradient(listOf(th.line, th.line)))
                                        .clickable { onMode(m) }
                                        .padding(horizontal = 18.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                GlassCard(th, Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Quick boost", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.align(Alignment.CenterHorizontally))
                        Spacer(Modifier.height(10.dp))
                        val best = servers.filter { it.pingMs >= 0 }.minOfOrNull { it.pingMs } ?: -1
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Tile(th, Modifier.weight(1f), usedToday, "used today")
                            Tile(th, Modifier.weight(1f), if (best >= 0) "$best ms" else "—", "best ping", pingColor(best))
                            Tile(th, Modifier.weight(1f), "$sessions", "sessions")
                        }
                        Spacer(Modifier.height(12.dp))
                        val f = servers.filter { it.pingMs >= 0 }.minByOrNull { it.pingMs } ?: servers.firstOrNull()
                        Button(
                            onClick = { if (f != null) onFastest(f) }, enabled = f != null,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = th.acc, contentColor = th.logoTx)
                        ) { Text("Connect fastest server", fontWeight = FontWeight.Bold) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                current?.let { s ->
                    GlassCard(th, Modifier.fillMaxWidth().clickable { onPickServer() }) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(s.flag, fontSize = 30.sp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(s.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(s.proto + " · selected", fontSize = 12.sp, color = th.text.copy(alpha = 0.65f))
                                }
                                Text(
                                    if (s.pingMs >= 0) "${s.pingMs} ms" else "—",
                                    color = pingColor(s.pingMs), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Change", fontSize = 12.sp, color = th.acc,
                                    modifier = Modifier.border(1.dp, th.acc, RoundedCornerShape(99.dp))
                                        .clickable { onPickServer() }
                                        .padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val frac = if (s.pingMs < 0) 0f else (s.pingMs / 400f).coerceIn(0.04f, 1f)
                                Box(
                                    Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(99.dp))
                                        .background(th.text.copy(alpha = 0.18f))
                                ) {
                                    Box(
                                        Modifier.fillMaxWidth(frac).height(8.dp)
                                            .clip(RoundedCornerShape(99.dp)).background(pingColor(s.pingMs))
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Ping", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = th.acc,
                                    modifier = Modifier.border(1.dp, th.acc, RoundedCornerShape(99.dp))
                                        .clickable { onPingCurrent() }
                                        .padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                GlassCard(th, Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(64.dp).clip(CircleShape)
                                .background(Brush.radialGradient(listOf(th.acc, th.acc2)))
                                .clickable { onToggle() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.PowerSettingsNew, null, tint = th.logoTx, modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Subscription", fontSize = 12.sp, color = th.text.copy(alpha = 0.65f))
                            Text(
                                if (sub != null) sub.summary().take(24) else "single links only",
                                fontSize = 17.sp, fontWeight = FontWeight.ExtraBold
                            )
                            if (sub != null) UsageBar(sub)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Pill(th: AppTheme, t: String) {
    Text(
        t, fontSize = 12.sp,
        color = th.text.copy(alpha = 0.8f),
        modifier = Modifier.border(1.dp, th.line, RoundedCornerShape(99.dp))
            .padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
private fun Tile(th: AppTheme, modifier: Modifier, v: String, label: String, color: Color? = null) {
    Column(
        modifier.border(1.dp, th.line, RoundedCornerShape(14.dp)).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(v, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = color ?: th.text)
        Text(label, fontSize = 10.sp, color = th.text.copy(alpha = 0.6f))
    }
}

// ---------------- SERVERS ----------------

@Composable
fun ServersScreen(
    servers: List<VServer>,
    selectedId: String?,
    sub: SubInfo?,
    query: String,
    onQuery: (String) -> Unit,
    onSelect: (VServer) -> Unit,
    onAddClipboard: () -> Unit,
    onAddLink: (String) -> Unit,
    onAddSub: (String) -> Unit,
    onTestPing: () -> Unit,
    onSort: () -> Unit,
    onRefreshSub: () -> Unit,
    onScanQr: () -> Unit,
    onGalleryQr: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    var dlg by remember { mutableStateOf<String?>(null) }
    var field by remember { mutableStateOf("") }
    val q = query.lowercase()
    val filtered = servers.filter { q.isBlank() || it.name.lowercase().contains(q) || it.proto.lowercase().contains(q) }
    val sug = filtered.filter { it.suggested }
    val all = filtered.filter { !it.suggested }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 28.dp, start = 18.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Servers", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, null) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Add from clipboard") }, { menu = false; onAddClipboard() })
                    DropdownMenuItem({ Text("Add config link…") }, { menu = false; dlg = "link" })
                    DropdownMenuItem({ Text("Add subscription…") }, { menu = false; dlg = "sub" })
                    DropdownMenuItem({ Text("Scan QR (camera)") }, { menu = false; onScanQr() })
                    DropdownMenuItem({ Text("QR from gallery") }, { menu = false; onGalleryQr() })
                    DropdownMenuItem({ Text("Test server latency") }, { menu = false; onTestPing() })
                    DropdownMenuItem({ Text("Sort by ping") }, { menu = false; onSort() })
                    DropdownMenuItem({ Text("Refresh subscription") }, { menu = false; onRefreshSub() })
                }
            }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).weight(1f).padding(horizontal = 18.dp)) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("📦", fontSize = 22.sp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (sub != null) "Subscription" else "No subscription", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(sub?.summary() ?: "single links only", fontSize = 11.sp, color = Color.Gray)
                        if (sub != null) UsageBar(sub)
                    }
                    TextButton(onRefreshSub) { Text("Refresh") }
                }
            }
            if (sug.isNotEmpty()) {
                SectionTitle("⚡ Best for you")
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column {
                        sug.forEach { s -> ServerRow(s, s.id == selectedId) { onSelect(s) } }
                    }
                }
            }
            SectionTitle("All servers · ${all.size}")
            if (filtered.isEmpty()) {
                Text(
                    "No servers yet — add your own from the ⋮ menu",
                    color = Color.Gray, fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 22.dp)
                )
            }
            Card(shape = RoundedCornerShape(18.dp)) {
                Column {
                    all.forEach { s -> ServerRow(s, s.id == selectedId) { onSelect(s) } }
                }
            }
            OutlinedTextField(
                query, onQuery, Modifier.fillMaxWidth().padding(vertical = 12.dp),
                placeholder = { Text("Search servers") }, singleLine = true,
                shape = RoundedCornerShape(99.dp)
            )
        }
    }
    if (dlg != null) {
        AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(if (dlg == "link") "Add config link" else "Add subscription URL") },
            text = {
                OutlinedTextField(field, { field = it }, singleLine = true, placeholder = { Text(if (dlg == "link") "vless://…" else "https://…") })
            },
            confirmButton = {
                TextButton({
                    if (dlg == "link") onAddLink(field) else onAddSub(field)
                    field = ""; dlg = null
                }) { Text("Add") }
            },
            dismissButton = { TextButton({ dlg = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(t, fontSize = 13.sp, color = Color.Gray, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
}

@Composable
private fun ServerRow(s: VServer, sel: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(s.flag, fontSize = 28.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            Text(s.proto, fontSize = 11.sp, color = Color.Gray, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                if (s.pingMs >= 0) "● ${s.pingMs} ms" else "● —",
                color = pingColor(s.pingMs), fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
            if (sel) Icon(Icons.Filled.Check, null, tint = Color(0xFF16A34A), modifier = Modifier.size(16.dp))
        }
    }
}

// ---------------- SETTINGS ----------------

@Composable
fun SettingsScreen(
    dark: Boolean,
    onDark: (Boolean) -> Unit,
    tun: Boolean,
    onTun: (Boolean) -> Unit,
    kill: Boolean,
    onKill: (Boolean) -> Unit,
    auto: Boolean,
    onAuto: (Boolean) -> Unit,
    coreVersion: String,
    appVersion: String,
    appTheme: String,
    onTheme: (String) -> Unit,
    appFont: String,
    onFont: (String) -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val ff = fontOf(appFont)
    val fw = fontWtOf(appFont)
    val base = LocalTextStyle.current.copy(fontFamily = ff, fontWeight = fw ?: FontWeight.Normal)
    ProvideTextStyle(base) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
            Text("Setup", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 10.dp))
            SectionTitle("App model")
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(6.dp)) {
                    OptRow("Golden home", "main design", true) {}
                }
            }
            SectionTitle("App theme")
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(6.dp)) {
                    listOf("graphite", "silver", "ocean", "violet", "emerald", "golden", "onyx").forEach { t ->
                        OptRow(t.replaceFirstChar { it.uppercase() }, themeDesc(t), t == appTheme) { onTheme(t) }
                    }
                }
            }
            SectionTitle("Font")
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(6.dp)) {
                    listOf("system" to "System · default", "syslight" to "Light · thin", "tahoma" to "Tahoma · clean", "serif" to "Serif · classic", "round" to "Rounded · soft").forEach { (f, d) ->
                        OptRow(d.substringBefore(" ·"), d.substringAfter(" · "), f == appFont) { onFont(f) }
                    }
                }
            }
            SectionTitle("Connection core")
            Card(shape = RoundedCornerShape(18.dp)) {
                Column {
                    SetRow("🧩", "Sing-box core", coreVersion.ifBlank { "VLESS · VMess · Trojan · SS · HY2" }, true, {})
                    SetRow("📦", "XHTTP · uTLS · gVisor TUN", "built into the core", false, {})
                    SetRow("⚡", "Direct", "Bypass VPN for local apps", false, {})
                }
            }
            SectionTitle("VPN options")
            Card(shape = RoundedCornerShape(18.dp)) {
                Column {
                    SetRow("🔀", "TUN mode", "Route all device traffic", tun, onTun)
                    SetRow("🛡️", "Kill switch", "Block net if VPN drops", kill, onKill)
                    SetRow("🔗", "Auto-connect", "Connect on launch", auto, onAuto)
                }
            }
            SectionTitle("DNS")
            Card(shape = RoundedCornerShape(18.dp)) {
                Column {
                    SetRow("🌍", "Remote DNS", "8.8.8.8 · proxied domains", true, {})
                    SetRow("🏠", "Direct DNS", "1.1.1.1 · direct domains", true, {})
                    SetRow("🚫", "Bypass LAN", "Never proxy local addresses", true, {})
                }
            }
            SectionTitle("Appearance")
            Card(shape = RoundedCornerShape(18.dp)) {
                Column { SetRow("🌙", "Dark mode", "", dark, onDark) }
            }
            SectionTitle("Help")
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text("Add servers from Servers tab (⋮ menu): paste a link, or add a subscription URL and Refresh.", fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Ping colors: under 100 · 100-200 · 200-400 · over 400 ms.", fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Global routes everything via VPN · Direct bypasses VPN · Auto picks per rules.", fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Press the power button to connect. If it fails, open Logs → Share and send vglass-log.txt.", fontSize = 12.sp)
                }
            }
            SectionTitle("About")
            Card(shape = RoundedCornerShape(18.dp)) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("ⓘ", fontSize = 20.sp)
                        Spacer(Modifier.width(10.dp))
                        Text("Version", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text(appVersion, color = Color.Gray, fontSize = 13.sp)
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable { uriHandler.openUri("https://t.me/imbl1ack") }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("✈", fontSize = 20.sp)
                        Spacer(Modifier.width(10.dp))
                        Text("Created by @imbl1ack", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun themeDesc(t: String): String = when (t) {
    "graphite" -> "dark gray"
    "silver" -> "light gray"
    "ocean" -> "deep blue"
    "violet" -> "dusk purple"
    "emerald" -> "forest green"
    "golden" -> "warm gold"
    else -> "pure black"
}

@Composable
private fun OptRow(title: String, sub: String, sel: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (sel) "●" else "○", fontSize = 16.sp, color = if (sel) Color(0xFF16A34A) else Color.Gray)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(sub, fontSize = 11.sp, color = Color.Gray)
        }
    }
}

@Composable
private fun SetRow(icon: String, title: String, sub: String, on: Boolean, toggle: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 20.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (sub.isNotBlank()) Text(sub, fontSize = 11.sp, color = Color.Gray)
        }
        Switch(on, { toggle(it) })
    }
}

// ---------------- LOGS ----------------

@Composable
fun LogsScreen(logs: List<String>, onClear: () -> Unit, coreVersion: String, coreLog: String, onShare: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text("Logs", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(8.dp))
        Card(Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                Text("app log · " + coreVersion.ifBlank { "core n/a" }, fontSize = 11.sp, color = Color.Gray)
                logs.forEach { Text(it, fontSize = 11.sp) }
                Spacer(Modifier.height(8.dp))
                Text("core log · sing-box", fontSize = 11.sp, color = Color.Gray)
                Text(coreLog.ifBlank { "(empty)" }, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClear, Modifier.weight(1f)) { Text("Clear") }
            Button(onShare, Modifier.weight(1f)) { Text("Share") }
        }
    }
}

@Composable
private fun SubStrip(sub: SubInfo, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📦", fontSize = 20.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Subscription", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(sub.summary(), fontSize = 11.sp, color = Color.Gray)
                }
                Text("›", fontSize = 18.sp, color = Color.Gray)
            }
            UsageBar(sub)
        }
    }
}

@Composable
private fun UsageBar(sub: SubInfo) {
    if (sub.total <= 0) return
    Spacer(Modifier.height(8.dp))
    Box(
        Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp))
            .background(Color.Gray.copy(alpha = 0.25f))
    ) {
        Box(
            Modifier.fillMaxWidth(sub.usedFraction()).height(8.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}
