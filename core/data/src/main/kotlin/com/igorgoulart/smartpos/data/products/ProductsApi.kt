package com.igorgoulart.smartpos.data.products

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface ProductsApi {
    @GET("api/v1/units/{unitId}/products")
    suspend fun unitProducts(@Path("unitId") unitId: String, @Query("page") page: Int, @Query("size") size: Int = 100): ProductPage<UnitProductDto>

    @POST("api/v1/products")
    suspend fun create(@Body request: ProductRequest): ProductDto

    @POST("api/v1/units/{unitId}/products")
    suspend fun assign(@Path("unitId") unitId: String, @Body request: AssignProductRequest): UnitProductDto

    @GET("api/v1/units/{unitId}/products/{productId}")
    suspend fun assignment(@Path("unitId") unitId: String, @Path("productId") productId: String): UnitProductDto

    @GET("api/v1/units/{unitId}/products/{productId}/stock")
    suspend fun stock(@Path("unitId") unitId: String, @Path("productId") productId: String): StockDto

    @POST("api/v1/units/{unitId}/products/{productId}/stock/movements")
    suspend fun stockEntry(@Path("unitId") unitId: String, @Path("productId") productId: String, @Body request: StockEntryRequest)

    @GET("api/v1/units/{unitId}/products/{productId}/stock/movements")
    suspend fun movements(@Path("unitId") unitId: String, @Path("productId") productId: String, @Query("page") page: Int, @Query("size") size: Int = 100): ProductPage<StockMovementDto>
}
