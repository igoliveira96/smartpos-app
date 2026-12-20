package com.igorgoulart.smartpos.data.sales

import com.igorgoulart.smartpos.data.products.ProductPage
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface SalesApi {
    @GET("api/v1/payment-methods")
    suspend fun methods(@Query("page") page: Int, @Query("size") size: Int = 100): ProductPage<PaymentMethodDto>

    @GET("api/v1/units/{unitId}/sales")
    suspend fun list(@Path("unitId") unitId: String, @Query("page") page: Int, @Query("size") size: Int = 20): ProductPage<SaleSummaryDto>

    @GET("api/v1/units/{unitId}/sales/{saleId}")
    suspend fun get(@Path("unitId") unitId: String, @Path("saleId") saleId: String): SaleDto

    @POST("api/v1/units/{unitId}/sales")
    suspend fun create(@Path("unitId") unitId: String, @Body request: CreateSaleRequest): SaleDto

    @POST("api/v1/units/{unitId}/sales/{saleId}/complete")
    suspend fun complete(@Path("unitId") unitId: String, @Path("saleId") saleId: String, @Body request: CompleteSaleRequest): SaleDto

    @POST("api/v1/units/{unitId}/sales/{saleId}/cancel")
    suspend fun cancel(@Path("unitId") unitId: String, @Path("saleId") saleId: String, @Body request: ReverseSaleRequest): SaleDto

    @POST("api/v1/units/{unitId}/sales/{saleId}/refund")
    suspend fun refund(@Path("unitId") unitId: String, @Path("saleId") saleId: String, @Body request: ReverseSaleRequest): SaleDto
}
