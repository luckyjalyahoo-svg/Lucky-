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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.ScanCategory
import com.example.model.ScanRecord
import com.example.model.UiState
import com.example.ui.components.CategoryBadge
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ScanThumbnail
import com.example.ui.components.formatScanTimestamp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralRose
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanContainer
import com.example.ui.theme.bodyFontForLanguage

@Composable
fun HistoryScreen(
    scansState: UiState<List<ScanRecord>>,
    language: AppLanguage,
    onOpenScan: (ScanRecord) -> Unit,
    onTogglePin: (ScanRecord) -> Unit,
    onDeleteScan: (ScanRecord) -> Unit,
    onGoToScanner: () -> Unit,
    onOpenSettings: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("ALL") }

    val filteredScans by remember(scansState, searchQuery, selectedFilter) {
        derivedStateOf {
            val all = (scansState as? UiState.Success)?.data ?: emptyList()
            all.filter { item ->
                val matchesFilter = when (selectedFilter) {
                    "ALL" -> true
                    "PINNED" -> item.pinned
                    else -> item.category.equals(selectedFilter, ignoreCase = true)
                }
                val q = searchQuery.trim()
                val matchesQuery = q.isEmpty() ||
                    item.objectName.contains(q, ignoreCase = true) ||
                    item.summary.contains(q, ignoreCase = true) ||
                    item.category.contains(q, ignoreCase = true)
                matchesFilter && matchesQuery
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .statusBarsPadding()
            .widthIn(max = 760.dp)
            .padding(horizontal = 16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = if (language == AppLanguage.HINDI) "स्कैन इतिहास" else "Scan History",
                    style = MaterialTheme.typography.headlineLarge,
                    fontFamily = bodyFontForLanguage(language.code),
                    color = MaterialTheme.colorScheme.onBackground
                )
                val count = (scansState as? UiState.Success)?.data?.size ?: 0
                Text(
                    text = if (language == AppLanguage.HINDI) {
                        "$count खोजे गए आइटम"
                    } else {
                        "$count discoveries saved with date & time"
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

        // Search input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            placeholder = {
                Text(
                    text = if (language == AppLanguage.HINDI) "वस्तु, पौधा या तकनीक खोजें…" else "Search scans…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = OpticalCyan,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_clear_search),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = ObsidianCard,
                unfocusedContainerColor = ObsidianSurface,
                focusedBorderColor = OpticalCyan,
                unfocusedBorderColor = ObsidianBorder,
                cursorColor = OpticalCyan
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("history_search_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Filter Chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                HistoryFilterChip(
                    label = if (language == AppLanguage.HINDI) "सभी" else "All",
                    selected = selectedFilter == "ALL",
                    onClick = { selectedFilter = "ALL" }
                )
            }
            item {
                HistoryFilterChip(
                    label = if (language == AppLanguage.HINDI) "पिन किए गए" else "Pinned",
                    selected = selectedFilter == "PINNED",
                    onClick = { selectedFilter = "PINNED" }
                )
            }
            items(ScanCategory.entries) { cat ->
                HistoryFilterChip(
                    label = cat.displayName(language),
                    selected = selectedFilter == cat.key,
                    onClick = { selectedFilter = cat.key }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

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
                        icon = Icons.Rounded.History,
                        title = "Couldn't load history",
                        subtitle = scansState.message
                    )
                }
            }

            is UiState.Success -> {
                if (filteredScans.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateView(
                            icon = Icons.Rounded.History,
                            title = if (searchQuery.isNotBlank() || selectedFilter != "ALL") {
                                if (language == AppLanguage.HINDI) "कोई परिणाम नहीं मिला" else "No Matching Scans"
                            } else {
                                stringResource(R.string.empty_history_title)
                            },
                            subtitle = if (searchQuery.isNotBlank() || selectedFilter != "ALL") {
                                "Try clearing your search or choosing another category filter."
                            } else {
                                stringResource(R.string.empty_history_desc)
                            },
                            actionLabel = if (searchQuery.isBlank() && selectedFilter == "ALL") "Start Scanning" else null,
                            onAction = onGoToScanner
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(
                            top = 4.dp,
                            bottom = bottomContentPadding.calculateBottomPadding() + 20.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredScans, key = { it.id.ifEmpty { it.objectName + it.hashCode() } }) { scan ->
                            ScanHistoryCard(
                                scan = scan,
                                language = language,
                                onClick = { onOpenScan(scan) },
                                onTogglePin = { onTogglePin(scan) },
                                onDelete = { onDeleteScan(scan) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = OpticalCyanContainer,
            selectedLabelColor = OpticalCyan,
            containerColor = ObsidianCard,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = ObsidianBorder,
            selectedBorderColor = OpticalCyan
        )
    )
}

@Composable
fun ScanHistoryCard(
    scan: ScanRecord,
    language: AppLanguage,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            1.dp,
            if (scan.pinned) AmberGold.copy(alpha = 0.45f) else ObsidianBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("scan_item_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ScanThumbnail(
                localImagePath = scan.localImagePath,
                category = scan.scanCategory,
                contentDescription = scan.objectName,
                modifier = Modifier.size(72.dp)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CategoryBadge(category = scan.scanCategory, language = language)
                    Text(
                        text = if (scan.language == "hi") "हिंदी" else "EN",
                        style = MaterialTheme.typography.labelSmall,
                        color = OpticalCyan
                    )
                }
                Text(
                    text = scan.objectName,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = bodyFontForLanguage(scan.language),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = scan.summary,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = bodyFontForLanguage(scan.language),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = formatScanTimestamp(scan.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                IconButton(onClick = onTogglePin) {
                    Icon(
                        imageVector = if (scan.pinned) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = stringResource(R.string.cd_pin_scan),
                        tint = if (scan.pinned) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_scan),
                        tint = CoralRose.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
