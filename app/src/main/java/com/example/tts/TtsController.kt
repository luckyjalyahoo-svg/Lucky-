package com.example.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "TtsController"

class TtsController(context: Context) {

    private var tts: TextToSpeech? = null
    private var isInitialized = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _activeSpeechId = MutableStateFlow<String?>(null)
    val activeSpeechId: StateFlow<String?> = _activeSpeechId.asStateFlow()

    private val _ttsNotice = MutableStateFlow<String?>(null)
    val ttsNotice: StateFlow<String?> = _ttsNotice.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            isInitialized = (status == TextToSpeech.SUCCESS)
            if (isInitialized) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        _activeSpeechId.value = null
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        _activeSpeechId.value = null
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                        _activeSpeechId.value = null
                    }
                })
            } else {
                Log.w(TAG, "TextToSpeech initialization failed with status $status")
                _ttsNotice.value = "Voice playback engine is unavailable on this device."
            }
        }
    }

    fun speak(
        text: String,
        language: AppLanguage,
        speechRate: Float = 0.95f,
        itemId: String? = null
    ) {
        val engine = tts
        if (engine == null || !isInitialized) {
            _ttsNotice.value = "Voice engine is still starting. Please try again in a moment."
            return
        }
        if (text.isBlank()) return

        _ttsNotice.value = null
        val targetLocale = if (language == AppLanguage.HINDI) {
            Locale.forLanguageTag("hi-IN")
        } else {
            Locale.forLanguageTag("en-IN")
        }
        val langResult = engine.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (language == AppLanguage.ENGLISH) {
                engine.setLanguage(Locale.US)
            } else {
                _ttsNotice.value = "Hindi voice pack is not installed on this device; reading with system default voice."
            }
        }

        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.5f))
        val utteranceId = UUID.randomUUID().toString()
        _activeSpeechId.value = itemId ?: utteranceId
        _isSpeaking.value = true

        // Split long texts cleanly below TTS max chunk size
        val maxLen = TextToSpeech.getMaxSpeechInputLength().coerceAtLeast(1000)
        val chunks = chunkText(text, maxLen - 100)
        chunks.forEachIndexed { index, part ->
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val partId = if (index == chunks.lastIndex) utteranceId else "$utteranceId-$index"
            engine.speak(part, mode, Bundle(), partId)
        }
    }

    fun stop() {
        tts?.stop()
        _isSpeaking.value = false
        _activeSpeechId.value = null
    }

    fun clearNotice() {
        _ttsNotice.value = null
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }

    private fun chunkText(text: String, maxChunk: Int): List<String> {
        if (text.length <= maxChunk) return listOf(text)
        val result = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            val end = (start + maxChunk).coerceAtMost(text.length)
            val splitAt = if (end < text.length) {
                val period = text.lastIndexOf('.', end)
                if (period > start + maxChunk / 2) period + 1 else end
            } else {
                end
            }
            result.add(text.substring(start, splitAt).trim())
            start = splitAt
        }
        return result.filter { it.isNotEmpty() }
    }
}
