package com.igorgoulart.smartpos.data

import kotlinx.coroutines.flow.StateFlow

interface AuthDataSource {
    val session: StateFlow<Session?>
    suspend fun restore()
    suspend fun login(email: String, password: String): Session
    suspend fun accessToken(rejectedToken: String? = null): String
    suspend fun logout(): Boolean
}
