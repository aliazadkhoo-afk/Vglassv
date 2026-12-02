package com.vglass.app

import android.webkit.JavascriptInterface

/** JS bridge for the WebView UI (window.VGlass). All calls arrive on a
 *  background thread; methods that touch UI post to the main thread. */
class VGlassBridge(private val act: MainActivity) {

    @JavascriptInterface
    fun getServers(): String = act.uiGetServers()

    @JavascriptInterface
    fun pick(id: String): String = act.uiPick(id)

    @JavascriptInterface
    fun pingAll(): String = act.uiPingAll()

    @JavascriptInterface
    fun connect(): String = act.uiConnect()

    @JavascriptInterface
    fun disconnect(): String = act.uiDisconnect()

    @JavascriptInterface
    fun getState(): String = act.uiState()

    @JavascriptInterface
    fun addLink(link: String): String = act.uiAddLink(link)

    @JavascriptInterface
    fun addSub(url: String): String = act.uiAddSub(url)

    @JavascriptInterface
    fun refreshSub(): String = act.uiRefreshSub()

    @JavascriptInterface
    fun saveOrder(ids: String): String = act.uiSaveOrder(ids)

    @JavascriptInterface
    fun quota(): String = act.uiQuota()

    @JavascriptInterface
    fun tiles(): String = act.uiTiles()

    @JavascriptInterface
    fun appLogs(): String = act.uiLogs()

    @JavascriptInterface
    fun clearLogs(): String = act.uiClearLogs()

    @JavascriptInterface
    fun copyLog(t: String): String = act.uiCopyLog(t)

    @JavascriptInterface
    fun appInfo(): String = act.uiAppInfo()
}
