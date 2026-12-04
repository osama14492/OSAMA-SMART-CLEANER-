package com.example.data.model

import com.example.data.local.TrashEntryEntity

enum class SortOrder {
    NEWEST_FIRST,
    OLDEST_FIRST
}

enum class StorageScope {
    ALL,
    DOWNLOADS,
    MEDIA,
    DOCUMENTS
}

enum class FileCategory {
    ALL,
    IMAGES,
    VIDEOS,
    AUDIO,
    DOCUMENTS,
    ARCHIVES_APK,
    OTHER;

    companion object {
        fun fromMimeAndName(mimeType: String, fileName: String): FileCategory {
            val lowerMime = mimeType.lowercase()
            val lowerName = fileName.lowercase()
            return when {
                lowerMime.startsWith("image/") ||
                    lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                    lowerName.endsWith(".png") || lowerName.endsWith(".webp") ||
                    lowerName.endsWith(".gif") || lowerName.endsWith(".heic") -> IMAGES

                lowerMime.startsWith("video/") ||
                    lowerName.endsWith(".mp4") || lowerName.endsWith(".mkv") ||
                    lowerName.endsWith(".mov") || lowerName.endsWith(".avi") ||
                    lowerName.endsWith(".webm") -> VIDEOS

                lowerMime.startsWith("audio/") ||
                    lowerName.endsWith(".mp3") || lowerName.endsWith(".wav") ||
                    lowerName.endsWith(".m4a") || lowerName.endsWith(".ogg") ||
                    lowerName.endsWith(".aac") || lowerName.endsWith(".opus") -> AUDIO

                lowerMime == "application/vnd.android.package-archive" ||
                    lowerMime == "application/zip" ||
                    lowerMime.contains("compressed") ||
                    lowerMime.contains("archive") ||
                    lowerName.endsWith(".apk") || lowerName.endsWith(".zip") ||
                    lowerName.endsWith(".rar") || lowerName.endsWith(".7z") -> ARCHIVES_APK

                lowerMime.startsWith("text/") ||
                    lowerMime == "application/pdf" ||
                    lowerMime.contains("document") ||
                    lowerMime.contains("spreadsheet") ||
                    lowerMime.contains("presentation") ||
                    lowerName.endsWith(".pdf") || lowerName.endsWith(".doc") ||
                    lowerName.endsWith(".docx") || lowerName.endsWith(".xls") ||
                    lowerName.endsWith(".xlsx") || lowerName.endsWith(".txt") -> DOCUMENTS

                else -> OTHER
            }
        }
    }
}

data class ScannedFileItem(
    val uriString: String,
    val parentUriString: String,
    val parentDocId: String,
    val treeUriString: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val dayEpochMillis: Long,
    val relativeFolderPath: String,
    val canDelete: Boolean,
    val category: FileCategory,
    val rootSection: String = ""
)

data class DayFileGroup(
    val dayEpochMillis: Long,
    val files: List<ScannedFileItem>,
    val totalBytes: Long,
    val selectableCount: Int,
    val selectedCount: Int,
    val selectedBytes: Long,
    val allSelectableSelected: Boolean
)

data class GrantedFolderUi(
    val treeUri: String,
    val displayName: String,
    val hasWritePermission: Boolean,
    val lastScannedAtMillis: Long?,
    val lastFileCount: Int,
    val lastTotalBytes: Long
)

data class StorageOverview(
    val totalDeviceBytes: Long = 0L,
    val usedDeviceBytes: Long = 0L,
    val freeDeviceBytes: Long = 0L,
    val scannedTotalBytes: Long = 0L,
    val scannedFileCount: Int = 0,
    val selectedReclaimableBytes: Long = 0L,
    val selectedFileCount: Int = 0,
    val trashBytes: Long = 0L,
    val trashCount: Int = 0,
    val expiredTrashCount: Int = 0,
    val expiredTrashBytes: Long = 0L
)

data class TrashOperationResult(
    val succeededCount: Int,
    val totalBytesProcessed: Long,
    val failedNames: List<String> = emptyList()
)

sealed class RestoreResult {
    data class Success(
        val restoredCount: Int,
        val restoredBytes: Long,
        val failedNames: List<String> = emptyList()
    ) : RestoreResult()

    data class PermissionRequired(
        val missingTreeUri: String,
        val missingFolderName: String,
        val pendingItems: List<TrashEntryEntity>,
        val alreadyRestoredCount: Int = 0
    ) : RestoreResult()
}
