package com.igorgoulart.smartpos.data

import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(val id: String, val name: String, val email: String, val active: Boolean)

@Serializable
data class StoreUnit(val id: String, val name: String, val code: String, val active: Boolean)

@Serializable
data class UserUnits(val userId: String, val units: List<StoreUnit>)

data class HomeData(val profile: UserProfile, val units: List<StoreUnit>)

fun interface HomeDataSource {
    suspend fun load(): HomeData
}
