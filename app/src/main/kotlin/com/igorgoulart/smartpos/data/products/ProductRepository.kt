package com.igorgoulart.smartpos.data.products

import com.igorgoulart.smartpos.data.SessionExpiredException
import com.igorgoulart.smartpos.data.remote.ApiException
import com.igorgoulart.smartpos.data.remote.apiCall
import java.io.IOException
import java.math.BigDecimal
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

interface ProductDataSource {
    suspend fun products(unitId: String): List<SaleProduct>
    suspend fun create(request: ProductRequest): ProductDto
    suspend fun assign(unitId: String, productId: String, price: BigDecimal): UnitProductDto
    suspend fun assignment(unitId: String, productId: String): UnitProductDto?
    suspend fun stockEntry(unitId: String, productId: String, quantity: BigDecimal, reference: String)
    suspend fun entryRecorded(unitId: String, productId: String, quantity: BigDecimal, reference: String): Boolean
}

class ProductRepository @Inject constructor(private val api: ProductsApi) : ProductDataSource {
    override suspend fun products(unitId: String): List<SaleProduct> = coroutineScope {
        val records = mutableListOf<UnitProductDto>()
        var page = 0
        do {
            val result = apiCall { api.unitProducts(unitId, page) }
            if (result.page != page || result.items.any { it.unitId != unitId }) throw IOException("Resposta inválida de produtos.")
            records += result.items.filter { it.active && it.product.active }
            page++
        } while (page < result.totalPages)
        val limit = Semaphore(4)
        records.distinctBy { it.product.id }.map { record ->
            async {
                limit.withPermit {
                    val stock = try {
                        val response = apiCall { api.stock(unitId, record.product.id) }
                        if (response.unitProductId != record.id || response.quantity.signum() < 0) throw IOException("Estoque inválido.")
                        response.quantity
                    } catch (exception: IOException) {
                        if (exception is SessionExpiredException || exception is ApiException && exception.status == 401) throw exception
                        null
                    }
                    try {
                        record.price.setScale(2).movePointRight(2).longValueExact()
                        require(record.price.signum() >= 0)
                        require(record.price <= BigDecimal("9999999999.99"))
                    } catch (exception: RuntimeException) {
                        throw IOException("Preço inválido.", exception)
                    }
                    SaleProduct(record, stock)
                }
            }
        }.awaitAll()
    }

    override suspend fun create(request: ProductRequest): ProductDto = apiCall { api.create(request) }

    override suspend fun assign(unitId: String, productId: String, price: BigDecimal): UnitProductDto =
        apiCall { api.assign(unitId, AssignProductRequest(productId, price)) }

    override suspend fun assignment(unitId: String, productId: String): UnitProductDto? = try {
        apiCall { api.assignment(unitId, productId) }
    } catch (exception: ApiException) {
        if (exception.status == 404) null else throw exception
    }

    override suspend fun stockEntry(unitId: String, productId: String, quantity: BigDecimal, reference: String) {
        apiCall { api.stockEntry(unitId, productId, StockEntryRequest("ENTRY", quantity, reference)) }
    }

    override suspend fun entryRecorded(unitId: String, productId: String, quantity: BigDecimal, reference: String): Boolean {
        var page = 0
        do {
            val result = apiCall { api.movements(unitId, productId, page) }
            if (result.items.any { it.reason == reference && it.type == "ENTRY" && it.quantity.compareTo(quantity) == 0 }) return true
            page++
        } while (page < result.totalPages)
        return false
    }
}
