package com.igorgoulart.smartpos.ui.sales

import com.igorgoulart.smartpos.ui.UiText
import com.igorgoulart.smartpos.core.ui.R
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.igorgoulart.smartpos.data.Session
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.products.DecimalSerializer
import com.igorgoulart.smartpos.data.remote.ApiException
import com.igorgoulart.smartpos.data.sales.*
import com.igorgoulart.smartpos.ui.commerce.MAX_CENTS
import com.igorgoulart.smartpos.ui.commerce.SaleDraft
import com.igorgoulart.smartpos.ui.commerce.decimalInput
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.math.BigDecimal
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class SalesPage { CLOSED, REVIEW, METHODS, PAYMENT, RESULT, FAILURE, HISTORY, DETAIL }
enum class SaleOperation { CREATE, COMPLETE, CANCEL, REFUND }

@Serializable
data class ReviewLine(
    val productId: String, val name: String,
    @Serializable(with = DecimalSerializer::class) val quantity: BigDecimal,
    @Serializable(with = DecimalSerializer::class) val price: BigDecimal,
    @Serializable(with = DecimalSerializer::class) val total: BigDecimal
)

@Serializable
private data class SaleRecovery(
    val ownerId: String, val unitId: String,
    val lines: List<ReviewLine> = emptyList(),
    val creation: CreateSaleRequest? = null,
    val saleId: String? = null,
    val completion: CompleteSaleRequest? = null,
    val operation: SaleOperation? = null,
    val reason: String = ""
)

data class SalesUiState(
    val ownerId: String? = null,
    val unit: StoreUnit? = null,
    val page: SalesPage = SalesPage.CLOSED,
    val busy: Boolean = false,
    val error: UiText? = null,
    val lines: List<ReviewLine> = emptyList(),
    val discount: String = "0",
    val creationLocked: Boolean = false,
    val draftSupported: Boolean = true,
    val consumeDraft: Boolean = false,
    val sale: SaleDto? = null,
    val methods: List<PaymentMethodDto> = emptyList(),
    val selectedMethod: PaymentMethodDto? = null,
    val received: String = "",
    val history: List<SaleSummaryDto> = emptyList(),
    val nextPage: Int = 0,
    val hasMore: Boolean = false,
    val operation: SaleOperation? = null,
    val uncertain: Boolean = false
) {
    val subtotal: BigDecimal get() = lines.sumOf { it.total }
    val discountAmount: BigDecimal? get() = decimalInput(discount, 12, 2)
    val reviewTotal: BigDecimal get() = subtotal - (discountAmount ?: BigDecimal.ZERO)
    val change: BigDecimal? get() = sale?.sale?.total?.let { total -> decimalInput(received, 12, 2)?.subtract(total) }
}

@HiltViewModel
class SalesViewModel @Inject constructor(
    private val repository: SalesDataSource,
    sessions: StateFlow<Session?>,
    private val savedState: SavedStateHandle
) : ViewModel() {
    private val current = MutableStateFlow(SalesUiState())
    val state = current.asStateFlow()
    private var job: Job? = null
    private var creation: CreateSaleRequest? = null
    private var completion: CompleteSaleRequest? = null
    private var reason = ""
    private var detailOrigin = SalesPage.CLOSED
    private var activeSaleId: String? = null
    private var generation = 0
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var restored = savedState.get<String>("sale-recovery")?.let { runCatching { json.decodeFromString<SaleRecovery>(it) }.getOrNull() }

    init {
        viewModelScope.launch {
            sessions.map { it?.email }.distinctUntilChanged().drop(1).collect { email ->
                if (current.value.ownerId != null || email == null) reset()
            }
        }
    }

    fun bindContext(ownerId: String?, unit: StoreUnit?) {
        if (current.value.ownerId == ownerId && current.value.unit?.id == unit?.id && unit?.active == true) {
            current.update { it.copy(unit = unit) }
            return
        }
        val recovery = restored?.takeIf { it.ownerId == ownerId && it.unitId == unit?.id }
        if (ownerId == null || unit?.active != true) {
            if (current.value.ownerId != null) reset()
            return
        }
        reset()
        current.value = SalesUiState(ownerId = ownerId, unit = unit)
        if (recovery != null) {
            creation = recovery.creation
            completion = recovery.completion
            reason = recovery.reason
            current.update { it.copy(lines = recovery.lines, discount = recovery.creation?.discount?.toPlainString() ?: "0", creationLocked = creation != null) }
            if (recovery.saleId != null) {
                current.update { it.copy(page = SalesPage.DETAIL, operation = recovery.operation, uncertain = recovery.operation != null) }
                readSale(recovery.saleId, SalesPage.DETAIL)
            } else if (creation != null) {
                current.update { it.copy(page = SalesPage.REVIEW, error = UiText(R.string.check_previous_attempt), operation = SaleOperation.CREATE, uncertain = true) }
                persist()
            }
        }
    }

    private fun reset() {
        generation++
        job?.cancel()
        activeSaleId = null
        detailOrigin = SalesPage.CLOSED
        creation = null
        completion = null
        reason = ""
        restored = null
        savedState.remove<String>("sale-recovery")
        current.value = SalesUiState()
    }

    private fun persist() {
        val s = current.value
        val owner = s.ownerId ?: return
        val unit = s.unit ?: return
        if (creation == null && activeSaleId == null) { savedState.remove<String>("sale-recovery"); return }
        savedState["sale-recovery"] = json.encodeToString(SaleRecovery(owner, unit.id, s.lines, creation, activeSaleId, completion, s.operation, reason))
    }

    fun review(draft: SaleDraft) {
        if (current.value.unit == null || current.value.busy) return
        if (creation != null || current.value.operation != null) {
            current.update { it.copy(page = if (it.sale != null) SalesPage.FAILURE else SalesPage.REVIEW) }
            return
        }
        val error = when {
            draft.lines.isEmpty() -> UiText(R.string.select_at_least_one)
            draft.lines.size > 100 -> UiText(R.string.sale_product_limit)
            draft.lines.any { it.quantity <= 0 } -> UiText(R.string.quantity_unavailable)
            draft.totalCents > MAX_CENTS -> UiText(R.string.total_limit_exceeded)
            else -> null
        }
        current.update { it.copy(page = SalesPage.REVIEW, sale = null, selectedMethod = null, received = "", error = error,
            discount = "0", creationLocked = false, draftSupported = error == null, lines = draft.lines.map { line -> ReviewLine(line.product.id, line.product.name, line.quantity.toBigDecimal(), line.product.assignment.price, BigDecimal.valueOf(line.totalCents, 2)) }) }
    }

    fun discount(value: String) {
        if (!current.value.busy && !current.value.creationLocked) current.update { it.copy(discount = value, error = null) }
    }

    fun createSale() {
        val s = current.value
        val unit = s.unit ?: return
        if (s.busy || s.page != SalesPage.REVIEW) return
        if (creation == null) {
            val discount = s.discountAmount
            if (s.lines.isEmpty() || s.lines.size > 100 || discount == null || discount > s.subtotal || !s.draftSupported) {
                current.update { it.copy(error = UiText(R.string.discount_invalid)) }; return
            }
            creation = CreateSaleRequest(UUID.randomUUID().toString(), s.lines.map { CreateSaleItemRequest(it.productId, it.quantity) }, discount)
        }
        current.update { it.copy(busy = true, creationLocked = true, operation = SaleOperation.CREATE, error = null) }
        persist()
        launchTask {
            try {
                val sale = repository.create(unit.id, requireNotNull(creation))
                creation = null
                completion = null
                accept(sale, SalesPage.METHODS)
                current.update { it.copy(consumeDraft = true) }
                loadMethodsInternal()
            } catch (e: IOException) {
                val uncertain = uncertain(e) || (e as? ApiException)?.code == "SALE_IDEMPOTENCY_CONFLICT"
                if (!uncertain) creation = null
                current.update { it.copy(error = errorMessage(e), creationLocked = uncertain, uncertain = uncertain, operation = if (uncertain) SaleOperation.CREATE else null) }
                persist()
            }
        }
    }

    fun openHistory() {
        if (current.value.busy || current.value.unit == null) return
        current.update { it.copy(page = SalesPage.HISTORY, error = null, history = emptyList(), nextPage = 0, hasMore = true) }
        loadHistory()
    }

    fun loadHistory(refresh: Boolean = false) {
        val s = current.value
        val unit = s.unit ?: return
        if (s.busy || !refresh && !s.hasMore) return
        val page = if (refresh) 0 else s.nextPage
        current.update { it.copy(busy = true, error = null) }
        launchTask {
            try {
                val result = repository.list(unit.id, page)
                current.update { it.copy(history = ((if (refresh) emptyList() else it.history) + result.items).distinctBy { sale -> sale.id }, nextPage = page + 1, hasMore = page + 1 < result.totalPages) }
            } catch (e: IOException) { current.update { it.copy(error = errorMessage(e)) } }

        }
    }

    fun openDetail(id: String) {
        if (current.value.busy) return
        if (creation != null || current.value.operation != null && current.value.sale?.sale?.id != id) {
            current.update { it.copy(error = UiText(R.string.finish_previous_operation)) }; return
        }
        detailOrigin = current.value.page
        if (current.value.operation == null) completion = null
        readSale(id, SalesPage.DETAIL)
    }

    private fun readSale(id: String, page: SalesPage) {
        val unit = current.value.unit ?: return
        activeSaleId = id
        current.update { it.copy(busy = true, page = page, error = null, sale = it.sale?.takeIf { sale -> sale.sale.id == id }) }
        persist()
        launchTask {
            try {
                val sale = repository.get(unit.id, id)
                if (sale.sale.status != "PENDING" && current.value.operation == SaleOperation.COMPLETE ||
                    sale.sale.status == "CANCELED" && current.value.operation == SaleOperation.CANCEL ||
                    sale.sale.status == "REFUNDED" && current.value.operation == SaleOperation.REFUND) {
                    completion = null
                    current.update { it.copy(operation = null, uncertain = false) }
                }
                current.update { it.copy(sale = sale) }
                if (current.value.methods.isEmpty()) {
                    try { val methods = repository.methods(); current.update { it.copy(methods = methods) } } catch (_: IOException) { }
                }
                persist()
            } catch (e: IOException) { current.update { it.copy(error = errorMessage(e)) } }

        }
    }

    fun resumePayment() {
        val sale = current.value.sale ?: return
        if (current.value.busy || sale.sale.status != "PENDING") return
        if (current.value.operation != null) { current.update { it.copy(page = SalesPage.FAILURE) }; return }
        current.update { it.copy(page = SalesPage.METHODS, selectedMethod = null, received = "", error = null) }
        refreshMethods()
    }

    fun refreshMethods() {
        if (current.value.busy) return
        current.update { it.copy(busy = true, error = null) }
        launchTask {
            try { loadMethodsInternal() }
            catch (e: IOException) { current.update { it.copy(error = errorMessage(e)) } }

        }
    }

    private suspend fun loadMethodsInternal() {
        try {
            val methods = repository.methods()
            current.update { it.copy(methods = methods) }
        }
        catch (e: IOException) { current.update { it.copy(methods = emptyList(), error = errorMessage(e)) } }
    }

    fun chooseMethod(id: String) {
        val s = current.value
        if (s.busy || s.operation != null || s.sale?.sale?.status != "PENDING") return
        val method = s.methods.firstOrNull { it.id == id && it.active } ?: return
        current.update { it.copy(selectedMethod = method, received = "", page = SalesPage.PAYMENT, error = null) }
    }

    fun received(value: String) {
        if (!current.value.busy && completion == null) current.update { it.copy(received = value, error = null) }
    }

    fun completeSale() {
        val s = current.value
        val sale = s.sale ?: return
        if (s.busy || sale.sale.status != "PENDING") return
        if (completion == null) {
            val method = s.selectedMethod
            val total = sale.sale.total
            if (total.signum() == 0) completion = CompleteSaleRequest(emptyList())
            else {
                if (method?.active != true) return
                val received = if (method.isCash) decimalInput(s.received, 12, 2) else null
                if (method.isCash && (received == null || received < total)) {
                    current.update { it.copy(error = UiText(R.string.received_invalid)) }; return
                }
                completion = CompleteSaleRequest(listOf(SalePaymentRequest(method.id, total, received)))
            }
        }
        mutate(SaleOperation.COMPLETE, false)
    }

    fun reverse(refund: Boolean, value: String) {
        val s = current.value
        if (s.busy || s.operation != null || s.sale == null) return
        val text = value.trim()
        if (text.isEmpty() || text.length > 400) { current.update { it.copy(error = UiText(R.string.reason_invalid)) }; return }
        reason = text
        mutate(if (refund) SaleOperation.REFUND else SaleOperation.CANCEL, false)
    }

    fun retryOperation() {
        if (current.value.busy) return
        if (creation != null) { current.update { it.copy(page = SalesPage.REVIEW) }; createSale(); return }
        val operation = current.value.operation ?: return
        mutate(operation, true)
    }

    private fun mutate(operation: SaleOperation, reconcile: Boolean) {
        val s = current.value
        val unit = s.unit ?: return
        val sale = s.sale ?: return
        current.update { it.copy(busy = true, operation = operation, error = null) }
        persist()
        launchTask {
            try {
                val latest = if (reconcile) repository.get(unit.id, sale.sale.id) else sale
                val target = when (operation) { SaleOperation.COMPLETE -> "COMPLETED"; SaleOperation.CANCEL -> "CANCELED"; SaleOperation.REFUND -> "REFUNDED"; else -> "" }
                val result = if (latest.sale.status == target) latest else {
                    if (operation == SaleOperation.COMPLETE && latest.sale.status != "PENDING" || operation == SaleOperation.CANCEL && latest.sale.status !in setOf("PENDING", "COMPLETED") || operation == SaleOperation.REFUND && latest.sale.status != "COMPLETED") {
                        accept(latest, SalesPage.DETAIL)
                        current.update { it.copy(error = UiText(R.string.sale_status_changed)) }
                        return@launchTask
                    }
                    when (operation) {
                        SaleOperation.COMPLETE -> repository.complete(unit.id, sale.sale.id, requireNotNull(completion))
                        SaleOperation.CANCEL -> repository.cancel(unit.id, sale.sale.id, reason)
                        SaleOperation.REFUND -> repository.refund(unit.id, sale.sale.id, reason)
                        else -> throw IOException("Operação inválida.")
                    }
                }
                if (result.sale.status != target) throw IOException("Status não confirmado.")
                completion = null
                accept(result, if (operation == SaleOperation.COMPLETE) SalesPage.RESULT else SalesPage.DETAIL)
            } catch (e: IOException) {
                current.update { it.copy(page = SalesPage.FAILURE, error = errorMessage(e), uncertain = uncertain(e)) }
                persist()
            }
        }
    }

    fun chooseAnotherMethod() {
        val s = current.value
        val unit = s.unit ?: return
        val sale = s.sale ?: return
        if (s.busy || s.operation != SaleOperation.COMPLETE) return
        current.update { it.copy(busy = true, error = null) }
        launchTask {
            try {
                val latest = repository.get(unit.id, sale.sale.id)
                completion = null
                accept(latest, if (latest.sale.status == "PENDING") SalesPage.METHODS else SalesPage.RESULT)
                if (latest.sale.status == "PENDING") loadMethodsInternal()
            } catch (e: IOException) { current.update { it.copy(error = errorMessage(e), uncertain = true) } }

        }
    }

    fun acknowledgeDraft() { current.update { it.copy(consumeDraft = false) } }

    fun refreshSale() { if (!current.value.busy) activeSaleId?.let { readSale(it, current.value.page) } }

    fun showRecovery() { current.update { it.copy(page = if (creation != null) SalesPage.REVIEW else SalesPage.FAILURE, error = null) } }

    private fun accept(sale: SaleDto, pendingPage: SalesPage) {
        activeSaleId = sale.sale.id
        current.update { it.copy(sale = sale, page = if (pendingPage == SalesPage.METHODS && sale.sale.status != "PENDING") SalesPage.DETAIL else pendingPage,
            operation = null, uncertain = false, error = null, creationLocked = false) }
        persist()
    }

    fun close() {
        if (current.value.busy) return
        current.update { it.copy(page = SalesPage.CLOSED, error = null) }
    }

    fun back() {
        val s = current.value
        if (s.busy) return
        current.update { it.copy(page = when (s.page) {
            SalesPage.PAYMENT -> SalesPage.METHODS
            SalesPage.METHODS, SalesPage.RESULT, SalesPage.FAILURE -> SalesPage.DETAIL
            SalesPage.DETAIL -> if (detailOrigin == SalesPage.HISTORY) SalesPage.HISTORY else SalesPage.CLOSED
            else -> SalesPage.CLOSED
        }, error = null) }
    }

    fun newSale() {
        if (current.value.busy || current.value.operation != null || creation != null) return
        val s = current.value
        reset()
        current.value = SalesUiState(ownerId = s.ownerId, unit = s.unit)
    }

    private fun launchTask(block: suspend () -> Unit) {
        val requestGeneration = generation
        job = viewModelScope.launch {
            try { block() }
            finally { if (requestGeneration == generation) current.update { it.copy(busy = false) } }
        }
    }

    private fun uncertain(e: IOException): Boolean = e !is ApiException || e.status >= 500 || e.status == 408
}

fun errorMessage(e: IOException): UiText {
    val code = (e as? ApiException)?.code
    return when (code) {
        "INSUFFICIENT_STOCK" -> UiText(R.string.insufficient_stock)
        "INACTIVE_INVENTORY" -> UiText(R.string.inactive_product)
        "INACTIVE_PAYMENT_METHOD", "PAYMENT_METHOD_NOT_FOUND" -> UiText(R.string.payment_method_unavailable)
        "INVALID_SALE_PAYMENT" -> UiText(R.string.payment_not_recorded)
        "INVALID_SALE_STATUS" -> UiText(R.string.sale_status_check)
        "SALE_IDEMPOTENCY_CONFLICT" -> UiText(R.string.sale_attempt_conflict)
        "CONCURRENT_STOCK_UPDATE" -> UiText(R.string.stock_changed)
        else -> when ((e as? ApiException)?.status) {
            400 -> UiText(R.string.check_input)
            401 -> UiText(R.string.session_expired)
            403 -> UiText(R.string.sales_forbidden)
            404 -> UiText(R.string.sale_not_found)
            409 -> UiText(R.string.sale_operation_failed)
            else -> UiText(R.string.sale_operation_uncertain)
        }
    }
}
