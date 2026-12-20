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
import com.igorgoulart.smartpos.data.sales.*
import com.igorgoulart.smartpos.di.ApiBaseUrl
import com.igorgoulart.smartpos.di.EndpointModule
import com.igorgoulart.smartpos.di.StorageModule
import dagger.hilt.android.testing.*
import java.io.File
import java.math.BigDecimal
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
@UninstallModules(EndpointModule::class, StorageModule::class)
class SalesFlowJourneyTest {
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
        override fun read(userId: String): String? = "unit"
        override fun write(userId: String, unitId: String?) { }
    }
    private lateinit var server: MockWebServer
    private var scenario: ActivityScenario<MainActivity>? = null
    private val requests = ConcurrentLinkedQueue<RecordedRequest>()
    private val sales = ConcurrentHashMap<String, SaleDto>()
    private val methods = listOf(PaymentMethodDto("cash", "CASH", "Dinheiro", true), PaymentMethodDto("pix", "PIX", "Pix", true), PaymentMethodDto("credit", "CREDIT_CARD", "Crédito", true), PaymentMethodDto("debit", "DEBIT_CARD", "Débito", true), PaymentMethodDto("inactive", "OTHER", "Inativo", false))
    private val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    @Volatile private var loseCompletion = false

    @Before fun setUp() {
        sales["pending-sale"] = sale("pending-sale", BigDecimal("19.90"))
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests += request
                    val path = request.path.orEmpty().substringBefore('?')
                    val prefix = "/api/v1/units/unit/sales"
                    return when {
                        path == "/api/v1/auth/login" -> response(TokenPair("access", "Bearer", 900, "refresh", "2035-01-01T00:00:00Z"))
                        path == "/api/v1/me" -> response(UserProfile("owner", "Ana Martins", "ana@example.com", true))
                        path == "/api/v1/me/units" -> response(UserUnits("owner", listOf(StoreUnit("unit", "Loja Centro", "CTR", true))))
                        path == "/api/v1/units/unit/products" -> response(ProductPage(listOf(UnitProductDto("assignment", "unit", ProductDto("coffee", "Café especial", "CAFE", true), BigDecimal("19.90"), true)), 0, 1, 1))
                        path == "/api/v1/units/unit/products/coffee/stock" -> response(StockDto("assignment", BigDecimal.TEN))
                        path == "/api/v1/payment-methods" -> response(ProductPage(methods, 0, 1, methods.size.toLong()))
                        path == prefix && request.method == "POST" -> {
                            val body = codec.decodeFromString<CreateSaleRequest>(request.body.clone().readUtf8())
                            val created = sale("new-sale", BigDecimal("39.80") - body.discount)
                            sales["new-sale"] = created
                            response(created).setResponseCode(201)
                        }
                        path == prefix -> response(ProductPage(sales.values.map { it.sale }.sortedBy { it.id }, 0, 1, sales.size.toLong()))
                        path.startsWith("$prefix/") -> {
                            val suffix = path.removePrefix("$prefix/")
                            val id = suffix.substringBefore('/')
                            val saved = sales[id] ?: return MockResponse().setResponseCode(404)
                            when {
                                suffix.endsWith("/complete") -> {
                                    val body = codec.decodeFromString<CompleteSaleRequest>(request.body.clone().readUtf8())
                                    val recorded = saved.copy(sale = saved.sale.copy(status = "COMPLETED"), payments = body.payments.map { SalePaymentDto("payment", it.paymentMethodId, it.amount, it.receivedAmount, it.receivedAmount?.subtract(it.amount), "2026-12-15T12:00:00Z") })
                                    sales[id] = recorded
                                    if (loseCompletion) { loseCompletion = false; MockResponse().setResponseCode(503) } else response(recorded)
                                }
                                suffix.endsWith("/cancel") || suffix.endsWith("/refund") -> {
                                    val reason = codec.decodeFromString<ReverseSaleRequest>(request.body.clone().readUtf8()).reason
                                    val recorded = saved.copy(sale = saved.sale.copy(status = if (suffix.endsWith("/refund")) "REFUNDED" else "CANCELED", cancellationReason = reason))
                                    sales[id] = recorded
                                    response(recorded)
                                }
                                else -> response(saved)
                            }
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
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 2 }
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("ana@example.com")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("test-password")
        compose.onNodeWithText("Entrar").performScrollTo().performClick()
        waitFor("Café especial")
    }

    @After fun tearDown() { scenario?.close(); server.shutdown() }

    @Test fun checkoutCashWithDiscountReceiptHistoryRefundAndCancellation() {
        screenshot("home-before-selection.png")
        waitFor("Café especial")
        compose.onNodeWithContentDescription("Adicionar Café especial").performClick()
        compose.onNodeWithContentDescription("Adicionar Café especial").performClick()
        compose.onNodeWithText("Continuar").assertIsEnabled().performClick()
        waitFor("Revisar venda")
        compose.onNodeWithContentDescription("Voltar").performClick()
        waitFor("Café especial")
        compose.onNodeWithTag("home-sale-total").assertTextContains("39,80", substring = true)
        compose.onNodeWithText("Continuar").assertIsEnabled().performClick()
        waitFor("Revisar venda")
        compose.onNodeWithTag("sale-discount").performScrollTo().performTextReplacement("1,80")
        Espresso.closeSoftKeyboard()
        screenshot("sale-review.png")
        compose.onNodeWithText("Criar venda e ir para pagamento").performClick()
        waitFor("Escolha a forma de pagamento")
        screenshot("sale-methods.png")
        compose.onNodeWithText("Inativo").assertDoesNotExist()
        compose.onNodeWithText("Dinheiro").performScrollTo().performClick()
        compose.onNodeWithTag("cash-received").performScrollTo().performTextInput("50,00")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("R$ 12,00").assertIsDisplayed()
        screenshot("sale-cash.png")
        compose.onNodeWithText("Registrar pagamento").performClick()
        waitFor("Venda concluída")
        compose.onNodeWithText("Pagamento registrado").assertIsDisplayed()
        screenshot("sale-completed.png")
        scenario?.recreate()
        compose.onNodeWithText("Imprimir comprovante").assertIsDisplayed()
        compose.onNodeWithText("Nova venda").performClick()
        compose.onNodeWithTag("home-sale-total").assertTextContains("0,00", substring = true)
        openHistory()
        waitFor("Venda #new-sale")
        screenshot("sale-history.png")
        compose.onNodeWithText("Venda #new-sale").performClick()
        waitFor("Resumo da venda")
        compose.onNodeWithText("Registrar estorno").performScrollTo().performClick()
        compose.onNodeWithTag("reversal-reason").performTextInput("Devolução integral")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Confirmar").performClick()
        waitFor("Estornada")
        compose.onNodeWithText("Histórico de vendas").performClick()
        waitFor("Venda #pending-")
        compose.onNodeWithText("Venda #pending-").performClick()
        waitFor("Resumo da venda")
        compose.onNodeWithText("Cancelar venda").performScrollTo().performClick()
        compose.onNodeWithTag("reversal-reason").performTextInput("Cliente desistiu")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Confirmar").performClick()
        waitFor("Cancelada")
        val posts = requests.filter { it.method == "POST" && it.path != "/api/v1/auth/login" }
        assertEquals(4, posts.size)
        val creation = codec.decodeFromString<CreateSaleRequest>(posts.first().body.clone().readUtf8())
        assertEquals(BigDecimal("1.80"), creation.discount)
        assertEquals("coffee", creation.items.single().productId)
        assertEquals(BigDecimal("2"), creation.items.single().quantity)
        assertTrue(creation.idempotencyKey.isNotBlank())
        val completion = codec.decodeFromString<CompleteSaleRequest>(posts.first { it.path?.endsWith("/complete") == true }.body.clone().readUtf8())
        assertEquals(BigDecimal("38.00"), completion.payments.single().amount)
        assertEquals(BigDecimal("50.00"), completion.payments.single().receivedAmount)
        assertTrue(requests.filter { it.path?.contains("/sales") == true }.all { it.getHeader("Authorization") == "Bearer access" })
        assertTrue(requests.none { it.path?.contains("/stock/movements") == true })
    }

    @Test fun resumesPendingSaleCardInstructionsAndReconcilesLostPixCompletion() {
        openHistory()
        waitFor("Venda #pending-")
        compose.onNodeWithText("Venda #pending-").performClick()
        waitFor("Resumo da venda")
        compose.onNodeWithText("Continuar pagamento").performScrollTo().performClick()
        waitFor("Escolha a forma de pagamento")
        compose.onNodeWithText("Crédito").performScrollTo().performClick()
        compose.onNodeWithText("Registrar pagamento").assertIsNotEnabled()
        screenshot("sale-credit.png")
        compose.onNodeWithText("Escolher outra forma").performClick()
        compose.onNodeWithText("Débito").performScrollTo().performClick()
        screenshot("sale-debit.png")
        compose.onNodeWithText("Escolher outra forma").performClick()
        compose.onNodeWithText("Pix").performScrollTo().performClick()
        compose.onNodeWithText("Registrar pagamento").assertIsNotEnabled()
        screenshot("sale-pix.png")
        compose.onNodeWithTag("payment-confirmed").performScrollTo().performClick()
        loseCompletion = true
        compose.onNodeWithText("Registrar pagamento").performClick()
        waitFor("Resultado não confirmado")
        screenshot("sale-failure.png")
        compose.onNodeWithText("Verificar e tentar novamente").performClick()
        waitFor("Venda concluída")
        assertEquals(1, requests.count { it.method == "POST" && it.path?.endsWith("/complete") == true })
        assertTrue(requests.any { it.method == "GET" && it.path?.endsWith("/sales/pending-sale") == true })
        assertTrue(requests.none { it.method == "POST" && it.path == "/api/v1/units/unit/sales" })
    }

    private fun openHistory() {
        compose.onNodeWithContentDescription("Abrir menu").performClick()
        compose.onNodeWithText("Histórico de vendas").performClick()
    }

    private fun waitFor(text: String) {
        try { compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() } }
        catch (e: ComposeTimeoutException) {
            screenshot("sale-journey-failure.png")
            throw AssertionError("Missing $text\n${compose.onRoot().printToString()}\n${requests.map { it.method + " " + it.path }}", e)
        }
    }
    private fun screenshot(name: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.cacheDir, name).outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun sale(id: String, total: BigDecimal) = SaleDto(SaleSummaryDto(id, "unit", "owner", "PENDING", if (id == "new-sale") BigDecimal("39.80") else total, if (id == "new-sale") BigDecimal("1.80") else BigDecimal.ZERO, total, "2026-12-15T12:00:00Z", "2026-12-15T12:00:00Z"), listOf(SaleItemDto("item", "coffee", "assignment", "Café especial", "CAFE", if (id == "new-sale") BigDecimal("2.000") else BigDecimal.ONE, BigDecimal("19.90"), BigDecimal.ZERO, if (id == "new-sale") BigDecimal("39.80") else total)), emptyList())
    private inline fun <reified T> response(body: T) = MockResponse().setHeader("Content-Type", "application/json").setBody(codec.encodeToString(body))
}
