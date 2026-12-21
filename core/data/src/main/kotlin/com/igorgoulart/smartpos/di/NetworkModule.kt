package com.igorgoulart.smartpos.di

import com.igorgoulart.smartpos.data.assistant.AssistantApi
import com.igorgoulart.smartpos.data.AuthApi
import com.igorgoulart.smartpos.data.AuthRepository
import com.igorgoulart.smartpos.data.HomeApi
import com.igorgoulart.smartpos.data.Session
import com.igorgoulart.smartpos.data.sales.SalesApi
import com.igorgoulart.smartpos.data.products.ProductsApi
import com.igorgoulart.smartpos.data.remote.AccessTokenInterceptor
import com.igorgoulart.smartpos.data.remote.TokenAuthenticator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideJson(): Json = Json { ignoreUnknownKeys = true }

    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemUTC()

    @Provides
    @Singleton
    @PublicApi
    fun providePublicClient(): OkHttpClient = clientBuilder(20).build()

    @Provides
    @Singleton
    @AuthenticatedApi
    fun provideAuthenticatedClient(interceptor: AccessTokenInterceptor, authenticator: TokenAuthenticator): OkHttpClient =
        clientBuilder(30).addInterceptor(interceptor).authenticator(authenticator).build()

    @Provides
    @Singleton
    @PublicApi
    fun provideAuthRetrofit(@ApiBaseUrl baseUrl: String, @PublicApi client: OkHttpClient, json: Json): Retrofit =
        retrofit(baseUrl, client, json)

    @Provides
    @Singleton
    @AuthenticatedApi
    fun provideAuthenticatedRetrofit(@ApiBaseUrl baseUrl: String, @AuthenticatedApi client: OkHttpClient, json: Json): Retrofit =
        retrofit(baseUrl, client, json)

    @Provides
    @Singleton
    fun provideAuthApi(@PublicApi retrofit: Retrofit): AuthApi = retrofit.create(AuthApi::class.java)

    @Provides
    @Singleton
    fun provideHomeApi(@AuthenticatedApi retrofit: Retrofit): HomeApi = retrofit.create(HomeApi::class.java)

    @Provides
    @Singleton
    fun provideProductsApi(@AuthenticatedApi retrofit: Retrofit): ProductsApi = retrofit.create(ProductsApi::class.java)

    @Provides
    @Singleton
    fun provideSalesApi(@AuthenticatedApi retrofit: Retrofit): SalesApi = retrofit.create(SalesApi::class.java)

    @Provides
    @Singleton
    fun provideAssistantApi(
        @ApiBaseUrl baseUrl: String,
        @AuthenticatedApi client: OkHttpClient,
        json: Json
    ): AssistantApi {
        val assistantClient = client.newBuilder()
            .readTimeout(90, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .build()
        return retrofit(baseUrl, assistantClient, json).create(AssistantApi::class.java)
    }

    @Provides
    fun provideSessions(repository: AuthRepository): StateFlow<Session?> = repository.session

    private fun clientBuilder(timeout: Long): OkHttpClient.Builder = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(timeout, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Accept", "application/json").build())
        }

    private fun retrofit(baseUrl: String, client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json; charset=utf-8".toMediaType()))
        .build()
}
