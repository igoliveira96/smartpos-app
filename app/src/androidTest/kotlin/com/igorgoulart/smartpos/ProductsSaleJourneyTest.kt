package com.igorgoulart.smartpos

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import com.igorgoulart.smartpos.data.*
import com.igorgoulart.smartpos.data.products.*
import com.igorgoulart.smartpos.data.assistant.AssistantRequest
import com.igorgoulart.smartpos.data.assistant.AssistantResponse
import com.igorgoulart.smartpos.di.ApiBaseUrl
import com.igorgoulart.smartpos.di.EndpointModule
import com.igorgoulart.smartpos.di.StorageModule
import dagger.hilt.android.testing.*
import java.io.File
import java.math.BigDecimal
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
@UninstallModules(EndpointModule::class, StorageModule::class)
class ProductsSaleJourneyTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()
    @BindValue @ApiBaseUrl @JvmField var baseUrl = "http://127.0.0.1/"
    @BindValue @JvmField val sessions: SessionStore = object : SessionStore {
        private var saved: Session? = null
        override fun read(): Session? = saved
        override fun write(session: Session) { saved = session }
        override fun clear() { saved = null }
    }
    @BindValue @JvmField val units: UnitSelectionStore = object : UnitSelectionStore {
        private var value: String? = null
        override fun read(userId: String): String? = value
        override fun write(userId: String, unitId: String?) { value = unitId }
    }
    private lateinit var server: MockWebServer
    private var scenario: ActivityScenario<MainActivity>? = null
    private val requests = ConcurrentLinkedQueue<RecordedRequest>()
    private val profile = UserProfile("user", "Ana Martins", "ana@example.com", true)
    private val storeUnits = listOf(StoreUnit("unit-1", "Loja Centro", "CTR", true), StoreUnit("unit-2", "Loja Norte", "NRT", true))
    private val coffee = ProductDto("coffee", "Café especial", "CAFE", true)
    private val chocolate = ProductDto("chocolate", "Chocolate", "CHOC", true)
    private val otherProducts = listOf(
        "Água mineral" to "3.50",
        "Suco de laranja" to "8.00",
        "Biscoito" to "5.90",
        "Pão de queijo" to "6.00",
        "Refrigerante" to "7.00",
        "Sanduíche" to "14.90"
    ).mapIndexed { index, (name, price) ->
        assignment(ProductDto("product-$index", name, "SKU-$index", true), price)
    }
    @Volatile private var assigned = false
    @Volatile private var initialStock = BigDecimal.ZERO
    @Volatile private var coffeeStock = BigDecimal("2.000")

    @Before fun setUp() {
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests.add(request)
                    val path = request.path?.substringBefore('?')
                    return when {
                        path == "/api/v1/auth/login" -> json(TokenPair("access", "Bearer", 900, "refresh", "2035-01-01T00:00:00Z"))
                        path == "/api/v1/me" -> json(profile)
                        path == "/api/v1/me/units" -> json(UserUnits(profile.id, storeUnits))
                        path == "/api/v1/products" && request.method == "POST" -> json(chocolate).setResponseCode(201)
                        path == "/api/v1/units/unit-1/products" && request.method == "POST" -> {
                            assigned = true
                            json(assignment(chocolate, "12.50")).setResponseCode(201)
                        }
                        path == "/api/v1/units/unit-1/products" -> {
                            val products = buildList {
                                add(assignment(coffee, "19.90"))
                                if (assigned) add(assignment(chocolate, "12.50"))
                                addAll(otherProducts)
                            }
                            json(ProductPage(products, 0, 1, products.size.toLong()))
                        }
                        path == "/api/v1/units/unit-1/assistant/chat" -> {
                            val message = Json.decodeFromString<AssistantRequest>(request.body.clone().readUtf8()).message
                            when {
                                message.contains("Adicione 10") -> {
                                    coffeeStock += BigDecimal.TEN
                                    json(AssistantResponse("Adicionei 10 unidades de Café especial."))
                                }
                                message == "Acesso negado" -> MockResponse().setResponseCode(403)
                                else -> json(AssistantResponse("Café especial: 2 unidades."))
                                    .setBodyDelay(1500, java.util.concurrent.TimeUnit.MILLISECONDS)
                            }
                        }
                        path == "/api/v1/units/unit-2/products" -> json(ProductPage<UnitProductDto>(emptyList(), 0, 0, 0))
                        path == "/api/v1/units/unit-1/products/coffee/stock" -> json(StockDto("a-coffee", coffeeStock))
                        path == "/api/v1/units/unit-1/products/chocolate/stock" -> json(StockDto("a-chocolate", initialStock))
                        path?.startsWith("/api/v1/units/unit-1/products/product-") == true && path.endsWith("/stock") ->
                            json(StockDto("a-${path.substringBeforeLast('/').substringAfterLast('/')}", BigDecimal("10")))
                        path == "/api/v1/units/unit-1/products/chocolate/stock/movements" && request.method == "POST" -> {
                            initialStock = BigDecimal("3.000")
                            MockResponse().setResponseCode(201).setBody("{}")
                        }
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }
            start()
        }
        baseUrl = server.url("/").toString()
        hilt.inject()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After fun tearDown() { scenario?.close(); server.shutdown() }

    @Test fun createsProductAndPreparesDraftWithoutStartingSaleOrReducingStock() {
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 2 }
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(profile.email)
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("test-password")
        compose.onNodeWithText("Entrar").performScrollTo().performClick()
        waitFor(coffee.name)
        compose.onNodeWithText("Olá, Ana").assertDoesNotExist()
        compose.onNodeWithText("Loja Centro").assertDoesNotExist()
        compose.onNodeWithText("Continuar").assertIsNotEnabled()
        compose.onNodeWithText("0 itens").assertIsDisplayed()
        compose.onNodeWithContentDescription("Abrir menu").performClick()
        screenshot("home-drawer-test.png")
        compose.onNodeWithText("Configurações").performClick()
        screenshot("home-settings-test.png")
        waitFor("Olá, Ana")
        compose.onNodeWithText("Gerenciar produtos").performScrollTo().performClick()
        waitFor(coffee.name)
        compose.onNodeWithText("Adicionar produto").performClick()
        field("product-name").performScrollTo().performTextReplacement(chocolate.name)
        field("product-sku").performScrollTo().performTextReplacement(chocolate.sku)
        field("product-price").performScrollTo().performTextReplacement("12,50")
        field("product-stock").performScrollTo().performTextReplacement("3")
        Espresso.closeSoftKeyboard()
        screenshot("product-form-test.png")
        compose.onNodeWithText("Salvar produto").performClick()
        waitFor("Produto cadastrado com sucesso.")
        waitFor(chocolate.name)
        screenshot("products-test.png")
        compose.onNodeWithContentDescription("Voltar").performClick()
        waitFor("Olá, Ana")
        compose.onNodeWithContentDescription("Voltar").performClick()
        waitFor(chocolate.name)
        compose.onNodeWithTag("home-sale-total").assertTextContains("0,00", substring = true)
        compose.onNodeWithText("Continuar").assertIsNotEnabled()
        compose.onNodeWithTag("key-1").assertDoesNotExist()
        compose.onNodeWithTag("draft-amount").assertDoesNotExist()
        screenshot("home-empty-test.png")
        compose.onNodeWithContentDescription("Adicionar ${coffee.name}").performClick()
        compose.onNodeWithContentDescription("Adicionar ${chocolate.name}").performClick()
        compose.onNodeWithContentDescription("Adicionar ${chocolate.name}").performClick()
        compose.onNodeWithTag("home-sale-total").assertTextContains("44,90", substring = true)
        compose.onNodeWithText("3 itens").assertIsDisplayed()
        compose.onNodeWithText("Continuar").assertIsEnabled()
        val search = compose.onNode(hasSetTextAction() and (hasTestTag("home-product-search") or hasAnyAncestor(hasTestTag("home-product-search"))))
        search.performTextReplacement("CHOC")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText(coffee.name).assertDoesNotExist()
        compose.onNodeWithText(chocolate.name).assertIsDisplayed()
        compose.onNodeWithTag("home-sale-total").assertTextContains("44,90", substring = true)
        compose.onNodeWithContentDescription("Limpar").performClick()
        scenario?.recreate()
        waitFor(coffee.name)
        compose.onNodeWithTag("home-sale-total").assertTextContains("44,90", substring = true)
        screenshot("home-selection-test.png")
        compose.onNodeWithContentDescription("Diminuir ${coffee.name}").performClick()
        compose.onNodeWithTag("home-sale-total").assertTextContains("25,00", substring = true)
        repeat(2) { compose.onNodeWithContentDescription("Diminuir ${chocolate.name}").performClick() }
        compose.onNodeWithTag("home-sale-total").assertTextContains("0,00", substring = true)
        compose.onNodeWithText("Continuar").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Adicionar ${chocolate.name}").performClick()
        compose.onNodeWithContentDescription("Abrir menu").performClick()
        compose.onNodeWithText("Configurações").performClick()
        compose.onNodeWithContentDescription("Trocar unidade").performClick()
        compose.onNodeWithText("Loja Norte").performClick()
        compose.onNodeWithText("Confirmar unidade").performClick()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithTag("home-sale-total").assertTextContains("0,00", substring = true)
        compose.onNodeWithText("Continuar").assertIsNotEnabled()
        compose.onNodeWithText(coffee.name).assertDoesNotExist()
        val writes = requests.filter { it.method == "POST" && it.path != "/api/v1/auth/login" }
        assertEquals(3, writes.size)
        assertEquals(setOf("/api/v1/products", "/api/v1/units/unit-1/products", "/api/v1/units/unit-1/products/chocolate/stock/movements"), writes.map { it.path }.toSet())
        val entry = writes.first { it.path?.endsWith("/movements") == true }
        assertEquals("ENTRY", Json.parseToJsonElement(entry.body.readUtf8()).jsonObject.getValue("type").jsonPrimitive.content)
        assertTrue(requests.none { it.path.orEmpty().contains("/sales") || it.path.orEmpty().contains("/payments") })
        assertTrue(requests.filter { it.path?.startsWith("/api/v1/units/") == true }.all { it.getHeader("Authorization") == "Bearer access" })
    }

    @Test fun assistantChatPreservesDraftAndRefreshesStock() {
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 2 }
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(profile.email)
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("test-password")
        compose.onNodeWithText("Entrar").performScrollTo().performClick()
        waitFor(coffee.name)
        compose.onNodeWithContentDescription("Adicionar ${coffee.name}").performClick()
        compose.onNodeWithTag("home-assistant").performClick()
        waitFor("Olá! Como posso ajudar?")
        screenshot("assistant-welcome-test.png")
        compose.onNodeWithText("Consultar estoque").performClick()
        compose.onNodeWithTag("assistant-send").performClick()
        compose.onNodeWithTag("assistant-loading").assertIsDisplayed()
        waitFor("Café especial: 2 unidades.")
        screenshot("assistant-answer-test.png")
        scenario?.recreate()
        waitFor("Café especial: 2 unidades.")
        compose.onNodeWithTag("assistant-input").performTextReplacement(
            "Adicione 10 unidades de Café especial ao estoque por recebimento."
        )
        compose.onNodeWithTag("assistant-send").performClick()
        waitFor("Adicionei 10 unidades de Café especial.")
        compose.onNodeWithTag("assistant-input").performTextReplacement("Acesso negado")
        compose.onNodeWithTag("assistant-send").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("assistant-error").fetchSemanticsNodes().isNotEmpty() }
        Espresso.closeSoftKeyboard()
        compose.onNodeWithTag("assistant-back").performClick()
        waitFor(coffee.name)
        compose.onNodeWithTag("home-sale-total").assertTextContains("19,90", substring = true)
        compose.waitUntil(5_000) { requests.count { it.path == "/api/v1/units/unit-1/products/coffee/stock" } >= 2 }
        compose.onNodeWithTag("home-assistant").performClick()
        waitFor("Adicionei 10 unidades de Café especial.")
        compose.onNodeWithTag("assistant-clear").performClick()
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithText("Adicionei 10 unidades de Café especial.").assertIsDisplayed()
        compose.onNodeWithTag("assistant-clear").performClick()
        compose.onNodeWithTag("assistant-confirm-clear").performClick()
        waitFor("Olá! Como posso ajudar?")
        compose.onNodeWithText("Adicionei 10 unidades de Café especial.").assertDoesNotExist()
        compose.onNodeWithTag("assistant-clear").assertIsNotEnabled()
        val chatRequests = requests.filter { it.path == "/api/v1/units/unit-1/assistant/chat" }
        assertEquals(3, chatRequests.size)
        assertTrue(chatRequests.all { it.getHeader("Authorization") == "Bearer access" })
    }

    private fun field(tag: String): SemanticsNodeInteraction = compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))
    private fun waitFor(text: String) { compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() } }
    private fun screenshot(name: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.cacheDir, name).outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun assignment(product: ProductDto, price: String) = UnitProductDto("a-${product.id}", "unit-1", product, BigDecimal(price), true)
    private inline fun <reified T> json(body: T) = MockResponse().setHeader("Content-Type", "application/json").setBody(Json.encodeToString(body))
}
