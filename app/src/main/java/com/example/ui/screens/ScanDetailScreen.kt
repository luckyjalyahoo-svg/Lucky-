package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AppLanguage
import com.example.model.FollowUpMessage
import com.example.model.ScanRecord
import com.example.ui.components.CategoryBadge
import com.example.ui.components.VoiceEqualizerBars
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryContainerColor
import com.example.ui.components.categoryIcon
import com.example.ui.components.formatScanTimestamp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldContainer
import com.example.ui.theme.BioEmerald
import com.example.ui.theme.BioEmeraldContainer
import com.example.ui.theme.CoralRose
import com.example.ui.theme.CoralRoseContainer
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoContainer
import com.example.ui.theme.InkDark
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanContainer
import com.example.ui.theme.SkyPulse
import com.example.ui.theme.bodyFontForLanguage
import java.io.File

@Composable
fun ScanDetailScreen(
    scan: ScanRecord,
    messages: List<FollowUpMessage>,
    streamingAnswer: String?,
    isAskingFollowUp: Boolean,
    isTranslating: Boolean,
    isSpeaking: Boolean,
    activeSpeechId: String?,
    onBack: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onToggleSpeak: () -> Unit,
    onTranslate: (AppLanguage) -> Unit,
    onAskFollowUp: (String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var questionInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scanLang = scan.appLanguage
    val fontFamily = bodyFontForLanguage(scanLang.code)
    val isSpeakingThis = isSpeaking && activeSpeechId == scan.id
    val hasLocalImage = !scan.localImagePath.isNullOrBlank() && File(scan.localImagePath).exists()

    val suggestedQuestions = remember(scanLang, scan.objectName) {
        if (scanLang == AppLanguage.HINDI) {
            listOf(
                "इसे आसान भाषा में समझाएं",
                "क्या यह पर्यावरण के अनुकूल है?",
                "इसके 3 रोचक तथ्य बताएं",
                "भविष्य में इसका क्या उपयोग होगा?"
            )
        } else {
            listOf(
                "Explain it simply for beginners",
                "Is it eco-friendly?",
                "Share 3 fun facts",
                "What is its future?"
            )
        }
    }

    LaunchedEffect(messages.size, streamingAnswer) {
        if (!streamingAnswer.isNullOrEmpty()) {
            listState.animateScrollToItem(listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .imePadding()
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, scan.objectName)
                            putExtra(Intent.EXTRA_TEXT, scan.buildShareSummary())
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Discovery"))
                    },
                    modifier = Modifier.testTag("detail_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.cd_share_scan),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier.testTag("detail_pin_button")
                ) {
                    Icon(
                        imageVector = if (scan.pinned) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = stringResource(R.string.cd_pin_scan),
                        tint = if (scan.pinned) AmberGold else MaterialTheme.colorScheme.onSurface
                    )
                }
                if (scan.id.isNotBlank()) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("detail_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_scan),
                            tint = CoralRose
                        )
                    }
                }
            }
        }

        // Scrollable Knowledge Breakdown + Follow-up Thread
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .widthIn(max = 780.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Header Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (hasLocalImage) 210.dp else 120.dp)
                                .background(
                                    Brush.linearGradient(
                                        listOf(categoryContainerColor(scan.scanCategory), ObsidianElevated)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (hasLocalImage) {
                                AsyncImage(
                                    model = File(scan.localImagePath!!),
                                    contentDescription = scan.objectName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.4f to Color.Transparent,
                                                1.0f to ObsidianCard
                                            )
                                        )
                                )
                            } else {
                                Icon(
                                    imageVector = categoryIcon(scan.scanCategory),
                                    contentDescription = scan.objectName,
                                    tint = categoryColor(scan.scanCategory),
                                    modifier = Modifier.size(56.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CategoryBadge(category = scan.scanCategory, language = scanLang)
                                Surface(
                                    color = BioEmeraldContainer,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, BioEmerald.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = "${scan.confidence} match",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BioEmerald,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            Text(
                                text = scan.objectName,
                                style = MaterialTheme.typography.headlineLarge,
                                fontFamily = fontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = formatScanTimestamp(scan.createdAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Text(
                                text = scan.summary,
                                style = MaterialTheme.typography.bodyLarge,
                                fontFamily = fontFamily,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                            )
                        }
                    }
                }
            }

            // Voice TTS + Translate Action Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = onToggleSpeak,
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSpeakingThis) OpticalCyan else OpticalCyanContainer,
                        border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("tts_play_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isSpeakingThis) {
                                VoiceEqualizerBars(isActive = true, color = InkDark)
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = null,
                                    tint = InkDark,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (scanLang == AppLanguage.HINDI) "रोकें" else stringResource(R.string.action_stop_listening),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InkDark
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.cd_listen_tts),
                                    tint = OpticalCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (scanLang == AppLanguage.HINDI) "सुनें (ऑडियो)" else "Listen Aloud",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = OpticalCyan
                                )
                            }
                        }
                    }

                    val targetLang = if (scanLang == AppLanguage.ENGLISH) AppLanguage.HINDI else AppLanguage.ENGLISH
                    Surface(
                        onClick = { if (!isTranslating) onTranslate(targetLang) },
                        shape = RoundedCornerShape(16.dp),
                        color = ElectricIndigoContainer,
                        border = BorderStroke(1.dp, ElectricIndigo.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("translate_scan_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isTranslating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = ElectricIndigo
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = ElectricIndigo,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (targetLang == AppLanguage.HINDI) "हिंदी में समझें" else "Read in English",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricIndigo,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Science
            if (scan.scienceExplanation.isNotBlank()) {
                item {
                    KnowledgeTextCard(
                        icon = Icons.Rounded.Science,
                        title = if (scanLang == AppLanguage.HINDI) "विज्ञान (Science)" else "Science",
                        body = scan.scienceExplanation,
                        accent = OpticalCyan,
                        container = OpticalCyanContainer.copy(alpha = 0.45f),
                        language = scanLang
                    )
                }
            }

            // Technology
            if (scan.technologyDetails.isNotBlank()) {
                item {
                    KnowledgeTextCard(
                        icon = Icons.Rounded.Memory,
                        title = if (scanLang == AppLanguage.HINDI) "तकनीक और निर्माण" else "Technology & Engineering",
                        body = scan.technologyDetails,
                        accent = ElectricIndigo,
                        container = ElectricIndigoContainer.copy(alpha = 0.55f),
                        language = scanLang
                    )
                }
            }

            // History
            if (scan.historyOrigin.isNotBlank()) {
                item {
                    KnowledgeTextCard(
                        icon = Icons.Rounded.HistoryEdu,
                        title = if (scanLang == AppLanguage.HINDI) "इतिहास और उत्पत्ति" else "History & Origin",
                        body = scan.historyOrigin,
                        accent = AmberGold,
                        container = AmberGoldContainer.copy(alpha = 0.45f),
                        language = scanLang
                    )
                }
            }

            // Uses
            if (scan.usesList.isNotEmpty()) {
                item {
                    KnowledgeListCard(
                        icon = Icons.Rounded.Handyman,
                        title = if (scanLang == AppLanguage.HINDI) "मुख्य उपयोग (Uses)" else "Practical Uses",
                        items = scan.usesList,
                        accent = SkyPulse,
                        container = OpticalCyanContainer.copy(alpha = 0.3f),
                        language = scanLang
                    )
                }
            }

            // Advantages
            if (scan.advantagesList.isNotEmpty()) {
                item {
                    KnowledgeListCard(
                        icon = Icons.Rounded.CheckCircleOutline,
                        title = if (scanLang == AppLanguage.HINDI) "फायदे (Advantages)" else "Advantages",
                        items = scan.advantagesList,
                        accent = BioEmerald,
                        container = BioEmeraldContainer.copy(alpha = 0.45f),
                        language = scanLang
                    )
                }
            }

            // Disadvantages
            if (scan.disadvantagesList.isNotEmpty()) {
                item {
                    KnowledgeListCard(
                        icon = Icons.Rounded.RemoveCircleOutline,
                        title = if (scanLang == AppLanguage.HINDI) "कमियां / नुकसान (Disadvantages)" else "Disadvantages",
                        items = scan.disadvantagesList,
                        accent = CoralRose,
                        container = CoralRoseContainer.copy(alpha = 0.45f),
                        language = scanLang
                    )
                }
            }

            // Positive Effects
            if (scan.positiveEffects.isNotEmpty()) {
                item {
                    KnowledgeListCard(
                        icon = Icons.Rounded.ThumbUpOffAlt,
                        title = if (scanLang == AppLanguage.HINDI) "सकारात्मक प्रभाव" else "Positive Effects",
                        items = scan.positiveEffects,
                        accent = BioEmerald,
                        container = BioEmeraldContainer.copy(alpha = 0.32f),
                        language = scanLang
                    )
                }
            }

            // Negative Effects
            if (scan.negativeEffects.isNotEmpty()) {
                item {
                    KnowledgeListCard(
                        icon = Icons.Rounded.ThumbDownOffAlt,
                        title = if (scanLang == AppLanguage.HINDI) "नकारात्मक प्रभाव" else "Negative Effects",
                        items = scan.negativeEffects,
                        accent = CoralRose,
                        container = CoralRoseContainer.copy(alpha = 0.32f),
                        language = scanLang
                    )
                }
            }

            // Follow-Up AI Q&A Header & Suggestion Chips
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = OpticalCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (scanLang == AppLanguage.HINDI) "AI से और सवाल पूछें" else "Ask AI Follow-up Questions",
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = fontFamily,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(suggestedQuestions) { suggestion ->
                        Surface(
                            onClick = { onAskFollowUp(suggestion) },
                            shape = RoundedCornerShape(50),
                            color = ObsidianCard,
                            border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.35f)),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = fontFamily,
                                color = OpticalCyan,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Existing Q&A Messages
            items(messages, key = { it.id.ifEmpty { it.role + it.text.hashCode() } }) { msg ->
                ChatBubble(
                    isUser = msg.role == "user",
                    text = msg.text,
                    language = AppLanguage.fromCode(msg.language)
                )
            }

            // Live Streaming AI Reply
            if (isAskingFollowUp) {
                item {
                    ChatBubble(
                        isUser = false,
                        text = if (streamingAnswer.isNullOrBlank()) {
                            if (scanLang == AppLanguage.HINDI) "सोच रहा हूँ…" else "Thinking…"
                        } else {
                            streamingAnswer
                        },
                        language = scanLang,
                        isStreaming = streamingAnswer.isNullOrBlank()
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }

        // Anchored Follow-up Question Input Bar
        Surface(
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .widthIn(max = 780.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = questionInput,
                    onValueChange = { questionInput = it },
                    placeholder = {
                        Text(
                            text = if (scanLang == AppLanguage.HINDI) {
                                stringResource(R.string.follow_up_placeholder_hi)
                            } else {
                                stringResource(R.string.follow_up_placeholder)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianCard,
                        unfocusedContainerColor = ObsidianCard,
                        focusedBorderColor = OpticalCyan,
                        unfocusedBorderColor = ObsidianBorder,
                        cursorColor = OpticalCyan
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("follow_up_input")
                )

                Surface(
                    onClick = {
                        val trimmed = questionInput.trim()
                        if (trimmed.isNotEmpty() && !isAskingFollowUp) {
                            questionInput = ""
                            onAskFollowUp(trimmed)
                        }
                    },
                    shape = CircleShape,
                    color = if (questionInput.isNotBlank() && !isAskingFollowUp) OpticalCyan else ObsidianElevated,
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("follow_up_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isAskingFollowUp) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = OpticalCyan
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.cd_send_question),
                                tint = if (questionInput.isNotBlank()) InkDark else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KnowledgeTextCard(
    icon: ImageVector,
    title: String,
    body: String,
    accent: Color,
    container: Color,
    language: AppLanguage
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(container, ObsidianCard)))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = bodyFontForLanguage(language.code),
                    color = accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = bodyFontForLanguage(language.code),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
private fun KnowledgeListCard(
    icon: ImageVector,
    title: String,
    items: List<String>,
    accent: Color,
    container: Color,
    language: AppLanguage
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(container, ObsidianCard)))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = bodyFontForLanguage(language.code),
                    color = accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
            items.forEach { bullet ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 7.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = bullet,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = bodyFontForLanguage(language.code),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    isUser: Boolean,
    text: String,
    language: AppLanguage,
    isStreaming: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isUser) OpticalCyanContainer else ObsidianCard,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 18.dp
            ),
            border = BorderStroke(
                1.dp,
                if (isUser) OpticalCyan.copy(alpha = 0.5f) else ObsidianBorder
            ),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isStreaming) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = OpticalCyan
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = bodyFontForLanguage(language.code),
                    color = if (isUser) OpticalCyan else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
