package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppLanguage(val code: String, val label: String, val nativeLabel: String) {
    ENGLISH("en", "English", "EN"),
    HINDI("hi", "Hindi", "हिंदी");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class ScanCategory(val key: String, val labelEn: String, val labelHi: String) {
    OBJECT("Object", "Object", "वस्तु"),
    PRODUCT("Product", "Product", "उत्पाद"),
    PLANT("Plant", "Plant", "पौधा"),
    ANIMAL("Animal", "Animal", "जानवर"),
    TECHNOLOGY("Technology", "Technology", "तकनीक");

    fun displayName(language: AppLanguage): String =
        if (language == AppLanguage.HINDI) labelHi else labelEn

    companion object {
        fun fromKey(raw: String?): ScanCategory =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: OBJECT
    }
}

@Keep
@IgnoreExtraProperties
data class ScanRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val objectName: String = "",
    val category: String = ScanCategory.OBJECT.key,
    val confidence: String = "High",
    val language: String = AppLanguage.ENGLISH.code,
    val summary: String = "",
    val scienceExplanation: String = "",
    val technologyDetails: String = "",
    val historyOrigin: String = "",
    val usesList: List<String> = emptyList(),
    val advantagesList: List<String> = emptyList(),
    val disadvantagesList: List<String> = emptyList(),
    val positiveEffects: List<String> = emptyList(),
    val negativeEffects: List<String> = emptyList(),
    val pinned: Boolean = false,
    val localImagePath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val scanCategory: ScanCategory
        get() = ScanCategory.fromKey(category)

    val appLanguage: AppLanguage
        get() = AppLanguage.fromCode(language)

    fun buildSpeechText(): String = buildString {
        if (appLanguage == AppLanguage.HINDI) {
            append(objectName).append(". ")
            append(summary).append(" ")
            if (scienceExplanation.isNotBlank()) append("विज्ञान: ").append(scienceExplanation).append(" ")
            if (technologyDetails.isNotBlank()) append("तकनीक: ").append(technologyDetails).append(" ")
            if (historyOrigin.isNotBlank()) append("इतिहास: ").append(historyOrigin).append(" ")
            if (usesList.isNotEmpty()) append("उपयोग: ").append(usesList.joinToString(", ")).append(". ")
            if (advantagesList.isNotEmpty()) append("फायदे: ").append(advantagesList.joinToString(", ")).append(". ")
            if (disadvantagesList.isNotEmpty()) append("नुकसान: ").append(disadvantagesList.joinToString(", ")).append(". ")
            if (positiveEffects.isNotEmpty()) append("सकारात्मक प्रभाव: ").append(positiveEffects.joinToString(", ")).append(". ")
            if (negativeEffects.isNotEmpty()) append("नकारात्मक प्रभाव: ").append(negativeEffects.joinToString(", ")).append(".")
        } else {
            append(objectName).append(". ")
            append(summary).append(" ")
            if (scienceExplanation.isNotBlank()) append("Science: ").append(scienceExplanation).append(" ")
            if (technologyDetails.isNotBlank()) append("Technology: ").append(technologyDetails).append(" ")
            if (historyOrigin.isNotBlank()) append("History: ").append(historyOrigin).append(" ")
            if (usesList.isNotEmpty()) append("Uses: ").append(usesList.joinToString(", ")).append(". ")
            if (advantagesList.isNotEmpty()) append("Advantages: ").append(advantagesList.joinToString(", ")).append(". ")
            if (disadvantagesList.isNotEmpty()) append("Disadvantages: ").append(disadvantagesList.joinToString(", ")).append(". ")
            if (positiveEffects.isNotEmpty()) append("Positive effects: ").append(positiveEffects.joinToString(", ")).append(". ")
            if (negativeEffects.isNotEmpty()) append("Negative effects: ").append(negativeEffects.joinToString(", ")).append(".")
        }
    }

    fun buildShareSummary(): String = buildString {
        appendLine("Smart Vision AI — $objectName (${scanCategory.displayName(appLanguage)})")
        appendLine()
        appendLine(summary)
        if (scienceExplanation.isNotBlank()) {
            appendLine()
            appendLine(if (appLanguage == AppLanguage.HINDI) "विज्ञान: $scienceExplanation" else "Science: $scienceExplanation")
        }
        if (technologyDetails.isNotBlank()) {
            appendLine()
            appendLine(if (appLanguage == AppLanguage.HINDI) "तकनीक: $technologyDetails" else "Technology: $technologyDetails")
        }
        if (historyOrigin.isNotBlank()) {
            appendLine()
            appendLine(if (appLanguage == AppLanguage.HINDI) "इतिहास: $historyOrigin" else "History: $historyOrigin")
        }
        if (usesList.isNotEmpty()) {
            appendLine()
            appendLine(if (appLanguage == AppLanguage.HINDI) "उपयोग:" else "Uses:")
            usesList.forEach { appendLine("• $it") }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class FollowUpMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val language: String = AppLanguage.ENGLISH.code,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class LiveDetection(
    val objectName: String,
    val category: ScanCategory,
    val confidence: String,
    val oneLiner: String,
    val timestampMs: Long = System.currentTimeMillis()
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ScanAnalysisState {
    data object Idle : ScanAnalysisState
    data class Analyzing(val stageLabel: String) : ScanAnalysisState
    data class Error(val message: String) : ScanAnalysisState
}
