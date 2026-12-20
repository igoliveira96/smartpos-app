package com.igorgoulart.smartpos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import com.igorgoulart.smartpos.ui.AuthUiState
import com.igorgoulart.smartpos.ui.SmartPosScreen
import com.igorgoulart.smartpos.ui.theme.SmartPOSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SmartPosScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun startupShowsBrandedLogoUntilSessionIsRestored() {
        var state by mutableStateOf(AuthUiState())
        compose.setContent {
            SmartPOSTheme { SmartPosScreen(state, null, {}, {}, {}, {}) }
        }

        compose.onNodeWithTag("smartpos-logo").assertIsDisplayed()
        compose.onNodeWithText("Entrar").assertDoesNotExist()

        compose.runOnIdle { state = state.copy(initializing = false) }

        compose.onNodeWithTag("smartpos-logo").assertIsDisplayed()
        compose.onNodeWithText("Entrar").assertIsDisplayed()
    }

    @Test
    fun loginShowsHomeAndLogoutReturnsToLogin() {
        var submittedEmail = ""
        var submittedPassword = ""
        compose.setContent {
            var state by remember { mutableStateOf(AuthUiState(initializing = false)) }
            var sessionEmail by remember { mutableStateOf<String?>(null) }
            SmartPOSTheme {
                SmartPosScreen(
                    state = state,
                    email = sessionEmail,
                    onEmailChanged = { state = state.copy(email = it) },
                    onPasswordChanged = { state = state.copy(password = it) },
                    onLogin = {
                        submittedEmail = state.email
                        submittedPassword = state.password
                        sessionEmail = state.email
                        state = state.copy(password = "")
                    },
                    onLogout = { sessionEmail = null }
                )
            }
        }
        compose.onNodeWithTag("smartpos-logo").assertIsDisplayed()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("operador@example.com")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("test-password")
        compose.onNodeWithContentDescription("Mostrar senha").performClick()
        compose.onNodeWithContentDescription("Ocultar senha").assertIsDisplayed()
        compose.onNodeWithText("Entrar").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Abrir menu").performClick()
        compose.onNodeWithText("Configurações").performClick()
        compose.onNodeWithText("Olá").assertIsDisplayed()
        assertEquals("operador@example.com", submittedEmail)
        assertEquals("test-password", submittedPassword)
        compose.onNodeWithText("Sair da conta").performClick()
        compose.onNodeWithText("Entre para começar").assertIsDisplayed()
        compose.onNodeWithTag("smartpos-logo").assertIsDisplayed()
        compose.onNodeWithText("Entrar").assertIsDisplayed()
    }

    @Test
    fun helpExplainsHowToGetAccess() {
        compose.setContent {
            SmartPOSTheme { SmartPosScreen(AuthUiState(initializing = false), null, {}, {}, {}, {}) }
        }
        compose.onNodeWithText("Precisa de ajuda?").performScrollTo().performClick()
        compose.onNodeWithText("Acesso ao SmartPOS").assertIsDisplayed()
        compose.onNodeWithText("Entendi").performClick()
        compose.onNodeWithText("Entrar").assertIsDisplayed()
    }
}
