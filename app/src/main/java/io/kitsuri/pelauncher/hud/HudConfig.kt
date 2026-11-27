package io.kitsuri.pelauncher.hud

import android.content.Context

enum class HudCorner(val label: String) {
    TOP_LEFT("Top left"),
    TOP_RIGHT("Top right"),
    BOTTOM_LEFT("Bottom left"),
    BOTTOM_RIGHT("Bottom right")
}

/** HUD settings, persisted in SharedPreferences. Read by the overlay while the game runs. */
class HudConfig(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("hud", Context.MODE_PRIVATE)

    private fun bool(key: String, def: Boolean) = prefs.getBoolean(key, def)
    private fun putBool(key: String, v: Boolean) = prefs.edit().putBoolean(key, v).apply()

    var enabled: Boolean
        get() = bool("enabled", true)
        set(v) = putBool("enabled", v)
    var showFps: Boolean
        get() = bool("fps", true)
        set(v) = putBool("fps", v)
    var showCps: Boolean
        get() = bool("cps", true)
        set(v) = putBool("cps", v)
    var showClock: Boolean
        get() = bool("clock", false)
        set(v) = putBool("clock", v)
    var showBattery: Boolean
        get() = bool("battery", false)
        set(v) = putBool("battery", v)
    var showRam: Boolean
        get() = bool("ram", false)
        set(v) = putBool("ram", v)

    var corner: HudCorner
        get() = runCatching { HudCorner.valueOf(prefs.getString("corner", null) ?: "") }
            .getOrDefault(HudCorner.TOP_LEFT)
        set(v) = prefs.edit().putString("corner", v.name).apply()

    var scale: Float
        get() = prefs.getFloat("scale", 1f).coerceIn(0.6f, 2f)
        set(v) = prefs.edit().putFloat("scale", v.coerceIn(0.6f, 2f)).apply()

    var opacity: Float
        get() = prefs.getFloat("opacity", 0.9f).coerceIn(0.2f, 1f)
        set(v) = prefs.edit().putFloat("opacity", v.coerceIn(0.2f, 1f)).apply()
}
