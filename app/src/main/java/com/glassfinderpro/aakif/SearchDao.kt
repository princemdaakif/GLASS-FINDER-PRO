package com.glassfinderpro.aakif

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SearchDao {
    @Query("SELECT * FROM recent_searches ORDER BY timestamp DESC LIMIT 25")
    fun getRecentSearches(): Flow<List<RecentSearch>>

    @Query("SELECT * FROM recent_searches ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentSearchesSnapshot(limit: Int = 10): List<RecentSearch>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRaw(search: RecentSearch)

    @Transaction
    suspend fun insertSearch(search: RecentSearch) {
        recordSearch(search.query, search.timestamp)
    }

    @Query("DELETE FROM recent_searches WHERE LOWER(`query`) = LOWER(:query)")
    suspend fun deleteSearchCaseInsensitive(query: String)

    @Query("DELETE FROM recent_searches WHERE `query` = :query")
    suspend fun deleteSearch(query: String)

    @Query("DELETE FROM recent_searches WHERE query NOT IN (SELECT query FROM recent_searches ORDER BY timestamp DESC LIMIT 25)")
    suspend fun trimToTwentyFive()

    @Transaction
    suspend fun recordSearch(query: String, timestamp: Long = System.currentTimeMillis()) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        deleteSearchCaseInsensitive(trimmed)
        insertRaw(RecentSearch(query = trimmed, timestamp = timestamp))
        trimToTwentyFive()
    }

    @Query("DELETE FROM recent_searches")
    suspend fun clearAll()
}
