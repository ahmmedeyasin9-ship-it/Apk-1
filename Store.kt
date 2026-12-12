package com.archer.ai

import android.content.Context
import org.json.JSONArray

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("archer", Context.MODE_PRIVATE)

    private fun str(k: String, d: String) = p.getString(k, d) ?: d
    private fun put(k: String, v: String) = p.edit().putString(k, v).apply()

    var apiKey: String
        get() = str("key", "")
        set(v) = put("key", v.trim())
    var model: String
        get() = str("model", "")
        set(v) = put("model", v.trim())
    var userName: String
        get() = str("name", "")
        set(v) = put("name", v.trim())
    var lang: String
        get() = str("lang", "bn")
        set(v) = put("lang", v)
    var soul: String
        get() = str(
            "soul",
            "Tumi ARCHER, user-er personal AI assistant. Bondhur moto, chotto kore, smart bhabe kotha bolo. Thikthak, ektu mojar, kintu kaaj-e serious."
        )
        set(v) = put("soul", v)

    var asked: Boolean
        get() = p.getBoolean("asked", false)
        set(v) = p.edit().putBoolean("asked", v).apply()
    var setupShown: Boolean
        get() = p.getBoolean("setupShown", false)
        set(v) = p.edit().putBoolean("setupShown", v).apply()

    val langTag get() = if (lang == "bn") "bn-BD" else "en-US"

    fun list(name: String): MutableList<String> {
        val out = mutableListOf<String>()
        try {
            val a = JSONArray(str(name, "[]"))
            for (i in 0 until a.length()) out.add(a.getString(i))
        } catch (_: Exception) {
        }
        return out
    }

    private fun save(name: String, l: List<String>) = put(name, JSONArray(l).toString())
    fun add(name: String, s: String) {
        if (s.isBlank()) return
        val l = list(name); l.add(s.trim()); save(name, l)
    }

    fun removeAt(name: String, i: Int) {
        val l = list(name); if (i in l.indices) { l.removeAt(i); save(name, l) }
    }

    fun clear(name: String) = save(name, emptyList())
}
