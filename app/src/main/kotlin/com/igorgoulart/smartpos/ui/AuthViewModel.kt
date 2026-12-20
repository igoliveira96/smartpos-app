package com.igorgoulart.smartpos.ui

import com.igorgoulart.smartpos.R
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.igorgoulart.smartpos.data.remote.ApiException
import com.igorgoulart.smartpos.data.AuthRepository
import com.igorgoulart.smartpos.data.SessionExpiredException
import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val email: String = "",
    val password: String = "",
    val initializing: Boolean = true,
    val busy: Boolean = false,
    val error: UiText? = null,
    val notice: UiText? = null
)

@HiltViewModel
class AuthViewModel @Inject constructor(private val repository: AuthRepository) : ViewModel() {
    private val current = MutableStateFlow(AuthUiState())
    val state = current.asStateFlow()
    val session = repository.session

    init {
        viewModelScope.launch {
            try {
                repository.restore()
            } catch (exception: IOException) {
                current.update { it.copy(error = errorMessage(exception)) }
            } catch (_: GeneralSecurityException) {
                current.update { it.copy(error = UiText(R.string.session_access_failed)) }
            } finally {
                current.update { it.copy(initializing = false) }
            }
        }
    }

    fun emailChanged(value: String) {
        current.update { it.copy(email = value, error = null, notice = null) }
    }

    fun passwordChanged(value: String) {
        current.update { it.copy(password = value, error = null, notice = null) }
    }

    fun login() {
        val input = current.value
        if (input.busy || input.initializing) return
        val email = input.email.trim()
        if (!email.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) || email.length > 255) {
            current.update { it.copy(error = UiText(R.string.email_invalid)) }
            return
        }
        if (input.password.isBlank() || input.password.length > 72) {
            current.update { it.copy(error = UiText(R.string.password_invalid)) }
            return
        }
        current.update { it.copy(busy = true, error = null, notice = null) }
        viewModelScope.launch {
            try {
                repository.login(email, input.password)
                current.update { it.copy(password = "", email = email) }
            } catch (exception: IOException) {
                current.update { it.copy(error = errorMessage(exception)) }
            } catch (_: GeneralSecurityException) {
                current.update { it.copy(error = UiText(R.string.session_protection_failed)) }
            } finally {
                current.update { it.copy(busy = false) }
            }
        }
    }

    fun logout() {
        if (current.value.busy) return
        current.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val revoked = repository.logout()
                current.update {
                    it.copy(password = "", notice = if (revoked) UiText(R.string.signed_out) else UiText(R.string.signed_out_local))
                }
            } finally {
                current.update { it.copy(busy = false) }
            }
        }
    }

    suspend fun maintainSession() {
        session.collectLatest { saved ->
            if (saved == null) return@collectLatest
            while (true) {
                if (!current.value.initializing && !current.value.busy) {
                    try {
                        repository.accessToken()
                        current.update { it.copy(error = null) }
                    } catch (exception: SessionExpiredException) {
                        current.update { it.copy(error = errorMessage(exception), password = "") }
                        return@collectLatest
                    } catch (exception: IOException) {
                        current.update { it.copy(error = errorMessage(exception)) }
                    } catch (_: GeneralSecurityException) {
                        current.update { it.copy(error = UiText(R.string.session_protection_failed)) }
                    }
                }
                delay(15_000)
            }
        }
    }

    private fun errorMessage(exception: IOException): UiText = when (exception) {
        is SessionExpiredException -> UiText(R.string.session_expired)
        is ApiException -> when (exception.status) {
            400 -> UiText(R.string.check_credentials)
            401, 403 -> UiText(R.string.credentials_invalid)
            429 -> UiText(R.string.rate_limited)
            else -> UiText(R.string.server_unavailable_shortly)
        }
        else -> UiText(R.string.connection_failed)
    }
}
