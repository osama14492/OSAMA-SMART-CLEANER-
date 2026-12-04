package com.example.data.repository

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.GrantedFolderEntity
import com.example.data.local.SmartCleanerDao
import com.example.data.local.TrashEntryEntity
import com.example.data.model.FileCategory
import com.example.data.model.GrantedFolderUi
import com.example.data.model.RestoreResult
import com.example.data.model.ScannedFileItem
import com.example.data.model.TrashOperationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.UUID

class StorageRepository(
    private val context: Context,
    private val dao: SmartCleanerDao
) {
    companion object {
        const val SEVEN_DAYS_MILLIS: Long = 7L * 24L * 60L * 60L * 1000L
        const val LOCAL_FS_TREE: String = "local_fs"
        private const val BUFFER_SIZE = 32 * 1024
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            false
        }
    }

    private val trashDir: File
        get() = File(context.filesDir, "smart_trash").apply {
            if (!exists()) mkdirs()
        }

    fun observeTrashEntries(): Flow<List<TrashEntryEntity>> = dao.observeTrashEntries()

    fun observeGrantedFolders(): Flow<List<GrantedFolderUi>> {
        return dao.observeGrantedFolders().combine(observeTrashEntries()) { folders, _ ->
            mapFoldersWithPermissions(folders)
        }
    }

    fun getCurrentGrantedFoldersSnapshot(folders: List<GrantedFolderEntity>): List<GrantedFolderUi> =
        mapFoldersWithPermissions(folders)

    private fun mapFoldersWithPermissions(folders: List<GrantedFolderEntity>): List<GrantedFolderUi> {
        val persisted = context.contentResolver.persistedUriPermissions
        val writableUris = persisted
            .filter { it.isReadPermission && it.isWritePermission }
            .map { it.uri.toString() }
            .toSet()

        return folders.map { entity ->
            GrantedFolderUi(
                treeUri = entity.treeUri,
                displayName = entity.displayName,
                hasWritePermission = entity.treeUri in writableUris,
                lastScannedAtMillis = entity.lastScannedAtMillis,
                lastFileCount = entity.lastFileCount,
                lastTotalBytes = entity.lastTotalBytes
            )
        }
    }

    suspend fun getDeviceStorageStats(): Triple<Long, Long, Long> = withContext(Dispatchers.IO) {
        runCatching {
            val path = Environment.getDataDirectory().path
            val stat = StatFs(path)
            val total = stat.totalBytes
            val free = stat.availableBytes
            val used = (total - free).coerceAtLeast(0L)
            Triple(total, used, free)
        }.getOrElse {
            runCatching {
                val stat = StatFs(context.filesDir.absolutePath)
                val total = stat.totalBytes
                val free = stat.availableBytes
                val used = (total - free).coerceAtLeast(0L)
                Triple(total, used, free)
            }.getOrElse { Triple(0L, 0L, 0L) }
        }
    }

    suspend fun addGrantedFolder(treeUri: Uri): GrantedFolderEntity = withContext(Dispatchers.IO) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }.onFailure {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }

        val docTree = DocumentFile.fromTreeUri(context, treeUri)
        val displayName = docTree?.name?.takeIf { it.isNotBlank() }
            ?: treeUri.lastPathSegment?.substringAfterLast(':')?.ifBlank { null }
            ?: treeUri.toString()

        val entity = GrantedFolderEntity(
            treeUri = treeUri.toString(),
            displayName = displayName,
            addedAtMillis = System.currentTimeMillis()
        )
        dao.upsertGrantedFolder(entity)
        entity
    }

    suspend fun removeGrantedFolder(treeUriString: String) = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(treeUriString)
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        }
        dao.deleteGrantedFolder(treeUriString)
    }

    suspend fun scanAllFolders(
        onProgress: (scannedCount: Int, currentFolder: String) -> Unit
    ): List<ScannedFileItem> = withContext(Dispatchers.IO) {
        val folders = dao.getGrantedFolders()
        val persistedUris = context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .associateBy { it.uri.toString() }

        val allFiles = mutableListOf<ScannedFileItem>()

        for (folder in folders) {
            val perm = persistedUris[folder.treeUri] ?: continue
            val hasWritePerm = perm.isWritePermission
            val treeUri = Uri.parse(folder.treeUri)
            val folderFiles = scanSingleTree(
                treeUri = treeUri,
                rootName = folder.displayName,
                hasWritePerm = hasWritePerm,
                onProgress = { count ->
                    onProgress(allFiles.size + count, folder.displayName)
                }
            )
            allFiles.addAll(folderFiles)
            val totalBytes = folderFiles.sumOf { it.sizeBytes }
            dao.updateFolderScanStats(
                treeUri = folder.treeUri,
                scannedAt = System.currentTimeMillis(),
                fileCount = folderFiles.size,
                totalBytes = totalBytes
            )
        }

        allFiles
    }

    private fun scanSingleTree(
        treeUri: Uri,
        rootName: String,
        hasWritePerm: Boolean,
        onProgress: (Int) -> Unit
    ): List<ScannedFileItem> {
        val resolver = context.contentResolver
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return emptyList()

        val results = mutableListOf<ScannedFileItem>()
        val queue = ArrayDeque<Pair<String, String>>()
        val visitedDirs = HashSet<String>()

        queue.add(rootDocId to rootName)
        visitedDirs.add(rootDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS
        )

        while (queue.isNotEmpty()) {
            val (parentDocId, currentPath) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

            runCatching {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    val flagsIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)

                    while (cursor.moveToNext()) {
                        val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "file" else "file"
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "application/octet-stream" else "application/octet-stream"

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (!name.startsWith(".") && visitedDirs.add(docId)) {
                                queue.add(docId to "$currentPath/$name")
                            }
                        } else {
                            val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L
                            val rawModified = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                            val lastModified = if (rawModified > 0L) rawModified else System.currentTimeMillis()
                            val flags = if (flagsIdx >= 0 && !cursor.isNull(flagsIdx)) cursor.getInt(flagsIdx) else 0
                            val canDelete = hasWritePerm && (
                                flags == 0 || (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0
                            )
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)

                            results.add(
                                ScannedFileItem(
                                    uriString = docUri.toString(),
                                    parentUriString = parentUri.toString(),
                                    parentDocId = parentDocId,
                                    treeUriString = treeUri.toString(),
                                    name = name,
                                    mimeType = mime,
                                    sizeBytes = size,
                                    lastModifiedMillis = lastModified,
                                    dayEpochMillis = startOfDayMillis(lastModified),
                                    relativeFolderPath = currentPath,
                                    canDelete = canDelete,
                                    category = FileCategory.fromMimeAndName(mime, name)
                                )
                            )
                            if (results.size % 25 == 0) {
                                onProgress(results.size)
                            }
                        }
                    }
                }
            }
        }
        onProgress(results.size)
        return results
    }

    suspend fun inspectPickedDocuments(uris: List<Uri>): List<ScannedFileItem> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val results = mutableListOf<ScannedFileItem>()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS
        )

        for (uri in uris) {
            runCatching {
                resolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }

            var name: String? = null
            var mime = "application/octet-stream"
            var size = 0L
            var lastModified = System.currentTimeMillis()
            var flags = 0

            runCatching {
                resolver.query(uri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                        val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                        val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                        val flagsIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)

                        if (nameIdx >= 0) name = cursor.getString(nameIdx)
                        if (mimeIdx >= 0) mime = cursor.getString(mimeIdx) ?: mime
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                            val raw = cursor.getLong(modIdx)
                            if (raw > 0L) lastModified = raw
                        }
                        if (flagsIdx >= 0 && !cursor.isNull(flagsIdx)) flags = cursor.getInt(flagsIdx)
                    }
                }
            }

            val singleDoc = DocumentFile.fromSingleUri(context, uri)
            val resolvedName = name?.takeIf { it.isNotBlank() } ?: singleDoc?.name ?: "file"
            if (size == 0L) {
                size = singleDoc?.length()?.coerceAtLeast(0L) ?: 0L
            }
            val canDelete = (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0 ||
                (flags == 0 && singleDoc?.canWrite() == true)

            results.add(
                ScannedFileItem(
                    uriString = uri.toString(),
                    parentUriString = "",
                    parentDocId = "",
                    treeUriString = "",
                    name = resolvedName,
                    mimeType = mime,
                    sizeBytes = size,
                    lastModifiedMillis = lastModified,
                    dayEpochMillis = startOfDayMillis(lastModified),
                    relativeFolderPath = "Download / Files",
                    canDelete = canDelete,
                    category = FileCategory.fromMimeAndName(mime, resolvedName)
                )
            )
        }
        results
    }

    suspend fun scanFullDeviceStorage(
        onProgress: (scannedCount: Int, currentFolder: String) -> Unit
    ): List<ScannedFileItem> = withContext(Dispatchers.IO) {
        if (!hasAllFilesAccess()) return@withContext emptyList()
        val rootDir = Environment.getExternalStorageDirectory() ?: return@withContext emptyList()
        if (!rootDir.exists() || !rootDir.canRead()) return@withContext emptyList()

        val rootPath = rootDir.absolutePath.trimEnd('/')
        val results = mutableListOf<ScannedFileItem>()
        val queue = ArrayDeque<File>()
        val visitedCanonical = HashSet<String>()
        val mimeMap = MimeTypeMap.getSingleton()

        queue.add(rootDir)
        runCatching { visitedCanonical.add(rootDir.canonicalPath) }

        while (queue.isNotEmpty()) {
            val dir = queue.removeFirst()
            val dirRel = dir.absolutePath.removePrefix(rootPath).trimStart('/')
            val children = dir.listFiles() ?: continue

            for (child in children) {
                val childName = child.name
                if (childName.startsWith(".")) continue
                val childRel = if (dirRel.isEmpty()) childName else "$dirRel/$childName"

                if (child.isDirectory) {
                    // Skip Android/data and Android/obb protected app directories
                    if (childRel.equals("Android/data", ignoreCase = true) ||
                        childRel.equals("Android/obb", ignoreCase = true)
                    ) {
                        continue
                    }
                    val canonical = runCatching { child.canonicalPath }.getOrNull() ?: continue
                    if (visitedCanonical.add(canonical)) {
                        queue.add(child)
                    }
                } else if (child.isFile) {
                    val ext = child.extension.lowercase()
                    val mime = mimeMap.getMimeTypeFromExtension(ext) ?: "application/octet-stream"
                    val lastMod = child.lastModified().let { if (it > 0L) it else System.currentTimeMillis() }
                    val size = child.length().coerceAtLeast(0L)
                    val topSection = childRel.substringBefore('/', "")
                    val displayFolder = dirRel.ifBlank { "/" }

                    results.add(
                        ScannedFileItem(
                            uriString = Uri.fromFile(child).toString(),
                            parentUriString = child.parentFile?.absolutePath ?: rootPath,
                            parentDocId = "",
                            treeUriString = LOCAL_FS_TREE,
                            name = childName,
                            mimeType = mime,
                            sizeBytes = size,
                            lastModifiedMillis = lastMod,
                            dayEpochMillis = startOfDayMillis(lastMod),
                            relativeFolderPath = displayFolder,
                            canDelete = child.canWrite() || hasAllFilesAccess(),
                            category = FileCategory.fromMimeAndName(mime, childName),
                            rootSection = topSection
                        )
                    )

                    if (results.size % 50 == 0) {
                        onProgress(results.size, displayFolder)
                    }
                }
            }
        }
        onProgress(results.size, rootDir.name)
        results
    }

    suspend fun moveFilesToTrash(files: List<ScannedFileItem>): TrashOperationResult =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            var succeeded = 0
            var totalBytes = 0L
            val failed = mutableListOf<String>()

            for (item in files) {
                val destFile = File(trashDir, "${UUID.randomUUID()}_${sanitizeFileName(item.name)}")
                val isLocalFs = item.treeUriString == LOCAL_FS_TREE
                var copiedOk = false

                if (isLocalFs) {
                    val sourcePath = Uri.parse(item.uriString).path
                    val sourceFile = sourcePath?.let { File(it) }
                    if (sourceFile == null || !sourceFile.exists()) {
                        failed.add(item.name)
                        continue
                    }
                    try {
                        sourceFile.inputStream().use { input ->
                            FileOutputStream(destFile).use { output ->
                                val buffer = ByteArray(BUFFER_SIZE)
                                var total = 0L
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    total += read
                                }
                                output.flush()
                                copiedOk = destFile.exists() && (item.sizeBytes <= 0L || total == item.sizeBytes)
                            }
                        }
                    } catch (_: Exception) {
                        copiedOk = false
                    }

                    if (!copiedOk) {
                        destFile.delete()
                        failed.add(item.name)
                        continue
                    }

                    if (!sourceFile.delete()) {
                        destFile.delete()
                        failed.add(item.name)
                        continue
                    }
                } else {
                    val sourceUri = Uri.parse(item.uriString)
                    try {
                        val bytesCopied = copyUriToFile(resolver, sourceUri, destFile)
                        copiedOk = bytesCopied >= 0 && destFile.exists() &&
                            (item.sizeBytes <= 0L || bytesCopied == item.sizeBytes)
                    } catch (_: Exception) {
                        copiedOk = false
                    }

                    if (!copiedOk) {
                        destFile.delete()
                        failed.add(item.name)
                        continue
                    }

                    val deletedOriginal = deleteDocumentSafely(resolver, sourceUri)
                    if (!deletedOriginal) {
                        destFile.delete()
                        failed.add(item.name)
                        continue
                    }
                }

                val now = System.currentTimeMillis()
                val actualSize = if (item.sizeBytes > 0L) item.sizeBytes else destFile.length()
                val entity = TrashEntryEntity(
                    originalName = item.name,
                    mimeType = item.mimeType,
                    sizeBytes = actualSize,
                    originalParentUri = item.parentUriString,
                    originalParentDocId = item.parentDocId,
                    originalTreeUri = item.treeUriString,
                    folderPathDisplay = item.relativeFolderPath,
                    originalLastModified = item.lastModifiedMillis,
                    trashedAtMillis = now,
                    expiresAtMillis = now + SEVEN_DAYS_MILLIS,
                    localTrashPath = destFile.absolutePath
                )
                dao.insertTrashEntry(entity)
                succeeded++
                totalBytes += actualSize
            }

            TrashOperationResult(
                succeededCount = succeeded,
                totalBytesProcessed = totalBytes,
                failedNames = failed
            )
        }

    suspend fun restoreTrashItems(items: List<TrashEntryEntity>): RestoreResult =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val persistedWriteTrees = resolver.persistedUriPermissions
                .filter { it.isReadPermission && it.isWritePermission }
                .map { it.uri.toString() }
                .toSet()

            var restoredCount = 0
            var restoredBytes = 0L
            val restoredIds = mutableListOf<Long>()
            val failedNames = mutableListOf<String>()

            for (index in items.indices) {
                val item = items[index]
                val localFile = File(item.localTrashPath)
                if (!localFile.exists()) {
                    failedNames.add(item.originalName)
                    continue
                }

                if (item.originalTreeUri == LOCAL_FS_TREE) {
                    if (!hasAllFilesAccess()) {
                        if (restoredIds.isNotEmpty()) {
                            dao.deleteTrashEntriesByIds(restoredIds)
                        }
                        val folderLabel = item.folderPathDisplay.ifBlank { item.originalParentUri }
                        return@withContext RestoreResult.PermissionRequired(
                            missingTreeUri = "",
                            missingFolderName = folderLabel,
                            pendingItems = items.subList(index, items.size),
                            alreadyRestoredCount = restoredCount
                        )
                    }

                    val restoredLocalOk = restoreToLocalFileSystem(localFile, item)
                    if (restoredLocalOk) {
                        localFile.delete()
                        restoredIds.add(item.id)
                        restoredCount++
                        restoredBytes += item.sizeBytes
                    } else {
                        failedNames.add(item.originalName)
                    }
                    continue
                }

                if (item.originalTreeUri !in persistedWriteTrees ||
                    !isParentDirectoryWritable(item.originalTreeUri, item.originalParentUri)
                ) {
                    if (restoredIds.isNotEmpty()) {
                        dao.deleteTrashEntriesByIds(restoredIds)
                    }
                    val folderLabel = item.folderPathDisplay.ifBlank { item.originalTreeUri }
                    return@withContext RestoreResult.PermissionRequired(
                        missingTreeUri = item.originalTreeUri,
                        missingFolderName = folderLabel,
                        pendingItems = items.subList(index, items.size),
                        alreadyRestoredCount = restoredCount
                    )
                }

                val restoredOk = writeTrashFileToParent(
                    resolver = resolver,
                    localFile = localFile,
                    treeUri = Uri.parse(item.originalTreeUri),
                    parentUri = Uri.parse(item.originalParentUri),
                    parentDocId = item.originalParentDocId,
                    desiredName = item.originalName,
                    mimeType = item.mimeType
                )

                if (restoredOk) {
                    localFile.delete()
                    restoredIds.add(item.id)
                    restoredCount++
                    restoredBytes += item.sizeBytes
                } else {
                    if (restoredIds.isNotEmpty()) {
                        dao.deleteTrashEntriesByIds(restoredIds)
                    }
                    val folderLabel = item.folderPathDisplay.ifBlank { item.originalTreeUri }
                    return@withContext RestoreResult.PermissionRequired(
                        missingTreeUri = item.originalTreeUri,
                        missingFolderName = folderLabel,
                        pendingItems = items.subList(index, items.size),
                        alreadyRestoredCount = restoredCount
                    )
                }
            }

            if (restoredIds.isNotEmpty()) {
                dao.deleteTrashEntriesByIds(restoredIds)
            }

            RestoreResult.Success(
                restoredCount = restoredCount,
                restoredBytes = restoredBytes,
                failedNames = failedNames
            )
        }

    private fun restoreToLocalFileSystem(localFile: File, item: TrashEntryEntity): Boolean {
        return runCatching {
            val parentDir = File(item.originalParentUri)
            if (!parentDir.exists()) {
                parentDir.mkdirs()
            }
            val existingNames = parentDir.list()?.toSet().orEmpty()
            val targetName = resolveUniqueName(item.originalName, existingNames)
            val targetFile = File(parentDir, targetName)
            localFile.inputStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            targetFile.exists()
        }.getOrDefault(false)
    }

    suspend fun restoreItemsToTargetTree(
        items: List<TrashEntryEntity>,
        targetTreeUri: Uri
    ): RestoreResult.Success = withContext(Dispatchers.IO) {
        addGrantedFolder(targetTreeUri)
        val resolver = context.contentResolver
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(targetTreeUri) }.getOrNull()
        val rootDocUri = rootDocId?.let {
            DocumentsContract.buildDocumentUriUsingTree(targetTreeUri, it)
        }

        var restoredCount = 0
        var restoredBytes = 0L
        val restoredIds = mutableListOf<Long>()
        val failedNames = mutableListOf<String>()

        for (item in items) {
            val localFile = File(item.localTrashPath)
            if (!localFile.exists() || rootDocId == null || rootDocUri == null) {
                failedNames.add(item.originalName)
                continue
            }

            // Try original parent first if this tree matches originalTreeUri and parent exists
            val useOriginalParent = item.originalTreeUri == targetTreeUri.toString() &&
                isParentDirectoryWritable(item.originalTreeUri, item.originalParentUri)

            val destParentUri = if (useOriginalParent) Uri.parse(item.originalParentUri) else rootDocUri
            val destParentDocId = if (useOriginalParent) item.originalParentDocId else rootDocId

            val ok = writeTrashFileToParent(
                resolver = resolver,
                localFile = localFile,
                treeUri = targetTreeUri,
                parentUri = destParentUri,
                parentDocId = destParentDocId,
                desiredName = item.originalName,
                mimeType = item.mimeType
            )
            if (ok) {
                localFile.delete()
                restoredIds.add(item.id)
                restoredCount++
                restoredBytes += item.sizeBytes
            } else {
                failedNames.add(item.originalName)
            }
        }

        if (restoredIds.isNotEmpty()) {
            dao.deleteTrashEntriesByIds(restoredIds)
        }

        RestoreResult.Success(
            restoredCount = restoredCount,
            restoredBytes = restoredBytes,
            failedNames = failedNames
        )
    }

    suspend fun permanentlyDeleteTrashItems(items: List<TrashEntryEntity>): TrashOperationResult =
        withContext(Dispatchers.IO) {
            var deletedCount = 0
            var freedBytes = 0L
            val deletedIds = mutableListOf<Long>()
            val failed = mutableListOf<String>()

            for (item in items) {
                val file = File(item.localTrashPath)
                val removed = if (file.exists()) file.delete() else true
                if (removed) {
                    deletedIds.add(item.id)
                    deletedCount++
                    freedBytes += item.sizeBytes
                } else {
                    failed.add(item.originalName)
                }
            }

            if (deletedIds.isNotEmpty()) {
                dao.deleteTrashEntriesByIds(deletedIds)
            }

            TrashOperationResult(
                succeededCount = deletedCount,
                totalBytesProcessed = freedBytes,
                failedNames = failed
            )
        }

    private fun isParentDirectoryWritable(treeUriString: String, parentUriString: String): Boolean {
        return runCatching {
            val treeUri = Uri.parse(treeUriString)
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return false
            if (!rootDoc.exists() || !rootDoc.canWrite()) return false
            val parentUri = Uri.parse(parentUriString)
            context.contentResolver.query(
                parentUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        }.getOrDefault(false)
    }

    private fun writeTrashFileToParent(
        resolver: ContentResolver,
        localFile: File,
        treeUri: Uri,
        parentUri: Uri,
        parentDocId: String,
        desiredName: String,
        mimeType: String
    ): Boolean {
        return runCatching {
            val existingNames = queryChildNames(resolver, treeUri, parentDocId)
            val targetName = resolveUniqueName(desiredName, existingNames)
            val safeMime = mimeType.ifBlank { "application/octet-stream" }

            val createdUri = DocumentsContract.createDocument(
                resolver,
                parentUri,
                safeMime,
                targetName
            ) ?: return false

            try {
                resolver.openOutputStream(createdUri, "w")?.use { outStream ->
                    localFile.inputStream().use { inStream ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            val read = inStream.read(buffer)
                            if (read == -1) break
                            outStream.write(buffer, 0, read)
                        }
                        outStream.flush()
                    }
                } ?: run {
                    deleteDocumentSafely(resolver, createdUri)
                    return false
                }
                true
            } catch (e: Exception) {
                deleteDocumentSafely(resolver, createdUri)
                throw e
            }
        }.getOrDefault(false)
    }

    private fun queryChildNames(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String
    ): Set<String> {
        val names = HashSet<String>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        runCatching {
            resolver.query(
                childrenUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    if (idx >= 0) {
                        cursor.getString(idx)?.let { names.add(it) }
                    }
                }
            }
        }
        return names
    }

    private fun resolveUniqueName(desiredName: String, existingNames: Set<String>): String {
        if (desiredName !in existingNames) return desiredName
        val dotIdx = desiredName.lastIndexOf('.')
        val base = if (dotIdx > 0) desiredName.substring(0, dotIdx) else desiredName
        val ext = if (dotIdx > 0) desiredName.substring(dotIdx) else ""
        var counter = 1
        while (true) {
            val candidate = if (counter == 1) "$base (restored)$ext" else "$base (restored $counter)$ext"
            if (candidate !in existingNames) return candidate
            counter++
        }
    }

    private fun copyUriToFile(resolver: ContentResolver, sourceUri: Uri, destFile: File): Long {
        var total = 0L
        resolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    total += read
                }
                output.flush()
            }
        } ?: return -1L
        return total
    }

    private fun deleteDocumentSafely(resolver: ContentResolver, uri: Uri): Boolean {
        val deletedViaContract = runCatching {
            DocumentsContract.deleteDocument(resolver, uri)
        }.getOrDefault(false)
        if (deletedViaContract) return true
        return runCatching {
            DocumentFile.fromSingleUri(context, uri)?.delete() == true
        }.getOrDefault(false)
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
    }

    fun startOfDayMillis(timestampMillis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timestampMillis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
