package com.example.data

import android.content.Context
import com.example.model.AppLanguage

class PreferencesManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "smart_vision_prefs",
        Context.MODE_PRIVATE
    )

    fun getLanguage(): AppLanguage =
        AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.ENGLISH.code))

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    fun getAutoScanEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_SCAN, false)

    fun setAutoScanEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SCAN, enabled).apply()
    }

    fun getSpeechRate(): Float =
        prefs.getFloat(KEY_SPEECH_RATE, 0.95f).coerceIn(0.6f, 1.5f)

    fun setSpeechRate(rate: Float) {
        prefs.edit().putFloat(KEY_SPEECH_RATE, rate.coerceIn(0.6f, 1.5f)).apply()
    }

    private companion object {
        const val KEY_LANGUAGE = "preferred_language"
        const val KEY_AUTO_SCAN = "auto_scan_enabled"
        const val KEY_SPEECH_RATE = "tts_speech_rate"
    }
}
