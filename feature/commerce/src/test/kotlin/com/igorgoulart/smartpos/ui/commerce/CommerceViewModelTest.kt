package com.igorgoulart.smartpos.ui.commerce

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igorgoulart.smartpos.data.Session
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.products.*
import com.igorgoulart.smartpos.data.remote.ApiException
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CommerceViewModelTest {
    private val owner = ViewModelStore()
    private val sessions = MutableStateFlow<Session?>(Session("ana@example.com", "access", "refresh", Long.MAX_VALUE - 30_000, Long.MAX_VALUE))
    private val unit = StoreUnit("unit-1", "Loja Centro", "CTR", true)
    private val source = FakeProducts()

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { owner.clear(); Dispatchers.resetMain() }

    @Test fun `empty draft cannot checkout and product totals use exact cents`() = runTest {
        val model = model()
        model.openDraft()
        assertFalse(model.state.value.draft.canCheckout)
        assertEquals(0L, model.state.value.draft.totalCents)
        model.openSelection()
        model.state.first { !it.loading }
        model.changeQuantity("product-1", 1)
        model.changeQuantity("product-1", 1)
        model.confirmSelection()
        assertEquals(3980L, model.state.value.draft.totalCents)
        assertEquals(2, model.state.value.draft.itemCount)
        assertTrue(model.state.value.draft.canCheckout)
        model.openSelection()
        model.state.first { !it.loading }
        model.changeQuantity("product-1", -1)
        model.confirmSelection()
        assertEquals(1990L, model.state.value.draft.totalCents)
        model.openSelection()
        model.state.first { !it.loading }
        model.changeQuantity("product-1", -1)
        model.confirmSelection()
        assertFalse(model.state.value.draft.canCheckout)
        assertEquals(0L, model.state.value.draft.totalCents)
        assertEquals(0, source.createCalls)
        assertEquals(0, source.stockWrites)
    }

    @Test fun `clearing draft removes its products and selection`() = runTest {
        val model = model()
        model.openSelection()
        model.state.first { !it.loading }
        model.changeQuantity("product-1", 1)
        model.confirmSelection()
        model.clearDraft()
        assertFalse(model.state.value.draft.hasContent)
        assertFalse(model.state.value.draft.canCheckout)
        assertTrue(model.state.value.selection.isEmpty())
    }

    @Test fun `selection only changes draft after confirmation and obeys stock`() = runTest {
        val model = model()
        model.openSelection()
        model.state.first { !it.loading }
        repeat(3) { model.changeQuantity("product-1", 1) }
        assertEquals(2, model.state.value.selection["product-1"])
        assertTrue(model.state.value.draft.lines.isEmpty())
        model.back()
        assertTrue(model.state.value.draft.lines.isEmpty())
        model.openSelection()
        model.state.first { !it.loading }
        model.changeQuantity("product-1", 1)
        model.confirmSelection()
        assertEquals(1990L, model.state.value.draft.totalCents)
    }

    @Test fun `large price update cannot overflow totals or be confirmed`() = runTest {
        source.records = listOf(product("product-1", "9999999999.99", "10"))
        val model = model()
        model.openSelection()
        model.state.first { !it.loading }
        model.changeQuantity("product-1", 1)
        model.changeQuantity("product-1", 1)
        assertEquals(1, model.state.value.selection["product-1"])
        assertNotNull(model.state.value.error)
        assertEquals(MAX_CENTS, model.state.value.selectionTotal)
    }

    @Test fun `home selection keeps all items during search and produces a catalog only draft`() = runTest {
        val model = model()
        model.refreshProducts()
        model.state.first { !it.loading }
        assertNull(model.homeDraftForCheckout())
        model.changeQuantity("product-1", 1)
        model.changeQuantity("product-1", 1)
        model.search("inexistente")
        assertTrue(model.state.value.filteredProducts.isEmpty())
        val draft = requireNotNull(model.homeDraftForCheckout())
        assertEquals(2, draft.itemCount)
        assertEquals(3980L, draft.totalCents)
        assertTrue(draft.canCheckout)
        model.bindContext("user", unit.copy(id = "unit-2"))
        assertNull(model.homeDraftForCheckout())
        assertEquals(0, source.stockWrites)
    }

    @Test fun `home blocks checkout when catalog refresh fails and reconciles changed stock`() = runTest {
        val model = model()
        model.refreshProducts()
        model.changeQuantity("product-1", 1)
        model.changeQuantity("product-1", 1)
        source.catalogFailure = IOException("offline")
        model.refreshProducts()
        assertTrue(model.state.value.catalogLoadFailed)
        assertNull(model.homeDraftForCheckout())
        model.changeQuantity("product-1", -1)
        assertEquals(2, model.state.value.selection["product-1"])
        source.catalogFailure = null
        source.records = listOf(product("product-1", "19.90", "1"))
        model.refreshProducts()
        assertFalse(model.state.value.catalogLoadFailed)
        assertEquals(1, requireNotNull(model.homeDraftForCheckout()).itemCount)
    }

    @Test fun `unit change and logout remove draft and pending form`() = runTest {
        val model = model()
        model.openSelection()
        model.state.first { !it.loading }
        model.changeQuantity("product-1", 1)
        model.confirmSelection()
        model.openCreate()
        model.fieldChanged(ProductField.NAME, "Café")
        model.bindContext("user", unit.copy(name = "Nome novo"))
        assertEquals(1990L, model.state.value.draft.totalCents)
        model.bindContext("user", unit.copy(id = "unit-2"))
        assertEquals(0L, model.state.value.draft.totalCents)
        assertEquals("", model.state.value.form.name)
        model.openSelection()
        model.state.first { !it.loading }
        model.changeQuantity("product-1", 1)
        model.confirmSelection()
        assertTrue(model.state.value.draft.hasContent)
        sessions.value = null
        assertNull(model.state.value.unit)
        assertEquals(0L, model.state.value.draft.totalCents)
    }

    @Test fun `late catalog response cannot cross unit boundary`() = runTest {
        val pending = CompletableDeferred<List<SaleProduct>>()
        source.pending = pending
        val model = model()
        model.openProducts()
        model.bindContext("user", unit.copy(id = "unit-2"))
        pending.complete(source.records)
        assertEquals("unit-2", model.state.value.unit?.id)
        assertTrue(model.state.value.products.isEmpty())
    }

    @Test fun `product creation uses catalog assignment and optional initial entry`() = runTest {
        val model = model()
        fillForm(model, stock = "1,125")
        model.saveProduct()
        model.state.first { !it.saving }
        assertEquals(listOf("create", "assign", "stock"), source.writes)
        assertEquals("CAFE-01", source.lastRequest?.sku)
        assertEquals(BigDecimal("24.90"), source.assignedPrice)
        assertEquals(BigDecimal("1.125"), source.entryQuantity)
        assertEquals(CommercePage.PRODUCTS, model.state.value.page)
    }

    @Test fun `lost assignment response resumes without creating or assigning twice`() = runTest {
        source.loseAssignmentResponse = true
        val model = model()
        fillForm(model)
        model.saveProduct()
        model.state.first { !it.saving }
        assertTrue(model.state.value.formLocked)
        model.saveProduct()
        model.state.first { !it.saving }
        assertEquals(1, source.createCalls)
        assertEquals(1, source.assignCalls)
        assertEquals(CommercePage.PRODUCTS, model.state.value.page)
    }

    @Test fun `uncertain stock response is reconciled by reference without duplicate entry`() = runTest {
        source.loseStockResponse = true
        val model = model()
        fillForm(model, stock = "10")
        model.saveProduct()
        model.state.first { !it.saving }
        assertTrue(model.state.value.stockUncertain)
        model.saveProduct()
        model.state.first { !it.saving }
        assertEquals(1, source.stockWrites)
        assertEquals(CommercePage.PRODUCTS, model.state.value.page)
    }

    @Test fun `unconfirmed initial stock is never posted a second time`() = runTest {
        source.loseStockResponse = true
        source.recordEntry = false
        val model = model()
        fillForm(model, stock = "10")
        model.saveProduct()
        model.state.first { !it.saving }
        repeat(2) { model.saveProduct(); model.state.first { !it.saving } }
        assertEquals(1, source.stockWrites)
        assertTrue(model.state.value.stockUncertain)
        assertEquals(CommercePage.CREATE_PRODUCT, model.state.value.page)
    }

    @Test fun `invalid and forbidden registrations do not proceed to assignment`() = runTest {
        val model = model()
        fillForm(model)
        model.fieldChanged(ProductField.PRICE, "-1")
        model.saveProduct()
        assertEquals(0, source.createCalls)
        model.fieldChanged(ProductField.PRICE, "24,90")
        source.createFailure = ApiException(403)
        model.saveProduct()
        model.state.first { !it.saving }
        assertEquals(0, source.assignCalls)
        assertFalse(model.state.value.formLocked)
        assertNotNull(model.state.value.error)
    }

    private fun model(): CommerceViewModel = ViewModelProvider(owner, viewModelFactory {
        initializer { CommerceViewModel(source, sessions) }
    })[CommerceViewModel::class.java].also { it.bindContext("user", unit) }

    private fun fillForm(model: CommerceViewModel, stock: String = "0") {
        model.openCreate()
        model.fieldChanged(ProductField.NAME, " Café especial ")
        model.fieldChanged(ProductField.SKU, " cafe-01 ")
        model.fieldChanged(ProductField.PRICE, "24,90")
        model.fieldChanged(ProductField.STOCK, stock)
    }

    private class FakeProducts : ProductDataSource {
        var records = listOf(product("product-1", "19.90", "2"))
        var pending: CompletableDeferred<List<SaleProduct>>? = null
        var catalogFailure: IOException? = null
        var createCalls = 0
        var assignCalls = 0
        var stockWrites = 0
        var lastRequest: ProductRequest? = null
        var assignedPrice: BigDecimal? = null
        var entryQuantity: BigDecimal? = null
        var createFailure: IOException? = null
        var loseAssignmentResponse = false
        var loseStockResponse = false
        var recordEntry = true
        var existing: UnitProductDto? = null
        val writes = mutableListOf<String>()
        private var recorded = false
        override suspend fun products(unitId: String): List<SaleProduct> {
            catalogFailure?.let { throw it }
            return pending?.await() ?: records
        }
        override suspend fun create(request: ProductRequest): ProductDto {
            createCalls++; createFailure?.let { throw it }; writes += "create"; lastRequest = request
            return ProductDto("created", request.name, request.sku, true, request.barcode, request.description)
        }
        override suspend fun assign(unitId: String, productId: String, price: BigDecimal): UnitProductDto {
            assignCalls++; writes += "assign"; assignedPrice = price
            existing = UnitProductDto("assignment", unitId, ProductDto(productId, "Café", "CAFE-01", true), price, true)
            if (loseAssignmentResponse) { loseAssignmentResponse = false; throw IOException("lost") }
            return existing!!
        }
        override suspend fun assignment(unitId: String, productId: String): UnitProductDto? = existing
        override suspend fun stockEntry(unitId: String, productId: String, quantity: BigDecimal, reference: String) {
            stockWrites++; writes += "stock"; entryQuantity = quantity; recorded = recordEntry
            if (loseStockResponse) throw IOException("lost")
        }
        override suspend fun entryRecorded(unitId: String, productId: String, quantity: BigDecimal, reference: String): Boolean = recorded
    }

    companion object {
        private fun product(id: String, price: String, stock: String) = SaleProduct(UnitProductDto("a-$id", "unit-1", ProductDto(id, "Café", "SKU-1", true), BigDecimal(price), true), BigDecimal(stock))
    }
}
