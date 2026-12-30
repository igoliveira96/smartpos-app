package com.igorgoulart.smartpos

import com.igorgoulart.smartpos.core.ui.R
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.igorgoulart.smartpos.data.*
import com.igorgoulart.smartpos.data.products.ProductDataSource
import com.igorgoulart.smartpos.data.products.ProductDto
import com.igorgoulart.smartpos.data.products.SaleProduct
import com.igorgoulart.smartpos.data.products.UnitProductDto
import com.igorgoulart.smartpos.data.sales.*
import com.igorgoulart.smartpos.ui.*
import com.igorgoulart.smartpos.ui.commerce.*
import com.igorgoulart.smartpos.ui.assistant.AssistantScreen
import com.igorgoulart.smartpos.ui.assistant.AssistantUiState
import com.igorgoulart.smartpos.ui.assistant.ChatMessage
import com.igorgoulart.smartpos.ui.home.*
import com.igorgoulart.smartpos.ui.sales.*
import com.igorgoulart.smartpos.ui.theme.SmartPOSTheme
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Configuration contexts keep the terminal language, account and backend untouched. */
@RunWith(Parameterized::class)
class LocalizationTest(private val language: String) {
    @get:Rule val compose = createComposeRule()
    private val models = ViewModelStore()
    private val unit = StoreUnit("synthetic-unit", "Loja Centro", "CTR", true)
    private val profile = UserProfile("synthetic-user", "Ana Martins", "ana@example.com", true)
    private val english get() = language == "en-US"
    private fun label(en: String, es: String) = if (english) en else es
    private fun context(tag: String = language): Context {
        val base = ApplicationProvider.getApplicationContext<Context>()
        return base.createConfigurationContext(Configuration(base.resources.configuration).apply {
            setLocales(LocaleList.forLanguageTags(tag))
        })
    }

    @Composable private fun Localized(tag: String = language, content: @Composable () -> Unit) {
        val localized = remember(tag) { context(tag) }
        CompositionLocalProvider(
            LocalContext provides localized,
            LocalConfiguration provides localized.resources.configuration,
            LocalResources provides localized.resources
        ) { SmartPOSTheme { Box(Modifier.size(360.dp, 640.dp)) { content() } } }
    }

    private inline fun <reified T> unusedSource(): T = Proxy.newProxyInstance(
        T::class.java.classLoader, arrayOf(T::class.java)
    ) { _, method, _ -> throw AssertionError("Unexpected data operation: ${method.name}") } as T

    private fun <T : ViewModel> keep(model: T): T = model.also { models.put(model.javaClass.name, model) }
    private fun commerce() = keep(CommerceViewModel(unusedSource<ProductDataSource>(), MutableStateFlow(null)))
    private fun sales() = keep(SalesViewModel(unusedSource<SalesDataSource>(), MutableStateFlow(null), SavedStateHandle()))

    @After fun clearModels() { compose.runOnIdle { models.clear() } }

    @Test fun loginAndRetainedFeedbackFollowLocaleChanges() {
        val message = UiText(R.string.email_invalid)
        var tag by mutableStateOf("pt-BR")
        compose.setContent {
            Localized(tag) { SmartPosScreen(AuthUiState(initializing = false, error = message), null, {}, {}, {}, {}) }
        }
        compose.onNodeWithText("Digite um e-mail válido.").assertIsDisplayed()
        compose.runOnIdle { tag = language }
        compose.onNodeWithText(label("Sign in to get started", "Inicia sesión para comenzar")).assertIsDisplayed()
        compose.onNodeWithText(label("Enter a valid email address.", "Introduce un correo electrónico válido.")).assertIsDisplayed()
        compose.onNodeWithContentDescription(label("Show password", "Mostrar contraseña")).assertIsDisplayed()
        compose.onNodeWithText(label("Sign in", "Iniciar sesión")).assertIsDisplayed()
    }

    @Test fun homeAndLocationSelectorTranslateWithoutChangingBackendNames() {
        val state = HomeUiState(loading = false, profile = profile, units = listOf(unit, unit.copy(id = "second", name = "Loja Norte")), selectedUnitId = unit.id)
        compose.setContent { Localized { HomeScreen(state, AuthUiState(initializing = false), {}, {}, {}) } }
        openLocalizedSettings()
        compose.onNodeWithText(label("Hello, Ana", "Hola, Ana")).assertIsDisplayed()
        compose.onNodeWithText("Loja Centro").assertIsDisplayed()
        compose.onNodeWithContentDescription(label("Switch location", "Cambiar de establecimiento")).performClick()
        compose.onNodeWithText(label("Choose where to operate", "Elige dónde quieres operar")).assertIsDisplayed()
        compose.onNodeWithText(label("Confirm location", "Confirmar establecimiento")).assertIsDisplayed()
        compose.onNodeWithText("Loja Norte").assertIsDisplayed()
    }

    @Test fun accountDetailsTranslateWithoutChangingBackendProfile() {
        val state = HomeUiState(loading = false, profile = profile, units = listOf(unit), selectedUnitId = unit.id)
        compose.setContent { Localized { HomeScreen(state, AuthUiState(initializing = false), {}, {}, {}) } }
        openLocalizedSettings()
        compose.onNodeWithText(label("My account", "Mi cuenta")).performClick()
        compose.onNode(hasText(label("My account", "Mi cuenta")) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNode(hasText(profile.email) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText(profile.name).assertIsDisplayed()
    }

    private fun openLocalizedSettings() {
        compose.onNodeWithContentDescription(label("Open menu", "Abrir menú")).performClick()
        compose.onNodeWithText(label("Settings", "Configuración")).performClick()
    }

    @Test fun productCountsFormsAndDraftActionsAreLocalized() {
        lateinit var model: CommerceViewModel
        var page by mutableStateOf(CommercePage.PRODUCTS)
        var draft by mutableStateOf(SaleDraft())
        compose.runOnIdle { model = commerce() }
        compose.setContent { Localized { CommerceRoot(CommerceUiState(page = page, unit = unit, draft = draft), model, onCheckout = {}) {} } }
        compose.onNodeWithText(label("Products", "Productos")).assertIsDisplayed()
        compose.onNodeWithText(label("0 products", "0 productos")).assertIsDisplayed()
        compose.runOnIdle { page = CommercePage.CREATE_PRODUCT }
        compose.onNodeWithText(label("Product name *", "Nombre del producto *")).assertIsDisplayed()
        compose.onNodeWithText(label("Save product", "Guardar producto")).assertIsDisplayed()
        compose.runOnIdle { page = CommercePage.DRAFT }
        compose.onNodeWithText(label("Add products", "Añadir productos")).assertIsDisplayed()
        compose.onNodeWithText(label("Select at least one product.", "Selecciona al menos un producto.")).assertIsDisplayed()
        compose.onNodeWithText(label("Continue", "Continuar")).assertIsNotEnabled()
        val product = SaleProduct(UnitProductDto("assignment", unit.id, ProductDto("coffee", "Café da loja", "CAFE", true), BigDecimal("19.90"), true), BigDecimal.TEN)
        compose.runOnIdle { draft = SaleDraft(listOf(DraftLine(product, 2))) }
        compose.onNodeWithText("Café da loja").assertIsDisplayed()
        compose.onNodeWithText(label("2 items", "2 artículos")).assertIsDisplayed()
        compose.onNodeWithText(label("Edit products", "Editar productos")).assertIsDisplayed()
        compose.onNodeWithText(label("Continue", "Continuar")).assertIsEnabled()
        compose.onNodeWithContentDescription(label("Clear draft", "Borrar borrador")).performClick()
        compose.onNodeWithText(label("The selected products will be removed.", "Se eliminarán los productos seleccionados.")).assertIsDisplayed()
        compose.onNodeWithText(label("Keep draft", "Conservar borrador")).performClick()
        compose.onNodeWithText("Café da loja").assertIsDisplayed()
    }

    @Test fun paymentInstructionsStatusAndErrorsAreTranslated() {
        lateinit var model: SalesViewModel
        val amount = BigDecimal("19.90")
        val summary = SaleSummaryDto("sale-id", unit.id, profile.id, "PENDING", amount, BigDecimal.ZERO, amount, "2026-12-16T12:00:00Z", "2026-12-16T12:00:00Z")
        val method = PaymentMethodDto("pix", "PIX", "Pix da loja", true)
        compose.runOnIdle { model = sales() }
        compose.setContent {
            Localized { SalesRoot(SalesUiState(page = SalesPage.PAYMENT, unit = unit, sale = SaleDto(summary, emptyList(), emptyList()), selectedMethod = method, error = UiText(R.string.insufficient_stock)), model, {}) }
        }
        compose.onNodeWithText("Pix da loja").assertIsDisplayed()
        compose.onNodeWithText(label("Confirm the Pix transfer has reached the account before recording payment.", "Confirma la recepción del Pix en la cuenta antes de registrar el pago.")).assertIsDisplayed()
        compose.onNodeWithText(label("Insufficient stock to complete this sale. Check the available quantities.", "Existencias insuficientes para completar esta venta. Revisa las cantidades disponibles.")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(label("Record payment", "Registrar pago")).assertIsDisplayed()
    }

    @Test fun assistantLabelsAndRetainedFeedbackAreLocalized() {
        var transcript by mutableStateOf(false)
        compose.setContent {
            Localized {
                val state = AssistantUiState(
                    open = true, unit = unit,
                    messages = if (transcript) listOf(ChatMessage("Estoque?", true), ChatMessage("Há 2 produtos.", false)) else emptyList(),
                    error = if (transcript) UiText(R.string.assistant_uncertain_outcome) else null
                )
                AssistantScreen(state, {}, {}, {}, {})
            }
        }
        compose.onNodeWithText(label("Hello! How can I help?", "¡Hola! ¿Cómo puedo ayudar?")).assertIsDisplayed()
        compose.onNodeWithText(label("Check inventory", "Consultar inventario")).assertDoesNotExist()
        compose.onNodeWithText("Loja Centro").assertIsDisplayed()
        compose.runOnIdle { transcript = true }
        compose.onNodeWithText("Estoque?").assertIsDisplayed()
        compose.onNodeWithText("Há 2 produtos.").assertIsDisplayed()
        compose.onNodeWithText(label(
            "The outcome could not be confirmed. Check inventory before requesting another movement.",
            "No se pudo confirmar el resultado. Consulta el inventario antes de solicitar otro movimiento."
        )).assertIsDisplayed()
    }

    @Test fun resourcesFallbackPluralsAndReceiptsPreserveBusinessData() {
        val resources = context().resources
        assertEquals(label("1 item", "1 artículo"), resources.getQuantityString(R.plurals.items_count, 1, 1))
        assertEquals(label("2 items", "2 artículos"), resources.getQuantityString(R.plurals.items_count, 2, 2))
        assertEquals("Entrar", context("fr-FR").getString(R.string.sign_in))
        assertEquals("Sign in", context("en-GB").getString(R.string.sign_in))
        assertEquals("Iniciar sesión", context("es-MX").getString(R.string.sign_in))
        assertEquals("Entrar", context("pt-BR,en-US").getString(R.string.sign_in))
        assertEquals("Sign in", context("fr-FR,en-US").getString(R.string.sign_in))
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val declared = android.app.LocaleConfig(context()).supportedLocales
            assertNotNull(declared)
            assertEquals(setOf("pt-BR", "en", "es"), (0 until declared!!.size()).map { declared[it].toLanguageTag() }.toSet())
        }
        val amount = BigDecimal("19.90")
        val summary = SaleSummaryDto("sale-id", unit.id, profile.id, "COMPLETED", amount, BigDecimal.ZERO, amount, "2026-12-16T12:00:00Z", "2026-12-16T12:00:00Z")
        val item = SaleItemDto("line-id", "product-id", "assignment-id", "Café da loja", "CAFE-001", BigDecimal.ONE, amount, BigDecimal.ZERO, amount)
        val payment = SalePaymentDto("payment-id", "cash", amount, BigDecimal("20"), BigDecimal("0.10"), summary.createdAt)
        val lines = receiptLines(resources, SaleDto(summary, listOf(item), listOf(payment)), unit.name, listOf(PaymentMethodDto("cash", "CASH", "Dinheiro da loja", true)))
        assertTrue(lines.contains(label("SmartPOS · Non-fiscal sales receipt", "SmartPOS · Comprobante de venta no fiscal")))
        assertTrue(lines.contains(label("Status: Completed", "Estado: Completada")))
        assertTrue(lines.contains("Café da loja (CAFE-001)"))
        assertTrue(lines.contains("Loja Centro"))
        assertTrue(lines.any { it.startsWith(label("Change:", "Cambio:")) })
        val total = lines.single { it.startsWith("Total:") }
        assertTrue(total, total.contains("R$") || total.contains("BRL"))
        assertTrue(total, total.contains(if (english) "19.90" else "19,90"))
    }

    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}")
        fun languages() = listOf(arrayOf("en-US"), arrayOf("es-ES"))
    }
}
