package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Immutable
@Entity(
    tableName = "gsmarena_model_cards",
    indices = [
        Index(value = ["canonicalModelKey"]),
        Index(value = ["deviceUrl"])
    ]
)
data class GsmArenaModelCardEntity(
    @PrimaryKey
    val queryKey: String,
    val canonicalModelKey: String,
    val deviceUrl: String,
    val modelName: String,
    val brand: String,
    val deviceType: String = "Smartphone",
    val screenSize: String? = null,
    val dimensions: String? = null,
    val resolution: String? = null,
    val displayType: String? = null,
    val launchDate: String? = null,
    val chipset: String? = null,
    val memory: String? = null,
    val battery: String? = null,
    val photoUrl: String? = null,
    val localImagePath: String? = null,
    val fullSpecsJson: String? = null,
    val fetchedAt: Long = System.currentTimeMillis()
) {
    fun hasAnySpecs(): Boolean = listOf(
        screenSize,
        dimensions,
        resolution,
        displayType,
        launchDate,
        chipset,
        memory,
        battery
    ).any { !it.isNullOrBlank() } || (!fullSpecsJson.isNullOrBlank() && fullSpecsJson != "[]")
}

@Dao
interface GsmArenaModelCardDao {
    @Query(
        """
        SELECT * FROM gsmarena_model_cards
        WHERE queryKey = :queryKey OR canonicalModelKey = :canonicalKey
        ORDER BY fetchedAt DESC
        LIMIT 1
        """
    )
    suspend fun findByQueryOrCanonicalKey(
        queryKey: String,
        canonicalKey: String
    ): GsmArenaModelCardEntity?

    @Query("SELECT * FROM gsmarena_model_cards WHERE deviceUrl = :deviceUrl LIMIT 1")
    suspend fun findByDeviceUrl(deviceUrl: String): GsmArenaModelCardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: GsmArenaModelCardEntity)

    @Query("DELETE FROM gsmarena_model_cards")
    suspend fun clearAll()
}
