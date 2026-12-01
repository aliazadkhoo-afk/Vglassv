package com.vglass.app

import android.util.Log

/**
 * Thin wrapper around the vglasscore AAR (built in CI from src/android/core).
 * Every call is guarded so the app never crashes if the core is missing.
 */
object CoreBridge {
    @Volatile var available = false
        private set

    fun version(): String = try {
        vglasscore.vglasscore.Vglasscore.version().also { available = true }
    } catch (t: Throwable) {
        "core missing (${t.message})"
    }

    fun init(onProtect: (Int) -> Unit) {
        try {
            vglasscore.vglasscore.Vglasscore.init(
                object : vglasscore.vglasscore.ProtectCallback {
                    override fun protect(p0: Int) {
                        try { onProtect(p0) } catch (_: Exception) { }
                    }
                }
            )
        } catch (t: Throwable) {
            Log.e("VGlass", "core init failed", t)
        }
    }

    /** Returns "" on success, error text otherwise. */
    fun start(configJson: String, tunFd: Int): String = try {
        vglasscore.vglasscore.Vglasscore.start(configJson, tunFd)
        available = true
        ""
    } catch (t: Throwable) {
        t.message ?: t.toString()
    }

    fun stop() {
        try { vglasscore.vglasscore.Vglasscore.stop() } catch (_: Throwable) { }
    }

    fun running(): Boolean = try {
        vglasscore.vglasscore.Vglasscore.running()
    } catch (_: Throwable) { false }
}
