package com.igorgoulart.smartpos.ui.sales

import com.igorgoulart.smartpos.core.ui.R
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igorgoulart.smartpos.data.Session
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.products.*
import com.igorgoulart.smartpos.data.remote.ApiException
import com.igorgoulart.smartpos.data.sales.*
import com.igorgoulart.smartpos.ui.commerce.*
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SalesViewModelTest {
    private val stores = mutableListOf<ViewModelStore>()
    private val sessions = MutableStateFlow<Session?>(Session("ana@example.com", "a", "r", Long.MAX_VALUE - 30_000, Long.MAX_VALUE))
    private val unit = StoreUnit("unit", "Centro", "CTR", true)
    private val source = FakeSales()
    private val handle = SavedStateHandle()

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { stores.forEach { it.clear() }; Dispatchers.resetMain() }

    @Test fun `review is local and empty or oversized product drafts cannot reach creation`() = runTest {
        val m = model()
        m.review(SaleDraft())
        m.discount("0")
        m.createSale()
        assertTrue(source.creations.isEmpty())
        assertFalse(m.state.value.draftSupported)
        m.review(SaleDraft(List(101) { index -> draft(productId = "product-$index").lines.single() }))
        m.createSale()
        assertTrue(source.creations.isEmpty())
        assertFalse(m.state.value.draftSupported)
        m.review(draft(price = "9999999999.99", quantity = 2))
        m.createSale()
        assertTrue(source.creations.isEmpty())
        assertFalse(m.state.value.draftSupported)
        m.review(draft())
        assertEquals(BigDecimal("19.90"), m.state.value.reviewTotal)
        assertEquals(SalesPage.REVIEW, m.state.value.page)
        assertTrue(source.creations.isEmpty())
    }

    @Test fun `creation retries identical request and key after lost response`() = runTest {
        val m = model()
        m.review(draft())
        m.discount("1,50")
        source.createFailure = IOException("lost")
        m.createSale()
        assertTrue(m.state.value.creationLocked)
        m.discount("10")
        assertEquals("1,50", m.state.value.discount)
        source.createFailure = null
        m.createSale()
        assertEquals(2, source.creations.size)
        assertEquals(source.creations[0], source.creations[1])
        assertEquals(BigDecimal("1.50"), source.creations[1].discount)
        assertEquals(SalesPage.METHODS, m.state.value.page)
        assertTrue(m.state.value.consumeDraft)
    }

    @Test fun `creation blocks double taps and server total is used for cash payment`() = runTest {
        val m = model()
        source.createGate = CompletableDeferred()
        m.review(draft()); m.createSale(); m.createSale()
        assertEquals(1, source.creations.size)
        source.createGate?.complete(Unit)
        m.chooseMethod("cash")
        m.received("50,00")
        m.completeSale()
        assertEquals(BigDecimal("21.37"), source.completions.single().payments.single().amount)
        assertEquals(BigDecimal("50.00"), source.completions.single().payments.single().receivedAmount)
        assertEquals(SalesPage.RESULT, m.state.value.page)
    }

    @Test fun `cash received must cover total and inactive methods cannot be chosen`() = runTest {
        val m = pending()
        m.chooseMethod("inactive")
        assertEquals(SalesPage.METHODS, m.state.value.page)
        m.chooseMethod("cash"); m.received("21,36"); m.completeSale()
        assertTrue(source.completions.isEmpty())
        m.received("21,37"); m.completeSale()
        assertEquals(1, source.completions.size)
    }

    @Test fun `lost completion response is reconciled without another stock consuming post`() = runTest {
        val m = pending()
        m.chooseMethod("pix")
        source.completeFailure = IOException("lost")
        source.completeBeforeFailure = true
        m.completeSale()
        assertEquals(SalesPage.FAILURE, m.state.value.page)
        assertTrue(m.state.value.uncertain)
        m.retryOperation()
        assertEquals(1, source.completions.size)
        assertEquals(1, source.gets)
        assertEquals(SalesPage.RESULT, m.state.value.page)
    }

    @Test fun `retry pending completion uses exact original payment before enabling another method`() = runTest {
        val m = pending()
        m.chooseMethod("cash"); m.received("30,00")
        source.completeFailure = IOException("lost")
        m.completeSale()
        m.received("100")
        source.completeFailure = null
        m.retryOperation()
        assertEquals(source.completions[0], source.completions[1])
        assertEquals(1, source.gets)
    }

    @Test fun `choosing another method checks server and never charges already completed sale`() = runTest {
        val m = pending()
        m.chooseMethod("pix")
        source.completeFailure = IOException("lost")
        source.completeBeforeFailure = true
        m.completeSale()
        m.chooseAnotherMethod()
        assertEquals(SalesPage.RESULT, m.state.value.page)
        assertEquals(1, source.completions.size)
    }

    @Test fun `stock conflict has actionable message and can return to active payment methods`() = runTest {
        val m = pending()
        m.chooseMethod("pix")
        source.completeFailure = ApiException(409, "INSUFFICIENT_STOCK")
        m.completeSale()
        assertEquals(com.igorgoulart.smartpos.core.ui.R.string.insufficient_stock, m.state.value.error?.resource)
        assertFalse(m.state.value.uncertain)
        m.chooseAnotherMethod()
        assertEquals(SalesPage.METHODS, m.state.value.page)
        m.chooseMethod("cash"); m.received("50"); source.completeFailure = null; m.completeSale()
        assertEquals("cash", source.completions.last().payments.single().paymentMethodId)
    }

    @Test fun `zero total completes with empty payment list`() = runTest {
        source.record = source.record.copy(sale = source.record.sale.copy(total = BigDecimal.ZERO))
        val m = pending()
        m.completeSale()
        assertTrue(source.completions.single().payments.isEmpty())
    }

    @Test fun `history loads next page and metadata refresh preserves selected sale`() = runTest {
        val m = model()
        m.openHistory(); m.loadHistory()
        assertEquals(listOf(0, 1), source.pages)
        assertEquals(2, m.state.value.history.size)
        assertFalse(m.state.value.hasMore)
        m.openDetail("sale")
        m.bindContext("owner", unit.copy(name = "Renamed"))
        assertEquals("sale", m.state.value.sale?.sale?.id)
    }

    @Test fun `cancellation and refund reconcile lost responses and preserve reason`() = runTest {
        val m = pending()
        source.reverseFailure = IOException("lost")
        m.reverse(false, "  Cliente desistiu  ")
        assertEquals("Cliente desistiu", source.reversals.single().second)
        m.retryOperation()
        assertEquals(1, source.reversals.size)
        assertEquals("CANCELED", m.state.value.sale?.sale?.status)
        m.newSale()
        source.record = source.record.copy(sale = source.record.sale.copy(status = "COMPLETED"))
        m.openHistory(); m.openDetail("sale")
        m.reverse(true, "Devolução integral")
        m.retryOperation()
        assertEquals("REFUNDED", m.state.value.sale?.sale?.status)
        assertEquals(2, source.reversals.size)
    }

    @Test fun `saved state recovers identical uncertain creation for same account and unit`() = runTest {
        val m = model()
        source.createFailure = IOException("lost")
        m.review(draft()); m.createSale()
        val snapshot = handle.get<String>("sale-recovery")!!
        val restored = model(SavedStateHandle(mapOf("sale-recovery" to snapshot)))
        assertEquals(SalesPage.REVIEW, restored.state.value.page)
        source.createFailure = null
        restored.createSale()
        assertEquals(source.creations[0], source.creations[1])
        val otherUnit = model(SavedStateHandle(mapOf("sale-recovery" to snapshot)), unit.copy(id = "other"))
        assertEquals(SalesPage.CLOSED, otherUnit.state.value.page)
        assertFalse(otherUnit.state.value.creationLocked)
    }

    @Test fun `initial asynchronous session restoration preserves unresolved creation`() = runTest {
        val m = model()
        source.createFailure = IOException("lost")
        m.review(draft()); m.createSale()
        val snapshot = handle.get<String>("sale-recovery")!!
        sessions.value = null
        val saved = SavedStateHandle(mapOf("sale-recovery" to snapshot))
        val owner = ViewModelStore().also(stores::add)
        val restored = ViewModelProvider.create(owner, viewModelFactory { initializer { SalesViewModel(source, sessions, saved) } })[SalesViewModel::class.java]
        restored.bindContext(null, null)
        sessions.value = Session("ana@example.com", "a", "r", Long.MAX_VALUE - 30_000, Long.MAX_VALUE)
        restored.bindContext("owner", unit)
        assertEquals(SalesPage.REVIEW, restored.state.value.page)
        source.createFailure = null
        restored.createSale()
        assertEquals(source.creations[0], source.creations[1])
    }

    @Test fun `saved state recovers original completion and reconciles completed server response`() = runTest {
        val m = pending()
        m.chooseMethod("cash"); m.received("50")
        source.completeFailure = IOException("lost"); source.completeBeforeFailure = true
        m.completeSale()
        val snapshot = handle.get<String>("sale-recovery")!!
        val restored = model(SavedStateHandle(mapOf("sale-recovery" to snapshot)))
        assertEquals("COMPLETED", restored.state.value.sale?.sale?.status)
        assertNull(restored.state.value.operation)
        assertEquals(1, source.completions.size)
    }

    @Test fun `unit change cancels late request and logout clears sale recovery`() = runTest {
        val m = model()
        source.createGate = CompletableDeferred()
        m.review(draft()); m.createSale()
        m.bindContext("owner", unit.copy(id = "other"))
        source.createGate?.complete(Unit)
        assertNull(m.state.value.sale)
        assertEquals("other", m.state.value.unit?.id)
        assertNull(handle.get<String>("sale-recovery"))
        sessions.value = null
        assertEquals(SalesPage.CLOSED, m.state.value.page)
        assertNull(m.state.value.unit)
    }

    private fun model(saved: SavedStateHandle = handle, store: StoreUnit = unit): SalesViewModel {
        val owner = ViewModelStore().also(stores::add)
        return ViewModelProvider.create(owner, viewModelFactory { initializer { SalesViewModel(source, sessions, saved) } })[SalesViewModel::class.java].also { it.bindContext("owner", store) }
    }
    private fun pending(): SalesViewModel = model().also { it.review(draft()); it.createSale() }
    private fun draft(productId: String = "product", price: String = "19.90", quantity: Int = 1): SaleDraft {
        val product = SaleProduct(UnitProductDto("assignment", "unit", ProductDto(productId, "Café", "CAFE", true), BigDecimal(price), true), BigDecimal.TEN)
        return SaleDraft(listOf(DraftLine(product, quantity)))
    }
}

private class FakeSales : SalesDataSource {
    var record = SaleDto(SaleSummaryDto("sale", "unit", "owner", "PENDING", BigDecimal("21.37"), BigDecimal.ZERO, BigDecimal("21.37"), "2026-12-15T10:00:00Z", "2026-12-15T10:00:00Z"), emptyList(), emptyList())
    val creations = mutableListOf<CreateSaleRequest>()
    val completions = mutableListOf<CompleteSaleRequest>()
    val reversals = mutableListOf<Pair<Boolean, String>>()
    val pages = mutableListOf<Int>()
    var gets = 0
    var createFailure: IOException? = null
    var completeFailure: IOException? = null
    var reverseFailure: IOException? = null
    var completeBeforeFailure = false
    var createGate: CompletableDeferred<Unit>? = null
    override suspend fun methods() = listOf(PaymentMethodDto("cash", "CASH", "Dinheiro", true), PaymentMethodDto("pix", "PIX", "Pix", true), PaymentMethodDto("inactive", "CREDIT", "Crédito", false))
    override suspend fun list(unitId: String, page: Int): ProductPage<SaleSummaryDto> { pages += page; return ProductPage(listOf(record.sale.copy(id = if (page == 0) "sale" else "older")), page, 2, 2) }
    override suspend fun get(unitId: String, saleId: String): SaleDto { gets++; return record }
    override suspend fun create(unitId: String, request: CreateSaleRequest): SaleDto { creations += request; createGate?.await(); createFailure?.let { throw it }; return record }
    override suspend fun complete(unitId: String, saleId: String, request: CompleteSaleRequest): SaleDto {
        completions += request
        if (completeFailure == null || completeBeforeFailure) record = record.copy(sale = record.sale.copy(status = "COMPLETED"))
        completeFailure?.let { throw it }
        return record
    }
    override suspend fun cancel(unitId: String, saleId: String, reason: String) = reverse(false, reason)
    override suspend fun refund(unitId: String, saleId: String, reason: String) = reverse(true, reason)
    private fun reverse(refund: Boolean, reason: String): SaleDto {
        reversals += refund to reason
        record = record.copy(sale = record.sale.copy(status = if (refund) "REFUNDED" else "CANCELED"))
        reverseFailure?.let { throw it }
        return record
    }
}
