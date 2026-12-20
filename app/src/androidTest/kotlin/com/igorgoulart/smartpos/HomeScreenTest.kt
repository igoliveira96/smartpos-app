package com.igorgoulart.smartpos

import com.igorgoulart.smartpos.core.ui.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.UserProfile
import com.igorgoulart.smartpos.ui.AuthUiState
import com.igorgoulart.smartpos.ui.home.HomeScreen
import com.igorgoulart.smartpos.ui.home.HomeUiState
import com.igorgoulart.smartpos.ui.theme.SmartPOSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()
    private val units = listOf(StoreUnit("1", "Loja Centro", "CTR-001", true), StoreUnit("2", "Loja Norte", "NRT-002", true))
    private val state = HomeUiState(loading = false, profile = UserProfile("user", "Ana Martins", "ana@example.com", true), units = units, selectedUnitId = "1")

    @Test
    fun unitSelectionRequiresConfirmationAndSupportsCodeSearch() {
        var confirmed: String? = null
        compose.setContent {
            var current by remember { mutableStateOf(state) }
            SmartPOSTheme {
                HomeScreen(current, AuthUiState(initializing = false), {}, { confirmed = it; current = current.copy(selectedUnitId = it) }, {})
            }
        }
        compose.onNodeWithContentDescription("Trocar unidade").performClick()
        compose.onNodeWithText("Loja Norte").performClick()
        compose.onNodeWithContentDescription("Fechar seleção de unidade").performClick()
        compose.onNodeWithTag("unit-selector").assertIsDisplayed()
        assertEquals(null, confirmed)
        compose.onNodeWithContentDescription("Trocar unidade").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("NRT")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Loja Norte").performClick()
        compose.onNodeWithText("Confirmar unidade").performClick()
        assertEquals("2", confirmed)
        compose.onNodeWithText("NRT-002").assertIsDisplayed()
        compose.onNodeWithText("Nova venda").assertIsNotEnabled()
    }

    @Test
    fun singleUnitDoesNotOfferSwitchingAndProfileShowsServerDetails() {
        compose.setContent {
            SmartPOSTheme { HomeScreen(state.copy(units = units.take(1)), AuthUiState(initializing = false), {}, {}, {}) }
        }
        compose.onNodeWithTag("unit-selector").assertHasNoClickAction()
        compose.onNodeWithContentDescription("Minha conta").performClick()
        compose.onNodeWithText("Ana Martins").assertIsDisplayed()
        compose.onNodeWithText("ana@example.com").assertIsDisplayed()
        compose.onNodeWithText("Fechar").performClick()
        compose.onNodeWithText("Olá, Ana").assertIsDisplayed()
    }

    @Test
    fun emptyAssignmentExplainsAccessAndDoesNotOfferFakeUnit() {
        compose.setContent {
            SmartPOSTheme { HomeScreen(state.copy(units = emptyList(), selectedUnitId = null), AuthUiState(initializing = false), {}, {}, {}) }
        }
        compose.onNodeWithText("Nenhuma unidade disponível").assertIsDisplayed()
        compose.onNodeWithText("Solicite acesso ao administrador.").assertIsDisplayed()
        compose.onNodeWithText("Unidades").performScrollTo().performClick()
        compose.onNodeWithText("Você ainda não tem unidades ativas vinculadas.").assertIsDisplayed()
        compose.onNodeWithText("Confirmar unidade").assertIsNotEnabled()
    }

    @Test
    fun failedLoadCanBeRetried() {
        var retries = 0
        compose.setContent {
            SmartPOSTheme { HomeScreen(HomeUiState(loading = false, error = com.igorgoulart.smartpos.ui.UiText(R.string.connection_failed)), AuthUiState(initializing = false), { retries++ }, {}, {}) }
        }
        compose.onNodeWithText("Tentar novamente").performScrollTo().performClick()
        assertEquals(1, retries)
    }
}
