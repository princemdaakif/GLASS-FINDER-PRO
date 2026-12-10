package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable

@Immutable
data class CategoryItem(
    val id: String,
    val title: String,
    val parentTitle: String? = null
)

@Immutable
data class ProductItem(
    val id: String,
    val title: String,
    val goodsNo: String,
    val description: String,
    val categoryId: String,
    val categoryTitle: String,
    val imageUrl: String,
    val mobiles: List<String>,
    val stock: Int,
    val price: Double
)

@Immutable
data class DeviceGroup(
    val groupName: String,
    val devices: List<String>
)

@Immutable
data class NEMinuteItem(
    val title: String,
    val type: String,
    val imageUrl: String,
    val compatibleDevices: List<String>,
    val deviceGroups: List<DeviceGroup> = emptyList()
)
