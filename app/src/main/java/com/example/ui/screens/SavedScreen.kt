package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.ScanRecord
import com.example.model.UiState
import com.example.ui.components.CategoryBadge
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ScanThumbnail
import com.example.ui.components.formatScanTimestamp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldContainer
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.bodyFontForLanguage

@Composable
fun SavedScreen(
    scansState: UiState<List<ScanRecord>>,
    language: AppLanguage,
    isSpeaking: Boolean,
    activeSpeechId: String?,
    onOpenScan: (ScanRecord) -> Unit,
    onTogglePin: (ScanRecord) -> Unit,
    onToggleSpeak: (ScanRecord) -> Unit,
    onGoToScanner: () -> Unit,
    onOpenSettings: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    val pinnedList = ((scansState as? UiState.Success)?.data ?: emptyList()).filter { it.pinned }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .statusBarsPadding()
            .widthIn(max = 760.dp)
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = if (language == AppLanguage.HINDI) "पिन किए गए स्कैन" else "Saved & Pinned",
                    style = MaterialTheme.typography.headlineLarge,
                    fontFamily = bodyFontForLanguage(language.code),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (language == AppLanguage.HINDI) {
                        "महत्वपूर्ण ज्ञान का आपका संग्रह"
                    } else {
                        "Your curated vault of important discoveries"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                color = ObsidianCard,
                shape = CircleShape,
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Gold Summary Banner
        if (pinnedList.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.4f)),
                color = ObsidianCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(AmberGoldContainer.copy(alpha = 0.7f), ObsidianCard)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bookmark,
                            contentDescription = null,
                            tint = AmberGold,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "${pinnedList.size} ${if (pinnedList.size == 1) "Pinned Discovery" else "Pinned Discoveries"}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (language == AppLanguage.HINDI) {
                                    "त्वरित सुनने या सवाल पूछने के लिए टैप करें"
                                } else {
                                    "Tap any card to read, listen, or ask AI follow-ups"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        when (scansState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = OpticalCyan)
                }
            }

            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        icon = Icons.Rounded.Bookmark,
                        title = "Couldn't load saved scans",
                        subtitle = scansState.message
                    )
                }
            }

            is UiState.Success -> {
                if (pinnedList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateView(
                            icon = Icons.Rounded.Bookmark,
                            title = stringResource(R.string.empty_saved_title),
                            subtitle = stringResource(R.string.empty_saved_desc),
                            actionLabel = if (language == AppLanguage.HINDI) "नया स्कैन करें" else "Scan Something",
                            onAction = onGoToScanner
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(
                            top = 2.dp,
                            bottom = bottomContentPadding.calculateBottomPadding() + 20.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(pinnedList, key = { it.id }) { scan ->
                            val speakingThis = isSpeaking && activeSpeechId == scan.id
                            Surface(
                                color = ObsidianCard,
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenScan(scan) }
                                    .testTag("saved_item_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ScanThumbnail(
                                            localImagePath = scan.localImagePath,
                                            category = scan.scanCategory,
                                            contentDescription = scan.objectName,
                                            modifier = Modifier.size(64.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            CategoryBadge(category = scan.scanCategory, language = language)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = scan.objectName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontFamily = bodyFontForLanguage(scan.language),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { onToggleSpeak(scan) }) {
                                            Icon(
                                                imageVector = if (speakingThis) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                                contentDescription = stringResource(R.string.cd_listen_tts),
                                                tint = if (speakingThis) OpticalCyan else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        IconButton(onClick = { onTogglePin(scan) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Bookmark,
                                                contentDescription = stringResource(R.string.cd_pin_scan),
                                                tint = AmberGold,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = scan.summary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontFamily = bodyFontForLanguage(scan.language),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = formatScanTimestamp(scan.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
