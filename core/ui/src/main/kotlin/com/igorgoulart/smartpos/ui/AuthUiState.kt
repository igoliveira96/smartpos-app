package com.igorgoulart.smartpos.ui

data class AuthUiState(
    val email: String = "",
    val password: String = "",
    val initializing: Boolean = true,
    val busy: Boolean = false,
    val error: UiText? = null,
    val notice: UiText? = null
)
