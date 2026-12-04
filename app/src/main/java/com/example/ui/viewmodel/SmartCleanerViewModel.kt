package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SmartCleanerDatabase
import com.example.data.local.TrashEntryEntity
import com.example.data.model.DayFileGroup
import com.example.data.model.FileCategory
import com.example.data.model.GrantedFolderUi
import com.example.data.model.RestoreResult
import com.example.data.model.ScannedFileItem
import com.example.data.model.SortOrder
import com.example.data.model.StorageOverview
import com.example.data.model.StorageScope
import com.example.data.preferences.CleanerPreferences
import com.example.data.repository.StorageRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CleanerTab {
    CLEANER,
    TRASH
}

sealed class ConfirmationRequest {
    data class MoveToTrash(
        val files: List<ScannedFileItem>,
        val totalBytes: Long
    ) : ConfirmationRequest()

    data class PermanentDelete(
        val items: List<TrashEntryEntity>,
        val totalBytes: Long
    ) : ConfirmationRequest()
}

data class RestorePermissionPrompt(
    val missingTreeUri: String,
    val missingFolderName: String,
    val pendingItems: List<TrashEntryEntity>
)

sealed class UiFeedbackEvent {
    data class MovedToTrash(val count: Int, val bytes: Long, val failedCount: Int) : UiFeedbackEvent()
    data class Restored(val count: Int, val failedCount: Int) : UiFeedbackEvent()
    data class PermanentlyDeleted(val count: Int, val bytes: Long, val failedCount: Int) : UiFeedbackEvent()
    data class FolderAdded(val folderName: String) : UiFeedbackEvent()
}

private data class WorkingState(
    val activeTab: CleanerTab = CleanerTab.CLEANER,
    val scannedFiles: List<ScannedFileItem> = emptyList(),
    val selectedCategory: FileCategory = FileCategory.ALL,
    val selectedStorageScope: StorageScope = StorageScope.ALL,
    val searchQuery: String = "",
    val expandedDays: Set<Long> = emptySet(),
    val selectedFileUris: Set<String> = emptySet(),
    val selectedTrashIds: Set<Long> = emptySet(),
    val isScanning: Boolean = false,
    val scanProgressCount: Int = 0,
    val scanCurrentFolder: String = "",
    val isProcessingOperation: Boolean = false,
    val pendingConfirmation: ConfirmationRequest? = null,
    val restorePermissionPrompt: RestorePermissionPrompt? = null,
    val showFolderManagerSheet: Boolean = false,
    val deviceStorageStats: Triple<Long, Long, Long> = Triple(0L, 0L, 0L),
    val hasAllFilesAccess: Boolean = false
)

data class SmartCleanerUiState(
    val activeTab: CleanerTab = CleanerTab.CLEANER,
    val storageOverview: StorageOverview = StorageOverview(),
    val grantedFolders: List<GrantedFolderUi> = emptyList(),
    val sortOrder: SortOrder = SortOrder.NEWEST_FIRST,
    val selectedCategory: FileCategory = FileCategory.ALL,
    val selectedStorageScope: StorageScope = StorageScope.ALL,
    val searchQuery: String = "",
    val dayGroups: List<DayFileGroup> = emptyList(),
    val expandedDays: Set<Long> = emptySet(),
    val selectedFileUris: Set<String> = emptySet(),
    val trashEntries: List<TrashEntryEntity> = emptyList(),
    val selectedTrashIds: Set<Long> = emptySet(),
    val isScanning: Boolean = false,
    val scanProgressCount: Int = 0,
    val scanCurrentFolder: String = "",
    val isProcessingOperation: Boolean = false,
    val pendingConfirmation: ConfirmationRequest? = null,
    val restorePermissionPrompt: RestorePermissionPrompt? = null,
    val showFolderManagerSheet: Boolean = false,
    val hasPickedFiles: Boolean = false,
    val hasAllFilesAccess: Boolean = false
)

class SmartCleanerViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = SmartCleanerDatabase.getInstance(application).smartCleanerDao()
    private val repository = StorageRepository(application, dao)
    private val preferences = CleanerPreferences(application)

    private val workingState = MutableStateFlow(WorkingState())
    private val _events = MutableSharedFlow<UiFeedbackEvent>()
    val events: SharedFlow<UiFeedbackEvent> = _events.asSharedFlow()

    private var scanJob: Job? = null

    val uiState: StateFlow<SmartCleanerUiState> = combine(
        workingState,
        repository.observeGrantedFolders(),
        repository.observeTrashEntries(),
        preferences.sortOrder
    ) { working, folders, trashList, sortOrder ->
        val now = System.currentTimeMillis()
        val query = working.searchQuery.trim().lowercase()

        val filteredFiles = working.scannedFiles.filter { item ->
            val scopeMatch = when (working.selectedStorageScope) {
                StorageScope.ALL -> true
                StorageScope.DOWNLOADS -> item.rootSection.equals("Download", ignoreCase = true) ||
                    item.relativeFolderPath.startsWith("Download", ignoreCase = true)
                StorageScope.MEDIA -> item.rootSection.equals("Pictures", ignoreCase = true) ||
                    item.rootSection.equals("DCIM", ignoreCase = true) ||
                    item.rootSection.equals("Movies", ignoreCase = true) ||
                    item.rootSection.equals("Music", ignoreCase = true) ||
                    item.category == FileCategory.IMAGES ||
                    item.category == FileCategory.VIDEOS
                StorageScope.DOCUMENTS -> item.rootSection.equals("Documents", ignoreCase = true) ||
                    item.category == FileCategory.DOCUMENTS
            }
            val categoryMatch = working.selectedCategory == FileCategory.ALL ||
                item.category == working.selectedCategory
            val queryMatch = query.isEmpty() ||
                item.name.lowercase().contains(query) ||
                item.relativeFolderPath.lowercase().contains(query)
            scopeMatch && categoryMatch && queryMatch
        }

        val sortedGroups = buildDayGroups(
            files = filteredFiles,
            sortOrder = sortOrder,
            selectedUris = working.selectedFileUris
        )

        val selectedFiles = working.scannedFiles.filter { it.uriString in working.selectedFileUris }
        val selectedBytes = selectedFiles.sumOf { it.sizeBytes }
        val expiredTrash = trashList.filter { now >= it.expiresAtMillis }

        val overview = StorageOverview(
            totalDeviceBytes = working.deviceStorageStats.first,
            usedDeviceBytes = working.deviceStorageStats.second,
            freeDeviceBytes = working.deviceStorageStats.third,
            scannedTotalBytes = working.scannedFiles.sumOf { it.sizeBytes },
            scannedFileCount = working.scannedFiles.size,
            selectedReclaimableBytes = selectedBytes,
            selectedFileCount = selectedFiles.size,
            trashBytes = trashList.sumOf { it.sizeBytes },
            trashCount = trashList.size,
            expiredTrashCount = expiredTrash.size,
            expiredTrashBytes = expiredTrash.sumOf { it.sizeBytes }
        )

        val validTrashIds = trashList.map { it.id }.toSet()

        SmartCleanerUiState(
            activeTab = working.activeTab,
            storageOverview = overview,
            grantedFolders = folders,
            sortOrder = sortOrder,
            selectedCategory = working.selectedCategory,
            selectedStorageScope = working.selectedStorageScope,
            searchQuery = working.searchQuery,
            dayGroups = sortedGroups,
            expandedDays = working.expandedDays,
            selectedFileUris = working.selectedFileUris,
            trashEntries = trashList,
            selectedTrashIds = working.selectedTrashIds.intersect(validTrashIds),
            isScanning = working.isScanning,
            scanProgressCount = working.scanProgressCount,
            scanCurrentFolder = working.scanCurrentFolder,
            isProcessingOperation = working.isProcessingOperation,
            pendingConfirmation = working.pendingConfirmation,
            restorePermissionPrompt = working.restorePermissionPrompt,
            showFolderManagerSheet = working.showFolderManagerSheet,
            hasPickedFiles = working.scannedFiles.any { it.treeUriString.isEmpty() },
            hasAllFilesAccess = working.hasAllFilesAccess
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SmartCleanerUiState()
    )

    init {
        refreshStorageStats()
        rescanFolders()
    }

    fun selectTab(tab: CleanerTab) {
        workingState.update { it.copy(activeTab = tab) }
        refreshStorageStats()
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            val stats = repository.getDeviceStorageStats()
            workingState.update { it.copy(deviceStorageStats = stats) }
        }
    }

    fun onFolderAuthorized(treeUri: Uri) {
        viewModelScope.launch {
            val folder = repository.addGrantedFolder(treeUri)
            _events.emit(UiFeedbackEvent.FolderAdded(folder.displayName))
            rescanFolders()
        }
    }

    fun removeFolder(treeUri: String) {
        viewModelScope.launch {
            repository.removeGrantedFolder(treeUri)
            workingState.update { state ->
                val remaining = state.scannedFiles.filterNot { it.treeUriString == treeUri }
                val remainingUris = remaining.map { it.uriString }.toSet()
                state.copy(
                    scannedFiles = remaining,
                    selectedFileUris = state.selectedFileUris.intersect(remainingUris)
                )
            }
            rescanFolders()
        }
    }

    fun onDocumentsPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val picked = repository.inspectPickedDocuments(uris)
            val stats = repository.getDeviceStorageStats()
            workingState.update { state ->
                val existingByUri = state.scannedFiles.associateBy { it.uriString }.toMutableMap()
                picked.forEach { existingByUri[it.uriString] = it }
                val merged = existingByUri.values.toList()
                val dayKeys = picked.map { it.dayEpochMillis }.toSet()
                state.copy(
                    scannedFiles = merged,
                    expandedDays = state.expandedDays + dayKeys,
                    deviceStorageStats = stats
                )
            }
        }
    }

    fun refreshAllFilesPermissionAndScan() {
        val current = repository.hasAllFilesAccess()
        val previous = workingState.value.hasAllFilesAccess
        if (current != previous) {
            workingState.update { it.copy(hasAllFilesAccess = current) }
            rescanFolders()
        }
    }

    fun selectStorageScope(scope: StorageScope) {
        workingState.update { it.copy(selectedStorageScope = scope) }
    }

    fun rescanFolders() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val stats = repository.getDeviceStorageStats()
            val allFilesAccess = repository.hasAllFilesAccess()
            workingState.update {
                it.copy(
                    isScanning = true,
                    scanProgressCount = 0,
                    scanCurrentFolder = "",
                    deviceStorageStats = stats,
                    hasAllFilesAccess = allFilesAccess
                )
            }
            val fullDeviceFiles = if (allFilesAccess) {
                repository.scanFullDeviceStorage { count, folder ->
                    workingState.update {
                        it.copy(scanProgressCount = count, scanCurrentFolder = folder)
                    }
                }
            } else {
                emptyList()
            }

            val safFolderFiles = repository.scanAllFolders { count, folder ->
                workingState.update {
                    it.copy(scanProgressCount = fullDeviceFiles.size + count, scanCurrentFolder = folder)
                }
            }
            val refreshedStats = repository.getDeviceStorageStats()

            workingState.update { state ->
                val pickedOnly = state.scannedFiles.filter { it.treeUriString.isEmpty() }
                val merged = (fullDeviceFiles + safFolderFiles + pickedOnly).distinctBy { it.uriString }
                val validUris = merged.map { it.uriString }.toSet()
                val dayKeys = merged.map { it.dayEpochMillis }.distinct().sortedDescending()
                val initialExpanded = if (state.expandedDays.isEmpty()) {
                    dayKeys.take(2).toSet()
                } else {
                    state.expandedDays.intersect(dayKeys.toSet()).ifEmpty { dayKeys.take(2).toSet() }
                }
                state.copy(
                    scannedFiles = merged,
                    selectedFileUris = state.selectedFileUris.intersect(validUris),
                    expandedDays = initialExpanded,
                    isScanning = false,
                    deviceStorageStats = refreshedStats,
                    hasAllFilesAccess = allFilesAccess
                )
            }
        }
    }

    fun toggleSortOrder() {
        viewModelScope.launch {
            val current = uiState.value.sortOrder
            val next = if (current == SortOrder.NEWEST_FIRST) {
                SortOrder.OLDEST_FIRST
            } else {
                SortOrder.NEWEST_FIRST
            }
            preferences.setSortOrder(next)
        }
    }

    fun selectCategory(category: FileCategory) {
        workingState.update { it.copy(selectedCategory = category) }
    }

    fun updateSearchQuery(query: String) {
        workingState.update { it.copy(searchQuery = query) }
    }

    fun toggleDayExpanded(dayEpochMillis: Long) {
        workingState.update { state ->
            val updated = if (dayEpochMillis in state.expandedDays) {
                state.expandedDays - dayEpochMillis
            } else {
                state.expandedDays + dayEpochMillis
            }
            state.copy(expandedDays = updated)
        }
    }

    fun toggleFileSelection(uriString: String) {
        workingState.update { state ->
            val updated = if (uriString in state.selectedFileUris) {
                state.selectedFileUris - uriString
            } else {
                state.selectedFileUris + uriString
            }
            state.copy(selectedFileUris = updated)
        }
    }

    fun toggleDaySelection(dayEpochMillis: Long) {
        val group = uiState.value.dayGroups.firstOrNull { it.dayEpochMillis == dayEpochMillis } ?: return
        val selectableUris = group.files.filter { it.canDelete }.map { it.uriString }.toSet()
        if (selectableUris.isEmpty()) return

        workingState.update { state ->
            val updated = if (group.allSelectableSelected) {
                state.selectedFileUris - selectableUris
            } else {
                state.selectedFileUris + selectableUris
            }
            state.copy(selectedFileUris = updated)
        }
    }

    fun clearFileSelection() {
        workingState.update { it.copy(selectedFileUris = emptySet()) }
    }

    fun requestMoveSelectedToTrash() {
        val selectedUris = workingState.value.selectedFileUris
        val files = workingState.value.scannedFiles.filter { it.uriString in selectedUris && it.canDelete }
        if (files.isEmpty()) return
        val totalBytes = files.sumOf { it.sizeBytes }
        workingState.update {
            it.copy(pendingConfirmation = ConfirmationRequest.MoveToTrash(files, totalBytes))
        }
    }

    fun requestPermanentDelete(items: List<TrashEntryEntity>) {
        if (items.isEmpty()) return
        val totalBytes = items.sumOf { it.sizeBytes }
        workingState.update {
            it.copy(pendingConfirmation = ConfirmationRequest.PermanentDelete(items, totalBytes))
        }
    }

    fun requestDeleteSelectedTrash() {
        val state = uiState.value
        val items = state.trashEntries.filter { it.id in state.selectedTrashIds }
        requestPermanentDelete(items)
    }

    fun requestDeleteExpiredTrash() {
        val now = System.currentTimeMillis()
        val expired = uiState.value.trashEntries.filter { now >= it.expiresAtMillis }
        requestPermanentDelete(expired)
    }

    fun requestEmptyAllTrash() {
        requestPermanentDelete(uiState.value.trashEntries)
    }

    fun dismissPendingConfirmation() {
        workingState.update { it.copy(pendingConfirmation = null) }
    }

    fun confirmPendingAction() {
        val request = workingState.value.pendingConfirmation ?: return
        workingState.update { it.copy(pendingConfirmation = null, isProcessingOperation = true) }

        viewModelScope.launch {
            when (request) {
                is ConfirmationRequest.MoveToTrash -> {
                    val result = repository.moveFilesToTrash(request.files)
                    val failedSet = result.failedNames.toSet()
                    val movedUris = request.files
                        .filterNot { it.name in failedSet }
                        .map { it.uriString }
                        .toSet()

                    val stats = repository.getDeviceStorageStats()
                    workingState.update { state ->
                        state.copy(
                            scannedFiles = state.scannedFiles.filterNot { it.uriString in movedUris },
                            selectedFileUris = state.selectedFileUris - movedUris,
                            isProcessingOperation = false,
                            deviceStorageStats = stats
                        )
                    }
                    _events.emit(
                        UiFeedbackEvent.MovedToTrash(
                            count = result.succeededCount,
                            bytes = result.totalBytesProcessed,
                            failedCount = result.failedNames.size
                        )
                    )
                }

                is ConfirmationRequest.PermanentDelete -> {
                    val result = repository.permanentlyDeleteTrashItems(request.items)
                    val deletedIds = request.items.map { it.id }.toSet()
                    val stats = repository.getDeviceStorageStats()
                    workingState.update { state ->
                        state.copy(
                            selectedTrashIds = state.selectedTrashIds - deletedIds,
                            isProcessingOperation = false,
                            deviceStorageStats = stats
                        )
                    }
                    _events.emit(
                        UiFeedbackEvent.PermanentlyDeleted(
                            count = result.succeededCount,
                            bytes = result.totalBytesProcessed,
                            failedCount = result.failedNames.size
                        )
                    )
                }
            }
        }
    }

    fun toggleTrashSelection(id: Long) {
        workingState.update { state ->
            val updated = if (id in state.selectedTrashIds) {
                state.selectedTrashIds - id
            } else {
                state.selectedTrashIds + id
            }
            state.copy(selectedTrashIds = updated)
        }
    }

    fun toggleSelectAllTrash() {
        val allIds = uiState.value.trashEntries.map { it.id }.toSet()
        if (allIds.isEmpty()) return
        workingState.update { state ->
            val updated = if (state.selectedTrashIds.size == allIds.size) emptySet() else allIds
            state.copy(selectedTrashIds = updated)
        }
    }

    fun restoreSelectedTrash() {
        val state = uiState.value
        val items = state.trashEntries.filter { it.id in state.selectedTrashIds }
        restoreTrashItems(items)
    }

    fun restoreTrashItems(items: List<TrashEntryEntity>) {
        if (items.isEmpty()) return
        workingState.update { it.copy(isProcessingOperation = true) }

        viewModelScope.launch {
            when (val result = repository.restoreTrashItems(items)) {
                is RestoreResult.Success -> {
                    val stats = repository.getDeviceStorageStats()
                    workingState.update { state ->
                        state.copy(
                            selectedTrashIds = emptySet(),
                            isProcessingOperation = false,
                            deviceStorageStats = stats
                        )
                    }
                    _events.emit(
                        UiFeedbackEvent.Restored(
                            count = result.restoredCount,
                            failedCount = result.failedNames.size
                        )
                    )
                    if (result.restoredCount > 0) {
                        rescanFolders()
                    }
                }

                is RestoreResult.PermissionRequired -> {
                    workingState.update { state ->
                        state.copy(
                            isProcessingOperation = false,
                            restorePermissionPrompt = RestorePermissionPrompt(
                                missingTreeUri = result.missingTreeUri,
                                missingFolderName = result.missingFolderName,
                                pendingItems = result.pendingItems
                            )
                        )
                    }
                    if (result.alreadyRestoredCount > 0) {
                        _events.emit(
                            UiFeedbackEvent.Restored(
                                count = result.alreadyRestoredCount,
                                failedCount = 0
                            )
                        )
                    }
                }
            }
        }
    }

    fun onRestoreFolderRegranted(targetTreeUri: Uri) {
        val prompt = workingState.value.restorePermissionPrompt ?: return
        workingState.update {
            it.copy(restorePermissionPrompt = null, isProcessingOperation = true)
        }
        viewModelScope.launch {
            val result = repository.restoreItemsToTargetTree(prompt.pendingItems, targetTreeUri)
            val stats = repository.getDeviceStorageStats()
            workingState.update { state ->
                state.copy(
                    selectedTrashIds = emptySet(),
                    isProcessingOperation = false,
                    deviceStorageStats = stats
                )
            }
            _events.emit(
                UiFeedbackEvent.Restored(
                    count = result.restoredCount,
                    failedCount = result.failedNames.size
                )
            )
            rescanFolders()
        }
    }

    fun dismissRestorePermissionPrompt() {
        workingState.update { it.copy(restorePermissionPrompt = null) }
    }

    fun openFolderManager() {
        workingState.update { it.copy(showFolderManagerSheet = true) }
    }

    fun closeFolderManager() {
        workingState.update { it.copy(showFolderManagerSheet = false) }
    }

    private fun buildDayGroups(
        files: List<ScannedFileItem>,
        sortOrder: SortOrder,
        selectedUris: Set<String>
    ): List<DayFileGroup> {
        if (files.isEmpty()) return emptyList()

        val grouped = files.groupBy { it.dayEpochMillis }
        val sortedDays = when (sortOrder) {
            SortOrder.NEWEST_FIRST -> grouped.keys.sortedDescending()
            SortOrder.OLDEST_FIRST -> grouped.keys.sorted()
        }

        return sortedDays.map { day ->
            val rawList = grouped[day].orEmpty()
            val sortedFiles = when (sortOrder) {
                SortOrder.NEWEST_FIRST -> rawList.sortedByDescending { it.lastModifiedMillis }
                SortOrder.OLDEST_FIRST -> rawList.sortedBy { it.lastModifiedMillis }
            }
            val selectable = sortedFiles.filter { it.canDelete }
            val selectedInDay = selectable.filter { it.uriString in selectedUris }
            DayFileGroup(
                dayEpochMillis = day,
                files = sortedFiles,
                totalBytes = sortedFiles.sumOf { it.sizeBytes },
                selectableCount = selectable.size,
                selectedCount = selectedInDay.size,
                selectedBytes = selectedInDay.sumOf { it.sizeBytes },
                allSelectableSelected = selectable.isNotEmpty() && selectedInDay.size == selectable.size
            )
        }
    }
}
