package com.igorgoulart.smartpos.data

import kotlinx.serialization.Serializable

@Serializable
data class Session(
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val accessExpiresAt: Long,
    val refreshExpiresAt: Long
) {
    fun needsRefresh(now: Long): Boolean = accessExpiresAt <= now + 30_000
}

interface SessionStore {
    fun read(): Session?
    fun write(session: Session)
    fun clear()
}

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class RefreshRequest(val refreshToken: String)

@Serializable
data class TokenPair(
    val accessToken: String,
    val tokenType: String,
    val expiresIn: Long,
    val refreshToken: String,
    val refreshExpiresAt: String
)
