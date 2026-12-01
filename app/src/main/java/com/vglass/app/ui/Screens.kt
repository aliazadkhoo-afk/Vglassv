package com.vglass.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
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

// ---------------- CONNECT ----------------

@Composable
fun ConnectScreen(
    connected: Boolean,
    elapsed: String,
    down: String,
    up: String,
    current: VServer?,
    sub: SubInfo?,
    mode: String,
    onMode: (String) -> Unit,
    onToggle: () -> Unit,
    onPickServer: () -> Unit,
    appVersion: String
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("VGlass", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text("sing-box core · glass UI · v" + appVersion, fontSize = 12.sp, color = Color.Gray)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Global", "Direct", "Auto").forEach { m ->
                val sel = m == mode
                Text(
                    m, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    color = if (sel) Color.White else Color.DarkGray,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (sel) Color(0xFF1C1C1E) else Color(0xFFE4E7EF))
                        .clickable { onMode(m) }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
        Spacer(Modifier.height(26.dp))
        sub?.let { si ->
            SubStrip(si) { onPickServer() }
            Spacer(Modifier.height(12.dp))
        }
        val glow = if (connected) Color(0xFFA7F3C9) else Color(0xFFDBEAFE)
        Box(
            Modifier.size(210.dp).clip(CircleShape).background(glow).clickable { onToggle() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(150.dp).clip(CircleShape)
                    .background(if (connected) Color(0xFFD1FAE5) else MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.PowerSettingsNew, contentDescription = null,
                    tint = if (connected) Color(0xFF14532D) else Color(0xFF1E3A5F),
                    modifier = Modifier.size(64.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            if (connected) "Connected" else "Not connected",
            fontSize = 32.sp, fontWeight = FontWeight.ExtraBold
        )
        Text(
            if (connected) elapsed else "Your traffic isn't protected yet",
            color = if (connected) Color(0xFF16A34A) else Color.Gray,
            fontWeight = if (connected) FontWeight.Bold else FontWeight.Normal
        )
        Spacer(Modifier.height(14.dp))
        current?.let { s ->
            Card(
                Modifier.fillMaxWidth().clickable { onPickServer() },
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.flag, fontSize = 30.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(s.proto, fontSize = 12.sp, color = Color.Gray)
                    }
                    Text(
                        if (s.pingMs >= 0) "${s.pingMs} ms" else "—",
                        color = pingColor(s.pingMs), fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SpeedCard("↓", down, "Download", Modifier.weight(1f))
            SpeedCard("↑", up, "Upload", Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onToggle, Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(22.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (connected) Color(0xFFB9E8C7) else Color(0xFFC7DBFC),
                contentColor = if (connected) Color(0xFF14532D) else Color(0xFF3B5B8A)
            )
        ) { Text(if (connected) "Disconnect" else "Connect", fontSize = 17.sp) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SpeedCard(arrow: String, value: String, label: String, modifier: Modifier = Modifier) {
    Card(
        modifier, shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(arrow, fontSize = 18.sp)
            Text(value, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(label, fontSize = 11.sp, color = Color.Gray)
        }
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
    onRefreshSub: () -> Unit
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
    appVersion: String
) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 10.dp))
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
                Text("Add servers from Servers tab (⋮ menu): paste a link, or add a subscription URL and Refresh.", fontSize = 12.sp, color = Color.Gray)
                Spacer(Modifier.height(6.dp))
                Text("Press the power button to connect. If it fails, open Logs → Share and send vglass-log.txt.", fontSize = 12.sp, color = Color.Gray)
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
                Spacer(Modifier.width(8.dp))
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
