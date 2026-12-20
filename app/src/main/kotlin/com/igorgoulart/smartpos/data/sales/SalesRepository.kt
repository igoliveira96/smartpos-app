package com.igorgoulart.smartpos.data.sales

import com.igorgoulart.smartpos.data.products.ProductPage
import com.igorgoulart.smartpos.data.remote.apiCall
import java.io.IOException
import javax.inject.Inject

interface SalesDataSource {
    suspend fun methods(): List<PaymentMethodDto>
    suspend fun list(unitId: String, page: Int): ProductPage<SaleSummaryDto>
    suspend fun get(unitId: String, saleId: String): SaleDto
    suspend fun create(unitId: String, request: CreateSaleRequest): SaleDto
    suspend fun complete(unitId: String, saleId: String, request: CompleteSaleRequest): SaleDto
    suspend fun cancel(unitId: String, saleId: String, reason: String): SaleDto
    suspend fun refund(unitId: String, saleId: String, reason: String): SaleDto
}

class SalesRepository @Inject constructor(private val api: SalesApi) : SalesDataSource {
    override suspend fun methods(): List<PaymentMethodDto> {
        val records = mutableListOf<PaymentMethodDto>()
        var page = 0
        do {
            val result = apiCall { api.methods(page) }
            if (result.page != page || result.totalPages < 0) throw IOException("Página inválida.")
            records += result.items
            page++
        } while (page < result.totalPages)
        return records.distinctBy { it.id }
    }

    override suspend fun list(unitId: String, page: Int): ProductPage<SaleSummaryDto> {
        val result = apiCall { api.list(unitId, page) }
        if (result.page != page || result.items.any { it.unitId != unitId }) throw IOException("Página inválida.")
        return result
    }
    override suspend fun get(unitId: String, saleId: String): SaleDto = checked(unitId, saleId) { api.get(unitId, saleId) }
    override suspend fun create(unitId: String, request: CreateSaleRequest): SaleDto = checked(unitId) { api.create(unitId, request) }
    override suspend fun complete(unitId: String, saleId: String, request: CompleteSaleRequest): SaleDto = checked(unitId, saleId) { api.complete(unitId, saleId, request) }
    override suspend fun cancel(unitId: String, saleId: String, reason: String): SaleDto = checked(unitId, saleId) { api.cancel(unitId, saleId, ReverseSaleRequest(reason)) }
    override suspend fun refund(unitId: String, saleId: String, reason: String): SaleDto = checked(unitId, saleId) { api.refund(unitId, saleId, ReverseSaleRequest(reason)) }

    private suspend fun checked(unitId: String, saleId: String? = null, call: suspend () -> SaleDto): SaleDto {
        val result = apiCall(call)
        if (result.sale.unitId != unitId || saleId != null && result.sale.id != saleId || result.items.isEmpty()) throw IOException("Venda inválida.")
        try {
            for (amount in listOf(result.sale.total, result.sale.subtotal, result.sale.discount)) {
                require(amount.signum() >= 0)
                amount.setScale(2).movePointRight(2).longValueExact()
            }
        } catch (exception: RuntimeException) { throw IOException("Total inválido.", exception) }
        return result
    }
}
