package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SmartCleanerDao {
    @Query("SELECT * FROM trash_entries ORDER BY trashedAtMillis DESC")
    fun observeTrashEntries(): Flow<List<TrashEntryEntity>>

    @Query("SELECT * FROM trash_entries ORDER BY trashedAtMillis DESC")
    suspend fun getAllTrashEntries(): List<TrashEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrashEntry(entry: TrashEntryEntity): Long

    @Query("DELETE FROM trash_entries WHERE id IN (:ids)")
    suspend fun deleteTrashEntriesByIds(ids: List<Long>)

    @Query("SELECT * FROM granted_folders ORDER BY addedAtMillis ASC")
    fun observeGrantedFolders(): Flow<List<GrantedFolderEntity>>

    @Query("SELECT * FROM granted_folders ORDER BY addedAtMillis ASC")
    suspend fun getGrantedFolders(): List<GrantedFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGrantedFolder(folder: GrantedFolderEntity)

    @Query("UPDATE granted_folders SET lastScannedAtMillis = :scannedAt, lastFileCount = :fileCount, lastTotalBytes = :totalBytes WHERE treeUri = :treeUri")
    suspend fun updateFolderScanStats(treeUri: String, scannedAt: Long, fileCount: Int, totalBytes: Long)

    @Query("DELETE FROM granted_folders WHERE treeUri = :treeUri")
    suspend fun deleteGrantedFolder(treeUri: String)
}
