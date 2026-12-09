package com.jesusm.volcontroller.data

import android.content.Context
import android.content.SharedPreferences

/** Stores values in the app's private SharedPreferences. TODO: encrypt tokens with the Android Keystore. */
class SharedPreferencesStore(context: Context) : KeyValueStore {
    private val prefs: SharedPreferences = context.getSharedPreferences("volcontroller", Context.MODE_PRIVATE)

    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    override fun remove(key: String) { prefs.edit().remove(key).apply() }
}
