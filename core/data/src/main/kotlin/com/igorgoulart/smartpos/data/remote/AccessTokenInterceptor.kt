package com.igorgoulart.smartpos.data.remote

import com.igorgoulart.smartpos.data.AuthRepository
import com.igorgoulart.smartpos.di.ApiBaseUrl
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Response

class AccessTokenInterceptor @Inject constructor(
    private val repository: AuthRepository,
    @ApiBaseUrl baseUrl: String
) : Interceptor {
    private val origin = baseUrl.toHttpUrl()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        require(request.url.scheme == origin.scheme && request.url.host == origin.host && request.url.port == origin.port)
        val token = runBlocking { repository.accessToken() }
        return chain.proceed(request.newBuilder().header("Authorization", "Bearer $token").build())
    }
}
