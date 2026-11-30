package com.vglass.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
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

class MainActivity : ComponentActivity() {

    private val prefs by lazy { getSharedPreferences("vglass", Context.MODE_PRIVATE) }
    private val servers = mutableStateListOf<VServer>()
    private var selectedId by mutableStateOf<String?>(null)
    private var connected by mutableStateOf(false)
    private var elapsedSec by mutableLongStateOf(0L)
    private var tab by mutableStateOf(0)
    private var query by mutableStateOf("")
    private var mode by mutableStateOf("Global")
    private var dark by mutableStateOf(false)
    private var tun by mutableStateOf(true)
    private var kill by mutableStateOf(false)
    private var auto by mutableStateOf(true)
    private val logs = mutableStateListOf(
        "12:00:01 core started (Xray 1.8)",
        "12:00:02 inbound ready"
    )

    private val vpnPerm =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            if (r.resultCode == Activity.RESULT_OK) startVpn()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        servers.addAll(ServerStore.load(prefs))
        if (servers.isNotEmpty() && selectedId == null) selectedId = servers[3.coerceAtMost(servers.size - 1)].id
        setContent {
            val scope = rememberCoroutineScope()
            LaunchedEffect(connected) {
                while (connected) {
                    delay(1000)
                    elapsedSec++
                }
            }
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Surface {
                    Scaffold(
                        bottomBar = {
                            NavigationBar {
                                NavItem(0, "Connect", Icons.Filled.Home)
                                NavItem(1, "Servers", Icons.Filled.List)
                                NavItem(2, "Settings", Icons.Filled.Settings)
                                NavItem(3, "Logs", Icons.Filled.List)
                            }
                        }
                    ) { pad ->
                        Surface(Modifier.padding(pad)) {
                            when (tab) {
                                0 -> ConnectScreen(
                                    connected = connected,
                                    elapsed = fmt(elapsedSec),
                                    down = if (connected) "%.1f MB/s".format(8 + Math.random() * 12) else "0 MB/s",
                                    up = if (connected) "%.1f MB/s".format(1 + Math.random() * 3) else "0 MB/s",
                                    current = servers.find { it.id == selectedId },
                                    mode = mode,
                                    onMode = { mode = it },
                                    onToggle = { toggleVpn() },
                                    onPickServer = { tab = 1 }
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
                                                val list = ServerStore.fetchSubscription(url)
                                                servers.addAll(list); persist()
                                                log("subscription: ${list.size} servers")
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
                                    onRefreshSub = { log("subscription refreshed") }
                                )
                                2 -> SettingsScreen(dark, { dark = it }, tun, { tun = it }, kill, { kill = it }, auto, { auto = it })
                                else -> LogsScreen(logs.toList(), { logs.clear() })
                            }
                        }
                    }
                }
            }
            // traffic baseline
            TrafficStats.getTotalRxBytes()
        }
    }

    @androidx.compose.runtime.Composable
    private fun NavItem(idx: Int, label: String, icon: ImageVector) {
        NavigationBarItem(
            selected = tab == idx, onClick = { tab = idx },
            icon = { Icon(icon, null) }, label = { Text(label) }
        )
    }

    private fun toggleVpn() {
        if (connected) {
            startService(Intent(this, VGlassVpnService::class.java).setAction(VGlassVpnService.ACTION_DISCONNECT))
            connected = false
            log("disconnected")
        } else {
            val prep = VpnService.prepare(this)
            if (prep != null) vpnPerm.launch(prep) else startVpn()
        }
    }

    private fun startVpn() {
        val s = servers.find { it.id == selectedId } ?: return
        startService(
            Intent(this, VGlassVpnService::class.java)
                .setAction(VGlassVpnService.ACTION_CONNECT)
                .putExtra(VGlassVpnService.EXTRA_NAME, s.name)
        )
        connected = true
        elapsedSec = 0
        log("connected to ${s.name}")
    }

    private fun persist() = ServerStore.save(prefs, servers.toList())

    private fun log(s: String) {
        logs.add(0, s)
        if (logs.size > 200) logs.removeAt(logs.size - 1)
    }

    private fun fmt(s: Long): String {
        val h = s / 3600; val m = (s % 3600) / 60; val x = s % 60
        return "%02d:%02d:%02d".format(h, m, x)
    }
}
