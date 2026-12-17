package com.pranshulgg.recordmaster.helpers

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONObject

/**
 * RecordMaster's appearance preferences. Only the string/bool accessors used by
 * the existing settings screens are kept; feature preferences live in
 * [com.pranshulgg.recordmaster.core.data.PreferencesManager].
 */
object PreferencesHelper {

    private const val PREF_NAME = "app_prefs"
    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        if (!::prefs.isInitialized) {
            prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        }
    }

    fun setString(key: String, value: String) {
        prefs.edit { putString(key, value) }
    }

    fun getString(key: String): String? = prefs.getString(key, null)

    fun setBool(key: String, value: Boolean) {
        prefs.edit { putBoolean(key, value) }
    }

    fun getBool(key: String): Boolean? =
        if (prefs.contains(key)) prefs.getBoolean(key, false) else null

    /** Serializes legacy appearance/automation flags for the safe backup. */
    fun exportJson(): String {
        val root = JSONObject()
        prefs.all.forEach { (key, value) -> root.put(key, value) }
        return root.toString()
    }

    /** Restores legacy flags from a safe backup. */
    fun importJson(json: String) {
        val root = JSONObject(json)
        prefs.edit { editor ->
            editor.clear()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                when (val value = root.get(key)) {
                    is Boolean -> editor.putBoolean(key, value)
                    is String -> editor.putString(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Double -> editor.putFloat(key, value.toFloat())
                    is Float -> editor.putFloat(key, value)
                    else -> Unit
                }
            }
        }
    }
}
