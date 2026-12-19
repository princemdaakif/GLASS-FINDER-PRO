package com.glassfinderpro.aakif

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceSpecDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(spec: DeviceSpecEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(specs: List<DeviceSpecEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(specs: List<DeviceSpecEntity>)

    @Query("SELECT * FROM device_specs WHERE modelKey = :modelKey LIMIT 1")
    suspend fun getByKey(modelKey: String): DeviceSpecEntity?

    @Query("SELECT * FROM device_specs WHERE modelKey IN (:keys)")
    suspend fun getSpecsByKeys(keys: List<String>): List<DeviceSpecEntity>

    @Query("SELECT * FROM device_specs WHERE modelKey = :modelKey LIMIT 1")
    fun observeByKey(modelKey: String): Flow<DeviceSpecEntity?>

    @Query("SELECT COUNT(*) FROM device_specs")
    suspend fun getCount(): Int

    @Query("SELECT COUNT(*) FROM device_specs")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM device_specs ORDER BY lastUpdated DESC")
    suspend fun getAll(): List<DeviceSpecEntity>

    @Query(
        """
        SELECT * FROM device_specs
        WHERE model LIKE '%' || :query || '%'
           OR brand LIKE '%' || :query || '%'
           OR knownAsJson LIKE '%' || :query || '%'
           OR modelKey LIKE '%' || :compactKey || '%'
        ORDER BY
            CASE
                WHEN LOWER(model) = LOWER(:query) THEN 0
                WHEN LOWER(model) LIKE LOWER(:query) || '%' THEN 1
                WHEN modelKey LIKE :compactKey || '%' THEN 2
                ELSE 3
            END,
            LENGTH(model) ASC
        LIMIT :limit
        """
    )
    suspend fun searchDevices(
        query: String,
        compactKey: String,
        limit: Int = 100
    ): List<DeviceSpecEntity>

    @Query(
        """
        SELECT * FROM device_specs
        WHERE deviceType = :deviceType
          AND (
              model LIKE '%' || :query || '%'
              OR brand LIKE '%' || :query || '%'
              OR knownAsJson LIKE '%' || :query || '%'
              OR modelKey LIKE '%' || :compactKey || '%'
          )
        ORDER BY
            CASE
                WHEN LOWER(model) = LOWER(:query) THEN 0
                WHEN LOWER(model) LIKE LOWER(:query) || '%' THEN 1
                WHEN modelKey LIKE :compactKey || '%' THEN 2
                ELSE 3
            END,
            LENGTH(model) ASC
        LIMIT :limit
        """
    )
    suspend fun searchDevicesByType(
        query: String,
        compactKey: String,
        deviceType: String,
        limit: Int = 100
    ): List<DeviceSpecEntity>

    @Query(
        """
        SELECT * FROM device_specs
        WHERE heightMm > 0
          AND widthMm > 0
          AND deviceType = :deviceType
          AND heightMm BETWEEN :minHeight AND :maxHeight
          AND widthMm BETWEEN :minWidth AND :maxWidth
          AND isCurved = :isCurved
          AND cutoutType = :cutoutType
          AND modelKey != :excludeKey
        ORDER BY ABS(heightMm - :targetHeight) + ABS(widthMm - :targetWidth) ASC
        LIMIT :limit
        """
    )
    suspend fun findDimensionMatches(
        targetHeight: Double,
        targetWidth: Double,
        minHeight: Double,
        maxHeight: Double,
        minWidth: Double,
        maxWidth: Double,
        isCurved: Boolean,
        cutoutType: String,
        deviceType: String,
        excludeKey: String,
        limit: Int = 20
    ): List<DeviceSpecEntity>

    @Query("UPDATE device_specs SET fitYesCount = fitYesCount + 1, lastUpdated = :now WHERE modelKey = :modelKey")
    suspend fun incrementFitYes(modelKey: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE device_specs SET fitNoCount = fitNoCount + 1, lastUpdated = :now WHERE modelKey = :modelKey")
    suspend fun incrementFitNo(modelKey: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE device_specs SET excludedModelsJson = :excludedJson, lastUpdated = :now WHERE modelKey = :modelKey")
    suspend fun updateExcludedModels(modelKey: String, excludedJson: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE device_specs SET imageUrl = :imageUrl, lastUpdated = :now WHERE modelKey = :modelKey")
    suspend fun updateImageUrl(modelKey: String, imageUrl: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM device_specs WHERE isOfflineSeed = 1")
    suspend fun purgeLegacyOfflineSeeds()

    @Query("DELETE FROM device_specs")
    suspend fun clearAll()
}
