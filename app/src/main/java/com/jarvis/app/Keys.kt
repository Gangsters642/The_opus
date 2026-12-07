package com.jarvis.app

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

object Keys {
    const val ANTHROPIC = "anthropic"
    const val ELEVEN = "eleven"
    const val VOICE_ID = "voice_id"
    const val MODEL = "model"

    private fun prefs(c: Context) = EncryptedSharedPreferences.create(
        c,
        "jarvis_secure",
        MasterKey.Builder(c).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun get(c: Context, key: String): String = prefs(c).getString(key, "") ?: ""

    fun save(c: Context, values: Map<String, String>) {
        prefs(c).edit().apply { values.forEach { (k, v) -> putString(k, v) } }.apply()
    }
}
