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
    @Volatile private var assigned = false
    @Volatile private var initialStock = BigDecimal.ZERO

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
                        path == "/api/v1/units/unit-1/products" -> json(ProductPage(buildList {
                            add(assignment(coffee, "19.90"))
                            if (assigned) add(assignment(chocolate, "12.50"))
                        }, 0, 1, if (assigned) 2 else 1))
                        path == "/api/v1/units/unit-1/products/coffee/stock" -> json(StockDto("a-coffee", BigDecimal("2.000")))
                        path == "/api/v1/units/unit-1/products/chocolate/stock" -> json(StockDto("a-chocolate", initialStock))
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
        waitFor("Olá, Ana")
        compose.onNodeWithText("Produtos").performScrollTo().performClick()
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
        compose.onNodeWithText("Nova venda").performScrollTo().performClick()
        compose.onNodeWithTag("draft-total").assertTextContains("0,00", substring = true)
        compose.onNodeWithText("Continuar").assertIsNotEnabled()
        compose.onNodeWithTag("key-1").assertDoesNotExist()
        compose.onNodeWithTag("draft-amount").assertDoesNotExist()
        compose.onNodeWithText("Adicionar produtos").performClick()
        waitFor(coffee.name)
        compose.onNodeWithContentDescription("Adicionar ${coffee.name}").performClick()
        compose.onNodeWithContentDescription("Adicionar ${chocolate.name}").performClick()
        compose.onNodeWithContentDescription("Adicionar ${chocolate.name}").performClick()
        compose.onNodeWithText("Confirmar seleção").performClick()
        compose.onNodeWithTag("draft-total").assertTextContains("44,90", substring = true)
        compose.onNodeWithText(coffee.name).assertIsDisplayed()
        compose.onNodeWithText(chocolate.name).assertIsDisplayed()
        compose.onNodeWithText("3 itens").assertIsDisplayed()
        compose.onNodeWithText("Continuar").assertIsEnabled()
        screenshot("sale-draft-test.png")
        scenario?.recreate()
        compose.onNodeWithTag("draft-total").assertTextContains("44,90", substring = true)
        compose.onNodeWithText("Editar produtos").performClick()
        waitFor(chocolate.name)
        compose.onNodeWithContentDescription("Diminuir ${chocolate.name}").performClick()
        compose.onNodeWithText("Confirmar seleção").performClick()
        compose.onNodeWithTag("draft-total").assertTextContains("32,40", substring = true)
        compose.onNodeWithContentDescription("Limpar rascunho").performClick()
        compose.onNodeWithText("Limpar rascunho").performClick()
        compose.onNodeWithText("Continuar").assertIsNotEnabled()
        compose.onNodeWithTag("draft-total").assertTextContains("0,00", substring = true)
        compose.onNodeWithText("Adicionar produtos").performClick()
        waitFor(coffee.name)
        compose.onNodeWithContentDescription("Adicionar ${coffee.name}").performClick()
        compose.onNodeWithText("Confirmar seleção").performClick()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithContentDescription("Trocar unidade").performClick()
        compose.onNodeWithText("Loja Norte").performClick()
        compose.onNodeWithText("Confirmar unidade").performClick()
        compose.onNodeWithText("Nova venda").performScrollTo().performClick()
        compose.onNodeWithTag("draft-total").assertTextContains("0,00", substring = true)
        val writes = requests.filter { it.method == "POST" && it.path != "/api/v1/auth/login" }
        assertEquals(3, writes.size)
        assertEquals(setOf("/api/v1/products", "/api/v1/units/unit-1/products", "/api/v1/units/unit-1/products/chocolate/stock/movements"), writes.map { it.path }.toSet())
        val entry = writes.first { it.path?.endsWith("/movements") == true }
        assertEquals("ENTRY", Json.parseToJsonElement(entry.body.readUtf8()).jsonObject.getValue("type").jsonPrimitive.content)
        assertTrue(requests.none { it.path.orEmpty().contains("/sales") || it.path.orEmpty().contains("/payments") })
        assertTrue(requests.filter { it.path?.startsWith("/api/v1/units/") == true }.all { it.getHeader("Authorization") == "Bearer access" })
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
