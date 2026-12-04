package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.SortOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cleanerDataStore: DataStore<Preferences> by preferencesDataStore(name = "smart_cleaner_prefs")

class CleanerPreferences(private val context: Context) {

    private object Keys {
        val SORT_ORDER = stringPreferencesKey("sort_order")
    }

    val sortOrder: Flow<SortOrder> = context.cleanerDataStore.data.map { prefs ->
        when (prefs[Keys.SORT_ORDER]) {
            SortOrder.OLDEST_FIRST.name -> SortOrder.OLDEST_FIRST
            else -> SortOrder.NEWEST_FIRST
        }
    }

    suspend fun setSortOrder(order: SortOrder) {
        context.cleanerDataStore.edit { prefs ->
            prefs[Keys.SORT_ORDER] = order.name
        }
    }
}
