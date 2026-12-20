package com.igorgoulart.smartpos

import com.igorgoulart.smartpos.data.AuthApi
import com.igorgoulart.smartpos.data.AuthRepository
import com.igorgoulart.smartpos.data.HomeApi
import com.igorgoulart.smartpos.data.products.ProductsApi
import com.igorgoulart.smartpos.data.remote.AccessTokenInterceptor
import com.igorgoulart.smartpos.data.remote.TokenAuthenticator
import com.igorgoulart.smartpos.di.NetworkModule
import okhttp3.OkHttpClient

object TestNetwork {
    fun authApi(baseUrl: String): AuthApi = NetworkModule.provideAuthApi(
        NetworkModule.provideAuthRetrofit(baseUrl, NetworkModule.providePublicClient(), NetworkModule.provideJson())
    )

    fun authenticatedClient(baseUrl: String, repository: AuthRepository): OkHttpClient =
        NetworkModule.provideAuthenticatedClient(AccessTokenInterceptor(repository, baseUrl), TokenAuthenticator(repository))

    fun homeApi(baseUrl: String, repository: AuthRepository? = null): HomeApi = NetworkModule.provideHomeApi(
        NetworkModule.provideAuthenticatedRetrofit(
            baseUrl,
            if (repository == null) NetworkModule.providePublicClient() else authenticatedClient(baseUrl, repository),
            NetworkModule.provideJson()
        )
    )
    fun salesApi(baseUrl: String): com.igorgoulart.smartpos.data.sales.SalesApi = NetworkModule.provideSalesApi(
        NetworkModule.provideAuthenticatedRetrofit(baseUrl, NetworkModule.providePublicClient(), NetworkModule.provideJson())
    )

    fun productsApi(baseUrl: String): ProductsApi = NetworkModule.provideProductsApi(
        NetworkModule.provideAuthenticatedRetrofit(baseUrl, NetworkModule.providePublicClient(), NetworkModule.provideJson())
    )
}
