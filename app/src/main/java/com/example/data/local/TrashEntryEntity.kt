package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trash_entries")
data class TrashEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val originalName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val originalParentUri: String,
    val originalParentDocId: String,
    val originalTreeUri: String,
    val folderPathDisplay: String,
    val originalLastModified: Long,
    val trashedAtMillis: Long,
    val expiresAtMillis: Long,
    val localTrashPath: String
)
