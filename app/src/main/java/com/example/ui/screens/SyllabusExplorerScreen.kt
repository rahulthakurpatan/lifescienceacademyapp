package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.ChapterStatusPill
import com.example.ui.components.OfflineReadyChip
import com.example.ui.components.ProLockPill
import com.example.ui.components.ScholarPaperCard
import com.example.ui.components.UnitCodeBadge
import com.example.ui.components.UnitThumbnail
import com.example.ui.components.unitShortDescription
import com.example.viewmodel.ChapterWithProgress
import com.example.viewmodel.UnitWithProgress

@Composable
fun SyllabusExplorerScreen(
    units: List<UnitWithProgress>,
    initialExpandedUnitId: Int?,
    onOpenChapter: (ChapterWithProgress) -> Unit,
    onToggleBookmark: (ChapterWithProgress) -> Unit,
    onOpenProPaywall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val expandedUnits = remember {
        mutableStateMapOf<Int, Boolean>().apply {
            this[initialExpandedUnitId ?: 1] = true
        }
    }

    LaunchedEffect(initialExpandedUnitId) {
        if (initialExpandedUnitId != null) {
            expandedUnits[initialExpandedUnitId] = true
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("syllabus_explorer_list"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "STRUCTURED CURRICULUM",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = "Units, Subunits & Nodes",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Explore the complete 14-unit curriculum. All chapters require an active verified subscription; try the free DNA Replication sample.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(units, key = { it.unit.unitId }) { unitWithProgress ->
            val isExpanded = expandedUnits[unitWithProgress.unit.unitId] == true
            UnitAccordionCard(
                unitWithProgress = unitWithProgress,
                isExpanded = isExpanded,
                onToggleExpand = {
                    expandedUnits[unitWithProgress.unit.unitId] = !isExpanded
                },
                onOpenChapter = { chapter ->
                    if (chapter.isLocked) onOpenProPaywall() else onOpenChapter(chapter)
                },
                onToggleBookmark = onToggleBookmark
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun UnitAccordionCard(
    unitWithProgress: UnitWithProgress,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenChapter: (ChapterWithProgress) -> Unit,
    onToggleBookmark: (ChapterWithProgress) -> Unit
) {
    val unit = unitWithProgress.unit
    ScholarPaperCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("syllabus_unit_${unit.unitId}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            UnitThumbnail(
                unitId = unit.unitId,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp).clickable(onClick = onToggleExpand)
            )
            // Unit Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UnitCodeBadge(code = unit.code, isFree = false)
                        ProLockPill(isFree = false, isLocked = unitWithProgress.isLocked)
                        Text(
                            text = unit.weightage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = unit.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = unitShortDescription(unit.unitId),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { unitWithProgress.completionFraction },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = "${unitWithProgress.masteredChapters}/${unitWithProgress.totalChapters}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse unit" else "Expand unit",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Expandable Subunits & Chapters Tree
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    unitWithProgress.subunits.forEachIndexed { subIndex, subunitGroup ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f))
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "SUBUNIT ${subunitGroup.subunit.code} · ${subunitGroup.subunit.title}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        subunitGroup.chapters.forEachIndexed { chIdx, chapterItem ->
                            ChapterNodeRow(
                                item = chapterItem,
                                onClick = { onOpenChapter(chapterItem) },
                                onToggleBookmark = { onToggleBookmark(chapterItem) }
                            )
                            if (chIdx < subunitGroup.chapters.lastIndex || subIndex < unitWithProgress.subunits.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterNodeRow(
    item: ChapterWithProgress,
    onClick: () -> Unit,
    onToggleBookmark: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
            .testTag("chapter_node_${item.chapter.chapterId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (item.isLocked) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Pro chapter",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = "${item.chapter.chapterId.replace('_', '.')} — ${item.chapter.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = if (item.chapter.assetPath.isBlank()) "Syllabus summary · ${item.chapter.summary}" else item.chapter.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChapterStatusPill(status = item.status)
                if (item.chapter.assetPath.isNotBlank()) OfflineReadyChip()
                Text(
                    text = "${item.chapter.estimatedMinutes} min",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        IconButton(
            onClick = onToggleBookmark,
            modifier = Modifier.testTag("bookmark_btn_${item.chapter.chapterId}")
        ) {
            Icon(
                imageVector = if (item.bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                contentDescription = if (item.bookmarked) "Remove bookmark" else "Bookmark chapter",
                tint = if (item.bookmarked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
