package com.igorgoulart.smartpos.data.products

import com.igorgoulart.smartpos.TestNetwork
import com.igorgoulart.smartpos.data.remote.ApiException
import java.io.IOException
import java.math.BigDecimal
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.runBlocking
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
import org.junit.Test

class ProductRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: ProductRepository
    private val requests = ConcurrentLinkedQueue<RecordedRequest>()
    private val first = assignment("first", "9999999999.99")
    private val second = assignment("second", "0.10")

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        repository = ProductRepository(TestNetwork.productsApi(server.url("/").toString()))
    }
    @After fun tearDown() { server.shutdown() }

    @Test fun `loads every page from current unit and preserves decimal money`() = runBlocking<Unit> {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests.add(request)
                return when (request.path) {
                    "/api/v1/units/unit/products?page=0&size=100" -> json(ProductPage(listOf(first), 0, 2, 2))
                    "/api/v1/units/unit/products?page=1&size=100" -> json(ProductPage(listOf(second), 1, 2, 2))
                    "/api/v1/units/unit/products/first/stock" -> json(StockDto(first.id, BigDecimal("2.125")))
                    "/api/v1/units/unit/products/second/stock" -> json(StockDto(second.id, BigDecimal("4.000")))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val result = repository.products("unit")
        assertEquals(2, result.size)
        assertEquals(999_999_999_999L, result[0].priceCents)
        assertEquals(10L, result[1].priceCents)
        assertEquals(BigDecimal("2.125"), result[0].stock)
        assertTrue(requests.all { it.method == "GET" })
    }

    @Test fun `ignores inactive catalog records and assignments`() = runBlocking<Unit> {
        val inactiveCatalog = first.copy(product = first.product.copy(active = false))
        server.enqueue(json(ProductPage(listOf(inactiveCatalog, second.copy(active = false)), 0, 1, 2)))
        assertTrue(repository.products("unit").isEmpty())
        assertEquals(1, server.requestCount)
    }

    @Test fun `failed stock is unknown rather than invented availability`() = runBlocking<Unit> {
        server.enqueue(json(ProductPage(listOf(first), 0, 1, 1)))
        server.enqueue(MockResponse().setResponseCode(503))
        assertNull(repository.products("unit").single().stock)
    }

    @Test fun `rejects products belonging to another unit`() {
        server.enqueue(json(ProductPage(listOf(first.copy(unitId = "other")), 0, 1, 1)))
        assertThrows(IOException::class.java) { runBlocking { repository.products("unit") } }
    }

    @Test fun `create assign and initial entry use API payloads and exact numeric decimals`() = runBlocking<Unit> {
        server.enqueue(json(first.product))
        server.enqueue(json(first))
        server.enqueue(MockResponse().setResponseCode(201).setBody("{}"))
        repository.create(ProductRequest("Café", "CAFE", null, "Descrição", true))
        repository.assign("unit", "first", BigDecimal("9999999999.99"))
        repository.stockEntry("unit", "first", BigDecimal("10.125"), "referencia-unica")
        val create = server.takeRequest()
        assertEquals("/api/v1/products", create.path)
        val assign = server.takeRequest()
        val body = Json.parseToJsonElement(assign.body.readUtf8()).jsonObject
        assertEquals("9999999999.99", body.getValue("price").jsonPrimitive.content)
        assertFalse(body.getValue("price").jsonPrimitive.isString)
        val entry = server.takeRequest()
        val payload = Json.parseToJsonElement(entry.body.readUtf8()).jsonObject
        assertEquals("/api/v1/units/unit/products/first/stock/movements", entry.path)
        assertEquals("ENTRY", payload.getValue("type").jsonPrimitive.content)
        assertEquals("10.125", payload.getValue("quantity").jsonPrimitive.content)
        assertEquals("referencia-unica", payload.getValue("reason").jsonPrimitive.content)
    }

    @Test fun `admin restriction propagates and never writes on catalog load`() {
        server.enqueue(MockResponse().setResponseCode(403))
        val error = assertThrows(ApiException::class.java) { runBlocking { repository.products("unit") } }
        assertEquals(403, error.status)
        assertEquals("GET", server.takeRequest().method)
        assertEquals(1, server.requestCount)
    }

    @Test fun `initial entry reconciliation searches history without posting again`() = runBlocking<Unit> {
        server.enqueue(json(ProductPage(listOf(StockMovementDto("other", BigDecimal.TEN, "ENTRY")), 0, 2, 2)))
        server.enqueue(json(ProductPage(listOf(StockMovementDto("unique", BigDecimal("10.000"), "ENTRY")), 1, 2, 2)))
        assertTrue(repository.entryRecorded("unit", "first", BigDecimal.TEN, "unique"))
        assertEquals("GET", server.takeRequest().method)
        assertEquals("GET", server.takeRequest().method)
    }

    private inline fun <reified T> json(body: T): MockResponse = MockResponse().setHeader("Content-Type", "application/json").setBody(Json.encodeToString(body))
    private fun assignment(id: String, price: String) = UnitProductDto("assignment-$id", "unit", ProductDto(id, "Café $id", "SKU-$id", true), BigDecimal(price), true)
}
