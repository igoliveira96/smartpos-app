package com.igorgoulart.smartpos.ui.commerce

import com.igorgoulart.smartpos.ui.UiText
import com.igorgoulart.smartpos.core.ui.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.igorgoulart.smartpos.data.Session
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.products.ProductDataSource
import com.igorgoulart.smartpos.data.products.ProductDto
import com.igorgoulart.smartpos.data.products.ProductRequest
import com.igorgoulart.smartpos.data.products.SaleProduct
import com.igorgoulart.smartpos.data.products.UnitProductDto
import com.igorgoulart.smartpos.data.remote.ApiException
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.math.BigDecimal
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CommercePage { HOME, PRODUCTS, CREATE_PRODUCT, DRAFT, SELECT_PRODUCTS }
enum class ProductField { NAME, SKU, BARCODE, PRICE, STOCK, DESCRIPTION }

data class ProductForm(
    val name: String = "", val sku: String = "", val barcode: String = "",
    val price: String = "", val stock: String = "0", val description: String = ""
)

data class CommerceUiState(
    val ownerId: String? = null,
    val unit: StoreUnit? = null,
    val page: CommercePage = CommercePage.HOME,
    val products: List<SaleProduct> = emptyList(),
    val loading: Boolean = false,
    val catalogLoadFailed: Boolean = false,
    val saving: Boolean = false,
    val query: String = "",
    val error: UiText? = null,
    val notice: UiText? = null,
    val form: ProductForm = ProductForm(),
    val formLocked: Boolean = false,
    val stockUncertain: Boolean = false,
    val draft: SaleDraft = SaleDraft(),
    val selection: Map<String, Int> = emptyMap()
) {
    val filteredProducts: List<SaleProduct> get() = products.filter {
        val search = query.trim()
        it.name.contains(search, true) || it.sku.contains(search, true) || it.assignment.product.barcode?.contains(search, true) == true
    }
    val selectedLines: List<DraftLine> get() = products.mapNotNull { product -> selection[product.id]?.takeIf { it > 0 }?.let { DraftLine(product, it) } }
    val selectionTotal: Long get() = boundedTotal(selectedLines)
}

@HiltViewModel
class CommerceViewModel @Inject constructor(
    private val repository: ProductDataSource,
    sessions: StateFlow<Session?>
) : ViewModel() {
    private val current = MutableStateFlow(CommerceUiState())
    val state = current.asStateFlow()
    private var loadJob: Job? = null
    private var saveJob: Job? = null
    private var created: ProductDto? = null
    private var assigned: UnitProductDto? = null
    private var assignmentAttempted = false
    private var stockAttempted = false
    private var reference = ""
    private var createOrigin = CommercePage.PRODUCTS
    private var generation = 0

    init {
        viewModelScope.launch {
            sessions.map { it?.email }.distinctUntilChanged().collect {
                reset()
            }
        }
    }

    fun bindContext(ownerId: String?, unit: StoreUnit?) {
        if (current.value.ownerId == ownerId && current.value.unit?.id == unit?.id && unit?.active == true) {
            current.update { it.copy(unit = unit) }
            return
        }
        reset()
        if (ownerId != null && unit?.active == true) current.value = CommerceUiState(ownerId = ownerId, unit = unit)
    }

    private fun reset() {
        generation++
        loadJob?.cancel()
        saveJob?.cancel()
        clearProgress()
        current.value = CommerceUiState()
    }

    private fun clearProgress() {
        created = null
        assigned = null
        assignmentAttempted = false
        stockAttempted = false
        reference = "Estoque inicial SmartPOS ${UUID.randomUUID()}"
    }

    fun openProducts() {
        if (current.value.unit == null) return
        current.update { it.copy(page = CommercePage.PRODUCTS, error = null, query = "") }
        refreshProducts()
    }

    fun openDraft() {
        if (current.value.unit != null) current.update { it.copy(page = CommercePage.DRAFT, error = null) }
    }

    fun openSelection() {
        if (current.value.unit == null) return
        current.update { it.copy(page = CommercePage.SELECT_PRODUCTS, query = "", error = null, selection = it.draft.lines.associate { line -> line.product.id to line.quantity }) }
        refreshProducts()
    }

    fun openCreate() {
        if (current.value.unit == null || current.value.saving) return
        createOrigin = if (current.value.page == CommercePage.SELECT_PRODUCTS) CommercePage.SELECT_PRODUCTS else CommercePage.PRODUCTS
        loadJob?.cancel()
        current.update { it.copy(page = CommercePage.CREATE_PRODUCT, error = null, notice = null, loading = false) }
    }

    fun back() {
        if (current.value.saving) return
        val page = when (current.value.page) {
            CommercePage.SELECT_PRODUCTS -> CommercePage.DRAFT
            CommercePage.CREATE_PRODUCT -> createOrigin
            else -> CommercePage.HOME
        }
        current.update { it.copy(page = page, error = null, query = "") }
    }

    fun search(value: String) { current.update { it.copy(query = value) } }

    fun refreshProducts() {
        val unit = current.value.unit ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            current.update { it.copy(loading = true, error = null) }
            try {
                val products = repository.products(unit.id)
                ensureActive()
                current.update { state ->
                    val valid = state.selection.mapNotNull { (id, quantity) ->
                        val product = products.firstOrNull { it.id == id }
                        val available = product?.stock?.min(BigDecimal(999_999))?.toInt() ?: 0
                        minOf(quantity, available).takeIf { it > 0 }?.let { id to it }
                    }.toMap()
                    state.copy(
                        products = products, selection = valid, loading = false, catalogLoadFailed = false,
                        error = if (state.page == CommercePage.HOME && state.selection != valid) UiText(R.string.stock_changed) else null
                    )
                }
            } catch (exception: IOException) {
                ensureActive()
                current.update { it.copy(loading = false, catalogLoadFailed = true, error = message(exception)) }
            }
        }
    }

    fun fieldChanged(field: ProductField, value: String) {
        if (current.value.saving || current.value.formLocked) return
        current.update { state ->
            val form = state.form
            state.copy(error = null, form = when (field) {
                ProductField.NAME -> form.copy(name = value)
                ProductField.SKU -> form.copy(sku = value)
                ProductField.BARCODE -> form.copy(barcode = value)
                ProductField.PRICE -> form.copy(price = value)
                ProductField.STOCK -> form.copy(stock = value)
                ProductField.DESCRIPTION -> form.copy(description = value)
            })
        }
    }

    fun saveProduct() {
        val state = current.value
        val unit = state.unit ?: return
        if (state.saving || state.page != CommercePage.CREATE_PRODUCT) return
        val form = state.form
        val price = decimalInput(form.price, 10, 2)
        val quantity = decimalInput(form.stock.ifBlank { "0" }, 11, 3)
        val validation = when {
            form.name.trim().isEmpty() || form.name.trim().length > 150 -> UiText(R.string.product_name_invalid)
            form.sku.trim().isEmpty() || form.sku.trim().length > 50 -> UiText(R.string.sku_invalid)
            form.barcode.trim().length > 50 -> UiText(R.string.barcode_invalid)
            form.description.trim().length > 1000 -> UiText(R.string.description_invalid)
            price == null -> UiText(R.string.price_invalid)
            quantity == null -> UiText(R.string.stock_invalid)
            else -> null
        }
        if (validation != null) { current.update { it.copy(error = validation) }; return }
        current.update { it.copy(saving = true, error = null) }
        val requestGeneration = generation
        saveJob = viewModelScope.launch {
            try {
                if (created == null) {
                    created = repository.create(ProductRequest(form.name.trim(), form.sku.trim().uppercase(Locale.ROOT), form.barcode.trim().ifBlank { null }, form.description.trim().ifBlank { null }, true))
                    current.update { it.copy(formLocked = true) }
                }
                val product = requireNotNull(created)
                if (assigned == null) {
                    val existing = if (assignmentAttempted) repository.assignment(unit.id, product.id) else null
                    assignmentAttempted = true
                    assigned = existing ?: repository.assign(unit.id, product.id, requireNotNull(price))
                    if (assigned?.unitId != unit.id || assigned?.product?.id != product.id) throw IOException("Vínculo inválido.")
                    if (assigned?.price?.compareTo(price) != 0) throw IOException("Preço do vínculo diferente do informado.")
                }
                if (requireNotNull(quantity).signum() > 0) {
                    if (stockAttempted) {
                        if (!repository.entryRecorded(unit.id, product.id, quantity, reference)) {
                            current.update { it.copy(stockUncertain = true, error = UiText(R.string.initial_stock_uncertain)) }
                            return@launch
                        }
                    } else {
                        stockAttempted = true
                        try {
                            repository.stockEntry(unit.id, product.id, quantity, reference)
                        } catch (exception: ApiException) {
                            if (exception.status in 400..499) stockAttempted = false
                            throw exception
                        }
                    }
                }
                clearProgress()
                current.update { it.copy(page = createOrigin, form = ProductForm(), formLocked = false, stockUncertain = false, notice = UiText(R.string.product_created), error = null) }
                refreshProducts()
            } catch (exception: IOException) {
                current.update { it.copy(stockUncertain = stockAttempted, error = message(exception)) }
            } finally {
                if (requestGeneration == generation) current.update { it.copy(saving = false) }
            }
        }
    }

    fun digit(digit: Int) {
        if (digit !in 0..9) return
        val draft = current.value.draft
        if (draft.manualCents > (MAX_CENTS - digit) / 10) { limitError(); return }
        val amount = draft.manualCents * 10 + digit
        if (amount > MAX_CENTS - draft.productsCents) { limitError(); return }
        current.update { it.copy(draft = it.draft.copy(manualCents = amount), error = null) }
    }

    fun eraseDigit() { current.update { it.copy(draft = it.draft.copy(manualCents = it.draft.manualCents / 10), error = null) } }
    fun clearAmount() { current.update { it.copy(draft = it.draft.copy(manualCents = 0), error = null) } }
    fun clearDraft() { current.update { it.copy(draft = SaleDraft(), selection = emptyMap(), error = null) } }
    fun removeLine(id: String) { current.update { it.copy(draft = it.draft.copy(lines = it.draft.lines.filterNot { line -> line.product.id == id }), error = null) } }

    fun changeQuantity(id: String, delta: Int) {
        val state = current.value
        if (state.page != CommercePage.HOME && state.page != CommercePage.SELECT_PRODUCTS) return
        if (state.loading || state.catalogLoadFailed) return
        val product = state.products.firstOrNull { it.id == id } ?: return
        val next = (state.selection[id] ?: 0) + delta
        if (next < 0 || next > 999_999 || product.stock == null || BigDecimal(next) > product.stock) {
            current.update { it.copy(error = UiText(R.string.quantity_unavailable)) }; return
        }
        val selection = state.selection.toMutableMap().apply { if (next == 0) remove(id) else put(id, next) }
        if (state.page == CommercePage.HOME && selection.size > 100) {
            current.update { it.copy(error = UiText(R.string.sale_product_limit)) }
            return
        }
        val total = boundedTotal(state.products.mapNotNull { product -> selection[product.id]?.let { DraftLine(product, it) } })
        val manualCents = if (state.page == CommercePage.SELECT_PRODUCTS) state.draft.manualCents else 0
        if (total > MAX_CENTS - manualCents && (state.page != CommercePage.HOME || delta > 0)) {
            limitError()
            return
        }
        current.update { it.copy(selection = selection, error = null) }
    }

    fun homeDraftForCheckout(): SaleDraft? {
        val state = current.value
        if (state.page != CommercePage.HOME || state.unit == null || state.loading || state.catalogLoadFailed) return null
        val draft = SaleDraft(lines = state.selectedLines)
        return draft.takeIf { it.lines.size in 1..100 && it.totalCents <= MAX_CENTS }
    }

    fun confirmSelection() {
        val state = current.value
        if (state.loading || state.error != null || state.page != CommercePage.SELECT_PRODUCTS) return
        if (state.selectionTotal > MAX_CENTS - state.draft.manualCents) { limitError(); return }
        current.update { it.copy(draft = it.draft.copy(lines = it.selectedLines), page = CommercePage.DRAFT, error = null) }
    }

    private fun limitError() { current.update { it.copy(error = UiText(R.string.total_limit_exceeded)) } }

    private fun message(exception: IOException): UiText = when (exception) {
        is ApiException -> when (exception.status) {
            400 -> UiText(R.string.check_input)
            401 -> UiText(R.string.session_expired)
            403 -> UiText(R.string.products_forbidden)
            404 -> UiText(R.string.product_or_unit_unavailable)
            409 -> if (created == null) UiText(R.string.product_duplicate) else UiText(R.string.step_failed)
            else -> UiText(R.string.server_unavailable)
        }
        else -> UiText(R.string.connection_failed)
    }
}
