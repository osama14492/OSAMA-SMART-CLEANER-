package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "granted_folders")
data class GrantedFolderEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val addedAtMillis: Long,
    val lastScannedAtMillis: Long? = null,
    val lastFileCount: Int = 0,
    val lastTotalBytes: Long = 0L
)
