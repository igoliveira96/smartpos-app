package com.igorgoulart.smartpos.data

import retrofit2.http.Body
import retrofit2.http.POST

interface AuthApi {
    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequest): TokenPair

    @POST("api/v1/auth/refresh")
    suspend fun refresh(@Body request: RefreshRequest): TokenPair

    @POST("api/v1/auth/logout")
    suspend fun logout(@Body request: RefreshRequest)
}
