package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AppLanguage
import com.example.model.FollowUpMessage
import com.example.model.LiveDetection
import com.example.model.ScanCategory
import com.example.model.ScanRecord
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "VisionAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val QUICK_DETECT_TIMEOUT_MS = 12_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class VisionAiService {

    private val fullAnalysisSchema = Schema.obj(
        properties = mapOf(
            "objectName" to Schema.string(description = "Clear, specific name of the main object, product, plant, animal, or technology"),
            "category" to Schema.enumeration(
                values = listOf("Object", "Product", "Plant", "Animal", "Technology"),
                description = "Exact best matching category"
            ),
            "confidence" to Schema.enumeration(
                values = listOf("High", "Medium", "Low"),
                description = "Identification confidence"
            ),
            "summary" to Schema.string(description = "Clear beginner-friendly 2-3 sentence summary"),
            "scienceExplanation" to Schema.string(description = "Detailed science behind it: biology, physics, chemistry, or natural principles"),
            "technologyDetails" to Schema.string(description = "Technology, engineering, design, materials, or how it is built/works"),
            "historyOrigin" to Schema.string(description = "History, discovery, origin, invention timeline, or evolution"),
            "usesList" to Schema.array(
                items = Schema.string(),
                description = "4 to 6 practical uses or applications"
            ),
            "advantagesList" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 clear advantages or benefits"
            ),
            "disadvantagesList" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 limitations or disadvantages"
            ),
            "positiveEffects" to Schema.array(
                items = Schema.string(),
                description = "3 to 4 positive effects on society, health, economy, or environment"
            ),
            "negativeEffects" to Schema.array(
                items = Schema.string(),
                description = "3 to 4 negative effects on society, health, economy, or environment"
            ),
        )
    )

    private val quickDetectSchema = Schema.obj(
        properties = mapOf(
            "objectName" to Schema.string(description = "Short name of the main visible subject"),
            "category" to Schema.enumeration(
                values = listOf("Object", "Product", "Plant", "Animal", "Technology"),
                description = "Best matching category"
            ),
            "confidence" to Schema.enumeration(
                values = listOf("High", "Medium", "Low"),
                description = "Detection confidence"
            ),
            "oneLiner" to Schema.string(description = "One very short friendly sentence describing what it is")
        )
    )

    private fun analysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = fullAnalysisSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun quickDetectConfig() = generationConfig {
        responseMimeType = "application/json"
        responseSchema = quickDetectSchema
        maxOutputTokens = 1024
        thinkingConfig = thinkingConfig {
            thinkingLevel = ThinkingLevel.MINIMAL
        }
    }

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = analysisConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = analysisConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val quickDetectModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = quickDetectConfig()
        )
    }

    private val primaryChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = chatConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = chatConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun quickDetectFrame(
        bitmap: Bitmap,
        language: AppLanguage
    ): LiveDetection? {
        val langInstruction = if (language == AppLanguage.HINDI) {
            "Respond in clear natural Hindi (Devanagari script) for objectName and oneLiner, while keeping category and confidence in English."
        } else {
            "Respond in clear, concise English."
        }
        val prompt = content {
            image(bitmap)
            text(
                "Quickly identify the single main subject in the center of this camera frame (object, product, plant, animal, or technology). " +
                    langInstruction
            )
        }
        return try {
            withTimeout(QUICK_DETECT_TIMEOUT_MS) {
                val buffer = StringBuilder()
                quickDetectModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                val jsonText = buffer.toString()
                if (jsonText.isBlank()) return@withTimeout null
                val json = JSONObject(jsonText)
                val name = json.optString("objectName").trim()
                if (name.isEmpty()) return@withTimeout null
                LiveDetection(
                    objectName = name,
                    category = ScanCategory.fromKey(json.optString("category")),
                    confidence = json.optString("confidence", "Medium"),
                    oneLiner = json.optString("oneLiner", "")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Quick live detection skipped/failed", e)
            null
        }
    }

    suspend fun analyzeImageDetailed(
        bitmap: Bitmap,
        language: AppLanguage,
        hintObjectName: String? = null
    ): ScanRecord {
        val langDirective = if (language == AppLanguage.HINDI) {
            "Write ALL human-readable fields (objectName, summary, scienceExplanation, technologyDetails, historyOrigin, usesList, advantagesList, disadvantagesList, positiveEffects, negativeEffects) in clear, beginner-friendly, natural Hindi (Devanagari script). Keep category and confidence in exact English enum values."
        } else {
            "Write ALL fields in clear, beginner-friendly, engaging English."
        }
        val hintClause = if (!hintObjectName.isNullOrBlank()) {
            " Note: initial preview hint was '$hintObjectName', verify carefully from the image."
        } else {
            ""
        }
        val prompt = content {
            image(bitmap)
            text(
                "You are Smart Vision AI, an expert educational encyclopedia scanner. " +
                    "Identify the primary object, product, plant, animal, or technology in this image and explain EVERYTHING in rich, accessible detail: " +
                    "science, technology/engineering, history/origin, practical uses, advantages, disadvantages, positive effects, and negative effects. " +
                    "Keep explanations accurate, structured, and easy for beginners to understand. " +
                    langDirective + hintClause
            )
        }

        val jsonString = runWithFallback(primaryAnalysisModel, fallbackAnalysisModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty response. Please try again.")
        }
        return parseScanRecord(jsonString, language)
    }

    suspend fun translateScanRecord(
        record: ScanRecord,
        targetLanguage: AppLanguage
    ): ScanRecord {
        val langDirective = if (targetLanguage == AppLanguage.HINDI) {
            "Translate and naturally adapt ALL human-readable fields into clear, natural Hindi (Devanagari script). Keep category and confidence in exact English enum values."
        } else {
            "Translate and naturally adapt ALL human-readable fields into clear, engaging English. Keep category and confidence in exact English enum values."
        }
        val sourceJson = JSONObject().apply {
            put("objectName", record.objectName)
            put("category", record.category)
            put("confidence", record.confidence)
            put("summary", record.summary)
            put("scienceExplanation", record.scienceExplanation)
            put("technologyDetails", record.technologyDetails)
            put("historyOrigin", record.historyOrigin)
            put("usesList", JSONArray(record.usesList))
            put("advantagesList", JSONArray(record.advantagesList))
            put("disadvantagesList", JSONArray(record.disadvantagesList))
            put("positiveEffects", JSONArray(record.positiveEffects))
            put("negativeEffects", JSONArray(record.negativeEffects))
        }.toString()

        val prompt = "$langDirective Return the complete structured object for this scan entry:\n$sourceJson"

        val jsonString = runWithFallback(primaryAnalysisModel, fallbackAnalysisModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty translation.")
        }
        val parsed = parseScanRecord(jsonString, targetLanguage)
        return record.copy(
            objectName = parsed.objectName,
            category = parsed.category,
            confidence = parsed.confidence,
            language = targetLanguage.code,
            summary = parsed.summary,
            scienceExplanation = parsed.scienceExplanation,
            technologyDetails = parsed.technologyDetails,
            historyOrigin = parsed.historyOrigin,
            usesList = parsed.usesList,
            advantagesList = parsed.advantagesList,
            disadvantagesList = parsed.disadvantagesList,
            positiveEffects = parsed.positiveEffects,
            negativeEffects = parsed.negativeEffects,
        )
    }

    suspend fun askFollowUpStreaming(
        scan: ScanRecord,
        history: List<FollowUpMessage>,
        question: String,
        language: AppLanguage,
        onPartialText: (String) -> Unit
    ): String {
        val contextBrief = buildString {
            appendLine("You are Smart Vision AI answering a beginner-friendly follow-up question about a scanned item.")
            appendLine("Item: ${scan.objectName} (${scan.category})")
            appendLine("Summary: ${scan.summary}")
            appendLine("Science: ${scan.scienceExplanation}")
            appendLine("Technology: ${scan.technologyDetails}")
            appendLine("History: ${scan.historyOrigin}")
            if (scan.usesList.isNotEmpty()) appendLine("Uses: ${scan.usesList.joinToString("; ")}")
            if (scan.advantagesList.isNotEmpty()) appendLine("Advantages: ${scan.advantagesList.joinToString("; ")}")
            if (scan.disadvantagesList.isNotEmpty()) appendLine("Disadvantages: ${scan.disadvantagesList.joinToString("; ")}")
            if (language == AppLanguage.HINDI) {
                appendLine("IMPORTANT: Reply clearly in natural Hindi (Devanagari script), concise and easy to understand.")
            } else {
                appendLine("IMPORTANT: Reply clearly in concise, beginner-friendly English.")
            }
        }

        val chatHistory = mutableListOf<Content>(
            content("user") { text(contextBrief) },
            content("model") {
                text(
                    if (language == AppLanguage.HINDI) {
                        "बिल्कुल! मैं ${scan.objectName} के बारे में आपके सवालों का आसान हिंदी में जवाब देने के लिए तैयार हूँ।"
                    } else {
                        "Got it! I'm ready to answer your follow-up questions about ${scan.objectName} clearly and simply."
                    }
                )
            }
        )

        history.takeLast(12).forEach { msg ->
            val role = if (msg.role == "model") "model" else "user"
            if (msg.text.isNotBlank()) {
                chatHistory.add(content(role) { text(msg.text) })
            }
        }

        val reply = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(question).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (reply.isBlank()) {
            throw IllegalStateException("AI returned an empty answer. Please try again.")
        }
        return reply
    }

    private fun parseScanRecord(jsonString: String, language: AppLanguage): ScanRecord {
        val json = JSONObject(jsonString)
        return ScanRecord(
            objectName = json.optString("objectName", "Identified Subject").trim().take(160),
            category = ScanCategory.fromKey(json.optString("category")).key,
            confidence = json.optString("confidence", "High").trim().take(40),
            language = language.code,
            summary = json.optString("summary", "").trim().take(1000),
            scienceExplanation = json.optString("scienceExplanation", "").trim().take(4000),
            technologyDetails = json.optString("technologyDetails", "").trim().take(4000),
            historyOrigin = json.optString("historyOrigin", "").trim().take(4000),
            usesList = json.optStringList("usesList"),
            advantagesList = json.optStringList("advantagesList"),
            disadvantagesList = json.optStringList("disadvantagesList"),
            positiveEffects = json.optStringList("positiveEffects"),
            negativeEffects = json.optStringList("negativeEffects"),
            pinned = false
        )
    }

    private fun JSONObject.optStringList(key: String): List<String> {
        val array = optJSONArray(key) ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optString(i).trim()
                if (item.isNotEmpty() && size < 12) {
                    add(item.take(500))
                }
            }
        }
    }
}
