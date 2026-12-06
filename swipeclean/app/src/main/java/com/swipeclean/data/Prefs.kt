package com.swipeclean.data

import android.content.Context

/** Preferencias simples que se recuerdan entre sesiones. */
interface Prefs {
    var mode: Mode
    var soundOn: Boolean
}

class SharedPrefs(context: Context) : Prefs {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    override var mode: Mode
        get() = runCatching { Mode.valueOf(sp.getString("mode", null)!!) }.getOrDefault(Mode.MIXED)
        set(v) = sp.edit().putString("mode", v.name).apply()

    override var soundOn: Boolean
        get() = sp.getBoolean("sound", true)
        set(v) = sp.edit().putBoolean("sound", v).apply()
}
