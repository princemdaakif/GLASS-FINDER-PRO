package com.glassfinderpro.aakif

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Conditional HTTP fetch outcome supporting ETag (`If-None-Match`) and
 * `Last-Modified` (`If-Modified-Since`) caching.
 */
sealed class ConditionalCatalogResult<out T> {
    data class Updated<T>(
        val items: List<T>,
        val etag: String? = null,
        val lastModified: String? = null
    ) : ConditionalCatalogResult<T>()

    data class NotModified(
        val etag: String? = null,
        val lastModified: String? = null
    ) : ConditionalCatalogResult<Nothing>()
}

@Entity(tableName = "meibo_catalog_products")
data class MeiboProductEntity(
    @PrimaryKey val id: String,
    val title: String,
    val goodsNo: String,
    val description: String,
    val categoryId: String,
    val categoryTitle: String,
    val imageUrl: String,
    val mobilesJson: String,
    val stock: Int,
    val price: Double,
    val sortOrder: Int
)

@Entity(tableName = "meibo_catalog_categories")
data class MeiboCategoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val parentTitle: String?,
    val sortOrder: Int
)

@Entity(tableName = "neminute_catalog_items")
data class NeMinuteCatalogEntity(
    @PrimaryKey val itemKey: String,
    val title: String,
    val type: String,
    val imageUrl: String,
    val compatibleDevicesJson: String,
    val deviceGroupsJson: String,
    val sortOrder: Int
)

@Entity(tableName = "catalog_sync_meta")
data class CatalogSyncMetaEntity(
    @PrimaryKey val sourceKey: String,
    val etag: String? = null,
    val lastModified: String? = null,
    val lastCheckedAtMs: Long = 0L,
    val lastUpdatedAtMs: Long = 0L,
    val itemCount: Int = 0
) {
    companion object {
        const val SOURCE_MEIBO = "meibo"
        const val SOURCE_NEMINUTE = "neminute"
        const val SOURCE_MEIBO_CATEGORIES = "meibo_categories"
    }
}

@Dao
interface CatalogDao {
    @Query("SELECT * FROM meibo_catalog_products ORDER BY sortOrder ASC")
    fun observeMeiboProducts(): Flow<List<MeiboProductEntity>>

    @Query("SELECT * FROM meibo_catalog_categories ORDER BY sortOrder ASC")
    fun observeMeiboCategories(): Flow<List<MeiboCategoryEntity>>

    @Query("SELECT * FROM neminute_catalog_items ORDER BY sortOrder ASC")
    fun observeNeMinuteItems(): Flow<List<NeMinuteCatalogEntity>>

    @Query("SELECT * FROM catalog_sync_meta")
    fun observeSyncMeta(): Flow<List<CatalogSyncMetaEntity>>

    @Query("SELECT * FROM meibo_catalog_products ORDER BY sortOrder ASC")
    suspend fun getAllMeiboProducts(): List<MeiboProductEntity>

    @Query("SELECT * FROM meibo_catalog_categories ORDER BY sortOrder ASC")
    suspend fun getAllMeiboCategories(): List<MeiboCategoryEntity>

    @Query("SELECT * FROM neminute_catalog_items ORDER BY sortOrder ASC")
    suspend fun getAllNeMinuteItems(): List<NeMinuteCatalogEntity>

    @Query("SELECT COUNT(*) FROM meibo_catalog_products")
    suspend fun getMeiboCount(): Int

    @Query("SELECT COUNT(*) FROM neminute_catalog_items")
    suspend fun getNeMinuteCount(): Int

    @Query("SELECT * FROM catalog_sync_meta WHERE sourceKey = :sourceKey LIMIT 1")
    suspend fun getSyncMeta(sourceKey: String): CatalogSyncMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncMeta(meta: CatalogSyncMetaEntity)

    @Query("DELETE FROM meibo_catalog_products")
    suspend fun deleteAllMeiboProducts()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeiboProducts(products: List<MeiboProductEntity>)

    @Query("DELETE FROM meibo_catalog_categories")
    suspend fun deleteAllMeiboCategories()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeiboCategories(categories: List<MeiboCategoryEntity>)

    @Query("DELETE FROM neminute_catalog_items")
    suspend fun deleteAllNeMinuteItems()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNeMinuteItems(items: List<NeMinuteCatalogEntity>)

    /**
     * Atomically replaces the saved Meibo catalog only after a complete, valid download.
     */
    @Transaction
    suspend fun replaceMeiboCatalogAtomically(
        products: List<MeiboProductEntity>,
        meta: CatalogSyncMetaEntity
    ) {
        if (products.isEmpty()) return
        deleteAllMeiboProducts()
        insertMeiboProducts(products)
        upsertSyncMeta(meta)
    }

    /**
     * Atomically replaces the saved Meibo categories only after a complete, valid download.
     */
    @Transaction
    suspend fun replaceMeiboCategoriesAtomically(
        categories: List<MeiboCategoryEntity>,
        meta: CatalogSyncMetaEntity
    ) {
        if (categories.isEmpty()) return
        deleteAllMeiboCategories()
        insertMeiboCategories(categories)
        upsertSyncMeta(meta)
    }

    /**
     * Atomically replaces the saved NE-Minute catalog only after a complete, valid download.
     */
    @Transaction
    suspend fun replaceNeMinuteCatalogAtomically(
        items: List<NeMinuteCatalogEntity>,
        meta: CatalogSyncMetaEntity
    ) {
        if (items.isEmpty()) return
        deleteAllNeMinuteItems()
        insertNeMinuteItems(items)
        upsertSyncMeta(meta)
    }
}

internal object CatalogEntityMapper {

    fun toMeiboEntity(product: ProductItem, sortOrder: Int): MeiboProductEntity {
        val mobArr = JSONArray()
        for (m in product.mobiles) {
            mobArr.put(m)
        }
        val safeId = product.id.ifBlank { "meibo_${sortOrder}_${product.goodsNo}_${product.title.hashCode()}" }
        return MeiboProductEntity(
            id = safeId,
            title = product.title,
            goodsNo = product.goodsNo,
            description = product.description,
            categoryId = product.categoryId,
            categoryTitle = product.categoryTitle,
            imageUrl = product.imageUrl,
            mobilesJson = mobArr.toString(),
            stock = product.stock,
            price = product.price,
            sortOrder = sortOrder
        )
    }

    fun toDomain(entity: MeiboProductEntity): ProductItem {
        val mobs = parseStringJsonArray(entity.mobilesJson)
        return ProductItem(
            id = entity.id,
            title = entity.title,
            goodsNo = entity.goodsNo,
            description = entity.description,
            categoryId = entity.categoryId,
            categoryTitle = entity.categoryTitle,
            imageUrl = entity.imageUrl,
            mobiles = mobs,
            stock = entity.stock,
            price = entity.price
        )
    }

    fun toCategoryEntity(category: CategoryItem, sortOrder: Int): MeiboCategoryEntity {
        return MeiboCategoryEntity(
            id = category.id,
            title = category.title,
            parentTitle = category.parentTitle,
            sortOrder = sortOrder
        )
    }

    fun toDomain(entity: MeiboCategoryEntity): CategoryItem {
        return CategoryItem(
            id = entity.id,
            title = entity.title,
            parentTitle = entity.parentTitle
        )
    }

    fun toNeMinuteEntity(item: NEMinuteItem, sortOrder: Int): NeMinuteCatalogEntity {
        val devArr = JSONArray()
        for (d in item.compatibleDevices) {
            devArr.put(d)
        }
        val groupArr = JSONArray()
        for (g in item.deviceGroups) {
            val gDevs = JSONArray()
            for (d in g.devices) {
                gDevs.put(d)
            }
            groupArr.put(
                JSONObject().apply {
                    put("groupName", g.groupName)
                    put("devices", gDevs)
                }
            )
        }
        return NeMinuteCatalogEntity(
            itemKey = "${sortOrder}|${item.title}|${item.type}|${item.imageUrl.hashCode()}",
            title = item.title,
            type = item.type,
            imageUrl = item.imageUrl,
            compatibleDevicesJson = devArr.toString(),
            deviceGroupsJson = groupArr.toString(),
            sortOrder = sortOrder
        )
    }

    fun toDomain(entity: NeMinuteCatalogEntity): NEMinuteItem {
        val devs = parseStringJsonArray(entity.compatibleDevicesJson)
        val groups = try {
            val arr = JSONArray(entity.deviceGroupsJson)
            ArrayList<DeviceGroup>(arr.length()).apply {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val gDevs = parseStringJsonArray(obj.optJSONArray("devices"))
                    add(
                        DeviceGroup(
                            groupName = obj.optString("groupName", "General"),
                            devices = gDevs
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
        return NEMinuteItem(
            title = entity.title,
            type = entity.type,
            imageUrl = entity.imageUrl,
            compatibleDevices = devs,
            deviceGroups = groups
        )
    }

    private fun parseStringJsonArray(rawJson: String): List<String> {
        if (rawJson.isBlank()) return emptyList()
        return try {
            parseStringJsonArray(JSONArray(rawJson))
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun parseStringJsonArray(arr: JSONArray?): List<String> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val v = arr.optString(i, "")
            if (v.isNotEmpty()) out.add(v)
        }
        return out
    }
}
