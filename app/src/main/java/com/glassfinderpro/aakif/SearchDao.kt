package com.glassfinderpro.aakif

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SearchDao {
    @Query("SELECT * FROM recent_searches ORDER BY timestamp DESC LIMIT 10")
    fun getRecentSearches(): Flow<List<RecentSearch>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRaw(search: RecentSearch)

    suspend fun insertSearch(search: RecentSearch) {
        recordSearch(search.query)
    }

    @Query("DELETE FROM recent_searches WHERE LOWER(`query`) = LOWER(:query)")
    suspend fun deleteSearchCaseInsensitive(query: String)

    @Query("DELETE FROM recent_searches WHERE `query` = :query")
    suspend fun deleteSearch(query: String)

    @Query("DELETE FROM recent_searches WHERE query NOT IN (SELECT query FROM recent_searches ORDER BY timestamp DESC LIMIT 10)")
    suspend fun trimToTen()

    @Transaction
    suspend fun recordSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        deleteSearchCaseInsensitive(trimmed)
        insertRaw(RecentSearch(query = trimmed, timestamp = System.currentTimeMillis()))
        trimToTen()
    }

    @Query("DELETE FROM recent_searches")
    suspend fun clearAll()
}
