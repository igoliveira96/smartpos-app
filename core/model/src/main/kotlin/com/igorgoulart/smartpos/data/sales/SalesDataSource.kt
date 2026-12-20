package com.igorgoulart.smartpos.data.sales

import java.math.BigDecimal
import com.igorgoulart.smartpos.data.products.ProductPage

interface SalesDataSource {
    suspend fun methods(): List<PaymentMethodDto>
    suspend fun list(unitId: String, page: Int): ProductPage<SaleSummaryDto>
    suspend fun get(unitId: String, saleId: String): SaleDto
    suspend fun create(unitId: String, request: CreateSaleRequest): SaleDto
    suspend fun complete(unitId: String, saleId: String, request: CompleteSaleRequest): SaleDto
    suspend fun cancel(unitId: String, saleId: String, reason: String): SaleDto
    suspend fun refund(unitId: String, saleId: String, reason: String): SaleDto
}
