package com.igorgoulart.smartpos.data.products

import java.math.BigDecimal

interface ProductDataSource {
    suspend fun products(unitId: String): List<SaleProduct>
    suspend fun create(request: ProductRequest): ProductDto
    suspend fun assign(unitId: String, productId: String, price: BigDecimal): UnitProductDto
    suspend fun assignment(unitId: String, productId: String): UnitProductDto?
    suspend fun stockEntry(unitId: String, productId: String, quantity: BigDecimal, reference: String)
    suspend fun entryRecorded(unitId: String, productId: String, quantity: BigDecimal, reference: String): Boolean
}
