package com.igorgoulart.smartpos.data

import retrofit2.http.GET

interface HomeApi {
    @GET("api/v1/me")
    suspend fun profile(): UserProfile

    @GET("api/v1/me/units")
    suspend fun units(): UserUnits
}
