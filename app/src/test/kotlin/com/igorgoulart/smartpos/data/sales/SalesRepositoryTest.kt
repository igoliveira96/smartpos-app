package com.igorgoulart.smartpos.data.sales

import com.igorgoulart.smartpos.TestNetwork
import com.igorgoulart.smartpos.data.products.ProductPage
import com.igorgoulart.smartpos.data.remote.ApiException
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class SalesRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var source: SalesRepository
    private val json = Json { encodeDefaults = true }
    private val header = SaleSummaryDto("sale", "unit", "owner", "PENDING", BigDecimal("21.37"), BigDecimal.ZERO, BigDecimal("21.37"), "2026-12-15T10:00:00Z", "2026-12-15T10:00:00Z")
    private val sale = SaleDto(header, listOf(SaleItemDto("item", "product", "assignment", "Café", "CAFE", BigDecimal("1.250"), BigDecimal("17.10"), BigDecimal.ZERO, BigDecimal("21.37"))), emptyList())

    @Before fun setUp() { server = MockWebServer().apply { start() }; source = SalesRepository(TestNetwork.salesApi(server.url("/").toString())) }
    @After fun tearDown() { server.shutdown() }

    @Test fun `methods traverse all pages preserving configured ids and inactive history`() = runBlocking<Unit> {
        val pix = PaymentMethodDto("configured-pix", "PIX", "Pix", true)
        val cash = PaymentMethodDto("configured-cash", "CASH", "Dinheiro", false)
        server.enqueue(response(ProductPage(listOf(pix), 0, 2, 2)))
        server.enqueue(response(ProductPage(listOf(cash), 1, 2, 2)))
        assertEquals(listOf(pix, cash), source.methods())
        assertEquals("/api/v1/payment-methods?page=0&size=100", server.takeRequest().path)
        assertEquals("/api/v1/payment-methods?page=1&size=100", server.takeRequest().path)
    }

    @Test fun `create sends only catalog ids quantities discounts and stable key`() = runBlocking<Unit> {
        server.enqueue(response(sale).setResponseCode(201))
        val request = CreateSaleRequest("stable-key", listOf(CreateSaleItemRequest("product", BigDecimal("1.250"))), BigDecimal("0.10"))
        assertEquals(sale, source.create("unit", request))
        val recorded = server.takeRequest()
        assertEquals("/api/v1/units/unit/sales", recorded.path)
        assertEquals("POST", recorded.method)
        val body = Json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals("stable-key", body.getValue("idempotencyKey").jsonPrimitive.content)
        assertEquals("0.10", body.getValue("discount").jsonPrimitive.content)
        assertFalse(body.getValue("discount").jsonPrimitive.isString)
        assertFalse(body.containsKey("total"))
        assertFalse(body.containsKey("price"))
    }

    @Test fun `complete cash preserves exact server amount and tendered amount as numbers`() = runBlocking<Unit> {
        server.enqueue(response(sale.copy(sale = header.copy(status = "COMPLETED"))))
        source.complete("unit", "sale", CompleteSaleRequest(listOf(SalePaymentRequest("configured-cash", BigDecimal("21.37"), BigDecimal("50.00")))))
        val recorded = server.takeRequest()
        assertEquals("/api/v1/units/unit/sales/sale/complete", recorded.path)
        assertEquals("{\"payments\":[{\"paymentMethodId\":\"configured-cash\",\"amount\":21.37,\"receivedAmount\":50.00}]}", recorded.body.readUtf8())
    }

    @Test fun `reversals use dedicated endpoints and supplied reasons`() = runBlocking<Unit> {
        server.enqueue(response(sale.copy(sale = header.copy(status = "CANCELED"))))
        server.enqueue(response(sale.copy(sale = header.copy(status = "REFUNDED"))))
        source.cancel("unit", "sale", "Cliente desistiu")
        source.refund("unit", "sale", "Devolução integral")
        val cancel = server.takeRequest(); val refund = server.takeRequest()
        assertEquals("/api/v1/units/unit/sales/sale/cancel", cancel.path)
        assertEquals("/api/v1/units/unit/sales/sale/refund", refund.path)
        assertEquals("Devolução integral", Json.parseToJsonElement(refund.body.readUtf8()).jsonObject.getValue("reason").jsonPrimitive.content)
    }

    @Test fun `detail and history remain scoped to requested unit`() = runBlocking<Unit> {
        server.enqueue(response(sale))
        server.enqueue(response(ProductPage(listOf(header), 2, 3, 41)))
        assertEquals(sale, source.get("unit", "sale"))
        assertEquals(2, source.list("unit", 2).page)
        assertEquals("GET", server.takeRequest().method)
        assertEquals("/api/v1/units/unit/sales?page=2&size=20", server.takeRequest().path)
    }

    @Test fun `mismatched sale and unit responses are rejected`() {
        server.enqueue(response(sale.copy(sale = header.copy(unitId = "other"))))
        assertThrows(IOException::class.java) { runBlocking { source.get("unit", "sale") } }
        server.enqueue(response(sale.copy(sale = header.copy(id = "other"))))
        assertThrows(IOException::class.java) { runBlocking { source.get("unit", "sale") } }
    }

    @Test fun `inventory conflict exposes API problem code without automatic retry`() {
        server.enqueue(MockResponse().setResponseCode(409).setBody("{\"code\":\"INSUFFICIENT_STOCK\",\"detail\":\"Not enough inventory\"}"))
        val error = assertThrows(ApiException::class.java) { runBlocking { source.complete("unit", "sale", CompleteSaleRequest(emptyList())) } }
        assertEquals(409, error.status)
        assertEquals("INSUFFICIENT_STOCK", error.code)
        assertEquals(1, server.requestCount)
    }

    private inline fun <reified T> response(body: T) = MockResponse().setHeader("Content-Type", "application/json").setBody(json.encodeToString(body))
}
