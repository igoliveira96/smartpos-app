package com.igorgoulart.smartpos.data.remote

import com.igorgoulart.smartpos.data.AuthRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

class TokenAuthenticator @Inject constructor(private val repository: AuthRepository) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.priorResponse != null) return null
        val rejected = response.request.header("Authorization")?.removePrefix("Bearer ") ?: return null
        val token = try {
            runBlocking { repository.accessToken(rejected) }
        } catch (_: IOException) {
            return null
        }
        return response.request.newBuilder().header("Authorization", "Bearer $token").build()
    }
}
