package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [TrashEntryEntity::class, GrantedFolderEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SmartCleanerDatabase : RoomDatabase() {
    abstract fun smartCleanerDao(): SmartCleanerDao

    companion object {
        @Volatile
        private var INSTANCE: SmartCleanerDatabase? = null

        fun getInstance(context: Context): SmartCleanerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmartCleanerDatabase::class.java,
                    "smart_cleaner.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
