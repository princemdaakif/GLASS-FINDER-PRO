package com.glassfinderpro.aakif

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Offline Room cache entry for automated in-app Google AI Mode display combo lookups.
 * Primary key combines normalized part type and model key (e.g. `"DISPLAY::OPPO A3X"`).
 */
@Entity(
    tableName = "display_combo_cache",
    indices = [
        Index(value = ["modelKey"]),
        Index(value = ["updatedAtMs"])
    ]
)
data class DisplayComboEntity(
    @PrimaryKey val cacheKey: String,
    val modelKey: String,
    val displayModel: String,
    val partType: String,
    val panelSummary: String,
    val compatibleModelsJson: String,
    val notes: String,
    val rawExcerpt: String,
    val sourceUrl: String,
    val updatedAtMs: Long,
    @ColumnInfo(defaultValue = "[]")
    val partCodesJson: String = "[]",
    @ColumnInfo(defaultValue = "QUICK")
    val sweepMode: String = "QUICK",
    @ColumnInfo(defaultValue = "1")
    val promptsCompleted: Int = 1,
    @ColumnInfo(defaultValue = "1")
    val promptsTotal: Int = 1
)

@Dao
interface DisplayComboDao {
    @Query("SELECT * FROM display_combo_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getByCacheKey(cacheKey: String): DisplayComboEntity?

    @Query("SELECT * FROM display_combo_cache ORDER BY updatedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 25): Flow<List<DisplayComboEntity>>

    @Query("SELECT * FROM display_combo_cache ORDER BY updatedAtMs DESC LIMIT :limit")
    suspend fun getRecentSnapshot(limit: Int = 12): List<DisplayComboEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DisplayComboEntity)

    @Query("DELETE FROM display_combo_cache WHERE cacheKey = :cacheKey")
    suspend fun deleteByCacheKey(cacheKey: String)

    @Query("DELETE FROM display_combo_cache")
    suspend fun clearAll()
}

/**
 * Repository abstracting offline Room persistence for [DisplayComboResult].
 */
class DisplayComboRepository(private val dao: DisplayComboDao) {

    fun observeRecent(limit: Int = 25): Flow<List<DisplayComboEntity>> = dao.observeRecent(limit)

    suspend fun getRecentSnapshot(limit: Int = 350): List<DisplayComboEntity> = dao.getRecentSnapshot(limit)

    suspend fun getCached(modelKey: String, partType: ComboPartType): DisplayComboResult? {
        val key = DisplayComboEngine.buildCacheKey(modelKey, partType)
        val entity = dao.getByCacheKey(key) ?: return null
        return DisplayComboEngine.entityToResult(entity, fromCache = true)
    }

    suspend fun getCachedForPart(modelKey: String, partType: SparePartType): DisplayComboResult? {
        val key = DisplayComboEngine.buildPartCacheKey(modelKey, partType)
        val entity = dao.getByCacheKey(key) ?: return null
        return DisplayComboEngine.entityToResult(entity, fromCache = true)
    }

    suspend fun saveResult(result: DisplayComboResult) {
        if (result.compatibleModels.isEmpty()) return
        val entity = DisplayComboEngine.resultToEntity(result)
        dao.upsert(entity)
    }

    suspend fun savePartResult(result: DisplayComboResult) {
        if (result.compatibleModels.isEmpty()) return
        val entity = DisplayComboEngine.resultToPartEntity(result)
        dao.upsert(entity)
    }

    suspend fun delete(modelKey: String, partType: ComboPartType) {
        dao.deleteByCacheKey(DisplayComboEngine.buildCacheKey(modelKey, partType))
    }

    suspend fun deleteForPart(modelKey: String, partType: SparePartType) {
        dao.deleteByCacheKey(DisplayComboEngine.buildPartCacheKey(modelKey, partType))
    }

    suspend fun deleteByCacheKey(cacheKey: String) {
        dao.deleteByCacheKey(cacheKey)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }
}
