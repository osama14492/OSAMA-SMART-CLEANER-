package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DayFileGroup
import com.example.data.model.FileCategory
import com.example.data.model.GrantedFolderUi
import com.example.data.model.ScannedFileItem
import com.example.data.model.SortOrder
import com.example.data.model.StorageScope
import com.example.ui.components.FileThumbnailBadge
import com.example.ui.components.StorageDashboardCard
import com.example.ui.util.FormatUtils
import com.example.ui.viewmodel.SmartCleanerUiState

@Composable
fun CleanerScreen(
    uiState: SmartCleanerUiState,
    onRequestAllFilesAccess: () -> Unit,
    onSelectStorageScope: (StorageScope) -> Unit,
    onAddFolder: () -> Unit,
    onPickFiles: () -> Unit,
    onManageFolders: () -> Unit,
    onToggleSortOrder: () -> Unit,
    onSelectCategory: (FileCategory) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleDayExpanded: (Long) -> Unit,
    onToggleDaySelection: (Long) -> Unit,
    onToggleFileSelection: (String) -> Unit,
    onClearSelection: () -> Unit,
    onRequestMoveToTrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = if (uiState.storageOverview.selectedFileCount > 0) 108.dp else 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "storage_dashboard") {
                StorageDashboardCard(overview = uiState.storageOverview)
            }

            item(key = "folders_strip") {
                AuthorizedFoldersStrip(
                    hasAllFilesAccess = uiState.hasAllFilesAccess,
                    folders = uiState.grantedFolders,
                    onRequestAllFilesAccess = onRequestAllFilesAccess,
                    onAddFolder = onAddFolder,
                    onPickFiles = onPickFiles,
                    onManageFolders = onManageFolders
                )
            }

            if (uiState.isScanning) {
                item(key = "scanning_banner") {
                    ScanningProgressCard(
                        scannedCount = uiState.scanProgressCount,
                        currentFolder = uiState.scanCurrentFolder
                    )
                }
            }

            val showOnboarding = !uiState.hasAllFilesAccess &&
                uiState.grantedFolders.isEmpty() &&
                !uiState.hasPickedFiles &&
                !uiState.isScanning

            if (showOnboarding) {
                item(key = "onboarding_hero") {
                    OnboardingEmptyCard(
                        onRequestAllFilesAccess = onRequestAllFilesAccess,
                        onAddFolder = onAddFolder,
                        onPickFiles = onPickFiles
                    )
                }
            } else {
                if (uiState.hasAllFilesAccess) {
                    item(key = "scope_chips") {
                        StorageScopeRow(
                            selectedScope = uiState.selectedStorageScope,
                            onSelectScope = onSelectStorageScope
                        )
                    }
                }

                item(key = "search_and_sort") {
                    SearchAndSortSection(
                        searchQuery = uiState.searchQuery,
                        sortOrder = uiState.sortOrder,
                        selectedCategory = uiState.selectedCategory,
                        onSearchQueryChange = onSearchQueryChange,
                        onToggleSortOrder = onToggleSortOrder,
                        onSelectCategory = onSelectCategory
                    )
                }

                if (uiState.dayGroups.isEmpty() && !uiState.isScanning) {
                    item(key = "empty_scan_results") {
                        NoMatchingFilesCard()
                    }
                } else {
                    items(
                        items = uiState.dayGroups,
                        key = { "day_${it.dayEpochMillis}" }
                    ) { group ->
                        val isExpanded = group.dayEpochMillis in uiState.expandedDays
                        DayGroupCard(
                            group = group,
                            isExpanded = isExpanded,
                            selectedUris = uiState.selectedFileUris,
                            onToggleExpanded = { onToggleDayExpanded(group.dayEpochMillis) },
                            onToggleDaySelection = { onToggleDaySelection(group.dayEpochMillis) },
                            onToggleFileSelection = onToggleFileSelection
                        )
                    }
                }
            }
        }

        // Floating/Docked bottom selection bar when files are selected
        AnimatedVisibility(
            visible = uiState.storageOverview.selectedFileCount > 0,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 760.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            SelectionActionBar(
                selectedCount = uiState.storageOverview.selectedFileCount,
                reclaimableSizeText = FormatUtils.formatSize(
                    context,
                    uiState.storageOverview.selectedReclaimableBytes
                ),
                isProcessing = uiState.isProcessingOperation,
                onClear = onClearSelection,
                onMoveToTrash = onRequestMoveToTrash
            )
        }
    }
}

@Composable
private fun AuthorizedFoldersStrip(
    hasAllFilesAccess: Boolean,
    folders: List<GrantedFolderUi>,
    onRequestAllFilesAccess: () -> Unit,
    onAddFolder: () -> Unit,
    onPickFiles: () -> Unit,
    onManageFolders: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.folders_section_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onPickFiles,
                    modifier = Modifier.testTag("pick_files_button")
                ) {
                    Text(text = stringResource(R.string.pick_files))
                }
                TextButton(
                    onClick = onAddFolder,
                    modifier = Modifier.testTag("add_folder_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = stringResource(R.string.add_folder))
                }
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "all_files_status_chip") {
                if (hasAllFilesAccess) {
                    AssistChip(
                        onClick = onManageFolders,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(text = stringResource(R.string.all_files_access_granted)) },
                        modifier = Modifier.testTag("all_files_granted_chip")
                    )
                } else {
                    FilterChip(
                        selected = false,
                        onClick = onRequestAllFilesAccess,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(text = stringResource(R.string.scan_all_files_cta)) },
                        modifier = Modifier.testTag("scan_all_files_chip")
                    )
                }
            }

            items(folders, key = { it.treeUri }) { folder ->
                AssistChip(
                    onClick = onManageFolders,
                    leadingIcon = {
                        Icon(
                            imageVector = if (folder.hasWritePermission) {
                                Icons.Rounded.Folder
                            } else {
                                Icons.Rounded.FolderOff
                            },
                            contentDescription = null,
                            tint = if (folder.hasWritePermission) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = {
                        Text(
                            text = folder.displayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("folder_chip_${folder.displayName}")
                )
            }
        }
    }
}

@Composable
private fun StorageScopeRow(
    selectedScope: StorageScope,
    onSelectScope: (StorageScope) -> Unit
) {
    val scopes = listOf(
        StorageScope.ALL to R.string.scope_all_storage,
        StorageScope.DOWNLOADS to R.string.scope_downloads,
        StorageScope.MEDIA to R.string.scope_media,
        StorageScope.DOCUMENTS to R.string.scope_documents
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(scopes, key = { it.first.name }) { (scope, labelRes) ->
            FilterChip(
                selected = selectedScope == scope,
                onClick = { onSelectScope(scope) },
                label = { Text(text = stringResource(labelRes)) },
                modifier = Modifier.testTag("scope_chip_${scope.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun ScanningProgressCard(
    scannedCount: Int,
    currentFolder: String
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.scanning_progress_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            if (currentFolder.isNotBlank()) {
                Text(
                    text = stringResource(R.string.scanning_progress_detail, scannedCount, currentFolder),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun OnboardingEmptyCard(
    onRequestAllFilesAccess: () -> Unit,
    onAddFolder: () -> Unit,
    onPickFiles: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(20.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CreateNewFolder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .padding(16.dp)
                        .size(36.dp)
                )
            }

            Text(
                text = stringResource(R.string.onboarding_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = stringResource(R.string.onboarding_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.all_files_access_needed_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            Button(
                onClick = onRequestAllFilesAccess,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("onboarding_grant_all_files_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.onboarding_cta))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onAddFolder,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("onboarding_select_folder_button")
                ) {
                    Text(
                        text = stringResource(R.string.add_folder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = onPickFiles,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("onboarding_pick_files_button")
                ) {
                    Text(
                        text = stringResource(R.string.pick_files),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchAndSortSection(
    searchQuery: String,
    sortOrder: SortOrder,
    selectedCategory: FileCategory,
    onSearchQueryChange: (String) -> Unit,
    onToggleSortOrder: () -> Unit,
    onSelectCategory: (FileCategory) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_files_hint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = stringResource(R.string.clear_search)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .weight(1f)
                    .testTag("search_files_input")
            )

            FilledTonalButton(
                onClick = onToggleSortOrder,
                modifier = Modifier
                    .height(54.dp)
                    .testTag("sort_order_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (sortOrder == SortOrder.NEWEST_FIRST) {
                        stringResource(R.string.sort_newest_first)
                    } else {
                        stringResource(R.string.sort_oldest_first)
                    },
                    maxLines = 1
                )
            }
        }

        val categories = listOf(
            FileCategory.ALL to R.string.filter_all,
            FileCategory.IMAGES to R.string.filter_images,
            FileCategory.VIDEOS to R.string.filter_videos,
            FileCategory.AUDIO to R.string.filter_audio,
            FileCategory.DOCUMENTS to R.string.filter_documents,
            FileCategory.ARCHIVES_APK to R.string.filter_archives,
            FileCategory.OTHER to R.string.filter_other
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories, key = { it.first.name }) { (category, labelRes) ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { onSelectCategory(category) },
                    label = { Text(text = stringResource(labelRes)) },
                    modifier = Modifier.testTag("category_chip_${category.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun NoMatchingFilesCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CleaningServices,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = stringResource(R.string.no_files_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.no_files_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DayGroupCard(
    group: DayFileGroup,
    isExpanded: Boolean,
    selectedUris: Set<String>,
    onToggleExpanded: () -> Unit,
    onToggleDaySelection: () -> Unit,
    onToggleFileSelection: (String) -> Unit
) {
    val context = LocalContext.current

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("day_group_${group.dayEpochMillis}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Day Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) {
                            stringResource(R.string.collapse_day)
                        } else {
                            stringResource(R.string.expand_day)
                        }
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = FormatUtils.formatDayTitle(context, group.dayEpochMillis),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            R.string.day_files_count,
                            group.files.size,
                            FormatUtils.formatSize(context, group.totalBytes)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (group.selectableCount > 0) {
                    FilterChip(
                        selected = group.allSelectableSelected,
                        onClick = onToggleDaySelection,
                        leadingIcon = {
                            Icon(
                                imageVector = if (group.allSelectableSelected) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Rounded.RadioButtonUnchecked
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (group.allSelectableSelected) {
                                    stringResource(R.string.deselect_day)
                                } else {
                                    stringResource(R.string.select_day)
                                },
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("select_day_button_${group.dayEpochMillis}")
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    group.files.forEachIndexed { index, file ->
                        ScannedFileRow(
                            item = file,
                            isSelected = file.uriString in selectedUris,
                            onToggleSelection = { onToggleFileSelection(file.uriString) }
                        )
                        if (index < group.files.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannedFileRow(
    item: ScannedFileItem,
    isSelected: Boolean,
    onToggleSelection: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = item.canDelete, onClick = onToggleSelection)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("file_row_${item.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FileThumbnailBadge(
            category = item.category,
            uriString = item.uriString
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${item.relativeFolderPath} • ${FormatUtils.formatSize(context, item.sizeBytes)} • ${
                    FormatUtils.formatTimeOnly(item.lastModifiedMillis)
                }",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.canDelete) {
                Text(
                    text = stringResource(R.string.read_only_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        Checkbox(
            checked = isSelected,
            onCheckedChange = if (item.canDelete) {
                { onToggleSelection() }
            } else {
                null
            },
            enabled = item.canDelete,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("file_checkbox_${item.name}")
        )
    }
}

@Composable
private fun SelectionActionBar(
    selectedCount: Int,
    reclaimableSizeText: String,
    isProcessing: Boolean,
    onClear: () -> Unit,
    onMoveToTrash: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("selection_action_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.selected_summary_count, selectedCount),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.selected_summary_size, reclaimableSizeText),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onClear,
                    enabled = !isProcessing,
                    modifier = Modifier.testTag("clear_selection_button")
                ) {
                    Text(text = stringResource(R.string.clear_selection))
                }
                Button(
                    onClick = onMoveToTrash,
                    enabled = !isProcessing,
                    modifier = Modifier.testTag("move_to_trash_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.move_to_trash))
                }
            }
        }
    }
}
