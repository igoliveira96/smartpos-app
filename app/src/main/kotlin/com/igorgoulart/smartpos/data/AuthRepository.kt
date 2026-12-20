package com.igorgoulart.smartpos.data

import java.io.IOException
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import com.igorgoulart.smartpos.data.remote.ApiException
import com.igorgoulart.smartpos.data.remote.apiCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class SessionExpiredException : IOException("Sua sessão expirou. Entre novamente.")

@Singleton
class AuthRepository @Inject constructor(
    private val api: AuthApi,
    private val store: SessionStore,
    private val clock: Clock = Clock.systemUTC()
) {
    private val mutex = Mutex()
    private val current = MutableStateFlow<Session?>(null)
    val session = current.asStateFlow()

    suspend fun restore() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val saved = store.read() ?: return@withLock
            if (saved.refreshExpiresAt <= clock.millis()) {
                store.clear()
            } else {
                current.value = saved
            }
        }
        if (current.value != null) accessToken()
    }

    suspend fun login(email: String, password: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            save(apiCall { api.login(LoginRequest(email, password)) }, email)
        }
    }

    suspend fun accessToken(rejectedToken: String? = null): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val saved = current.value ?: throw SessionExpiredException()
            if (saved.refreshExpiresAt <= clock.millis()) {
                clear()
                throw SessionExpiredException()
            }
            if (rejectedToken != null && saved.accessToken != rejectedToken) {
                return@withLock saved.accessToken
            }
            if (rejectedToken == null && !saved.needsRefresh(clock.millis())) {
                return@withLock saved.accessToken
            }
            try {
                save(apiCall { api.refresh(RefreshRequest(saved.refreshToken)) }, saved.email).accessToken
            } catch (exception: ApiException) {
                if (exception.status == 401 || exception.status == 403) {
                    clear()
                    throw SessionExpiredException()
                }
                throw exception
            }
        }
    }

    suspend fun logout(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                current.value?.let { apiCall { api.logout(RefreshRequest(it.refreshToken)) } }
                true
            } catch (exception: ApiException) {
                exception.status == 401 || exception.status == 403
            } catch (_: IOException) {
                false
            } finally {
                clear()
            }
        }
    }

    private fun save(pair: TokenPair, email: String): Session {
        val saved = try {
            require(pair.accessToken.isNotBlank() && pair.refreshToken.isNotBlank())
            require(pair.tokenType.equals("Bearer", ignoreCase = true) && pair.expiresIn > 0)
            val expires = Math.addExact(clock.millis(), Math.multiplyExact(pair.expiresIn, 1000))
            val refresh = Instant.parse(pair.refreshExpiresAt).toEpochMilli()
            require(refresh > clock.millis())
            Session(email, pair.accessToken, pair.refreshToken, expires, refresh)
        } catch (exception: RuntimeException) {
            throw IOException("Resposta inválida do servidor.", exception)
        }
        store.write(saved)
        current.value = saved
        return saved
    }

    private fun clear() {
        current.value = null
        store.clear()
    }
}
