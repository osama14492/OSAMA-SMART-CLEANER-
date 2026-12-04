package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.TrashEntryEntity
import com.example.data.model.FileCategory
import com.example.ui.components.FileThumbnailBadge
import com.example.ui.util.FormatUtils
import com.example.ui.viewmodel.SmartCleanerUiState

@Composable
fun TrashScreen(
    uiState: SmartCleanerUiState,
    onToggleSelectTrash: (Long) -> Unit,
    onToggleSelectAllTrash: () -> Unit,
    onRestoreItem: (TrashEntryEntity) -> Unit,
    onRestoreSelected: () -> Unit,
    onRequestDeleteItem: (TrashEntryEntity) -> Unit,
    onRequestDeleteSelected: () -> Unit,
    onRequestDeleteExpired: () -> Unit,
    onRequestEmptyTrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val now = System.currentTimeMillis()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "trash_header") {
                TrashSafetyHeaderCard(
                    totalCount = uiState.storageOverview.trashCount,
                    totalBytes = uiState.storageOverview.trashBytes,
                    onEmptyTrash = onRequestEmptyTrash
                )
            }

            if (uiState.storageOverview.expiredTrashCount > 0) {
                item(key = "expired_banner") {
                    ExpiredItemsBanner(
                        expiredCount = uiState.storageOverview.expiredTrashCount,
                        expiredBytes = uiState.storageOverview.expiredTrashBytes,
                        onDeleteExpired = onRequestDeleteExpired
                    )
                }
            }

            if (uiState.trashEntries.isEmpty()) {
                item(key = "trash_empty") {
                    TrashEmptyStateCard()
                }
            } else {
                item(key = "trash_toolbar") {
                    TrashSelectionToolbar(
                        selectedCount = uiState.selectedTrashIds.size,
                        allSelected = uiState.selectedTrashIds.size == uiState.trashEntries.size,
                        isProcessing = uiState.isProcessingOperation,
                        onToggleSelectAll = onToggleSelectAllTrash,
                        onRestoreSelected = onRestoreSelected,
                        onDeleteSelected = onRequestDeleteSelected
                    )
                }

                items(
                    items = uiState.trashEntries,
                    key = { "trash_${it.id}" }
                ) { entry ->
                    TrashItemCard(
                        entry = entry,
                        nowMillis = now,
                        isSelected = entry.id in uiState.selectedTrashIds,
                        isProcessing = uiState.isProcessingOperation,
                        onToggleSelect = { onToggleSelectTrash(entry.id) },
                        onRestore = { onRestoreItem(entry) },
                        onDeleteForever = { onRequestDeleteItem(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TrashSafetyHeaderCard(
    totalCount: Int,
    totalBytes: Long,
    onEmptyTrash: () -> Unit
) {
    val context = LocalContext.current
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.trash_header_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (totalCount > 0) {
                            Text(
                                text = stringResource(
                                    R.string.day_files_count,
                                    totalCount,
                                    FormatUtils.formatSize(context, totalBytes)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (totalCount > 0) {
                    OutlinedButton(
                        onClick = onEmptyTrash,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.testTag("empty_trash_button")
                    ) {
                        Text(text = stringResource(R.string.empty_trash_btn))
                    }
                }
            }

            Text(
                text = stringResource(R.string.trash_header_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExpiredItemsBanner(
    expiredCount: Int,
    expiredBytes: Long,
    onDeleteExpired: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expired_trash_banner"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.trash_expired_banner_title, expiredCount),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = stringResource(
                        R.string.trash_expired_banner_body,
                        FormatUtils.formatSize(context, expiredBytes)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Button(
                onClick = onDeleteExpired,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("delete_expired_trash_button")
            ) {
                Text(text = stringResource(R.string.trash_delete_expired_btn))
            }
        }
    }
}

@Composable
private fun TrashEmptyStateCard() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trash_empty_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = stringResource(R.string.trash_empty_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.trash_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TrashSelectionToolbar(
    selectedCount: Int,
    allSelected: Boolean,
    isProcessing: Boolean,
    onToggleSelectAll: () -> Unit,
    onRestoreSelected: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            onClick = onToggleSelectAll,
            modifier = Modifier.testTag("trash_select_all_button")
        ) {
            Text(
                text = if (allSelected) {
                    stringResource(R.string.clear_selection)
                } else {
                    stringResource(R.string.select_all)
                }
            )
        }

        if (selectedCount > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onRestoreSelected,
                    enabled = !isProcessing,
                    modifier = Modifier.testTag("restore_selected_trash_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestoreFromTrash,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = stringResource(R.string.restore_selected, selectedCount))
                }
                Button(
                    onClick = onDeleteSelected,
                    enabled = !isProcessing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("delete_selected_trash_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = stringResource(R.string.delete_selected, selectedCount))
                }
            }
        }
    }
}

@Composable
private fun TrashItemCard(
    entry: TrashEntryEntity,
    nowMillis: Long,
    isSelected: Boolean,
    isProcessing: Boolean,
    onToggleSelect: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    val context = LocalContext.current
    val remainingDays = FormatUtils.remainingDaysCount(entry.expiresAtMillis, nowMillis)
    val category = FileCategory.fromMimeAndName(entry.mimeType, entry.originalName)

    val (badgeText, badgeContainer, badgeContent) = when {
        remainingDays < 0 -> Triple(
            stringResource(R.string.trash_expired_badge),
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        remainingDays == 0 -> Triple(
            stringResource(R.string.trash_last_day),
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        else -> Triple(
            stringResource(R.string.trash_days_remaining, remainingDays),
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleSelect)
            .testTag("trash_item_${entry.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FileThumbnailBadge(
                    category = category,
                    localFilePath = entry.localTrashPath
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.originalName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.trash_original_folder, entry.folderPathDisplay),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${FormatUtils.formatSize(context, entry.sizeBytes)} • ${
                            FormatUtils.formatShortDateTime(entry.trashedAtMillis)
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = badgeContainer,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = badgeContent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeContent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onDeleteForever,
                        enabled = !isProcessing,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.testTag("delete_trash_item_${entry.id}")
                    ) {
                        Text(text = stringResource(R.string.delete_permanently))
                    }
                    FilledTonalButton(
                        onClick = onRestore,
                        enabled = !isProcessing,
                        modifier = Modifier.testTag("restore_trash_item_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestoreFromTrash,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = stringResource(R.string.restore_item))
                    }
                }
            }
        }
    }
}
