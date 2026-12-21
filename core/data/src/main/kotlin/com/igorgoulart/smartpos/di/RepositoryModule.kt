package com.igorgoulart.smartpos.di

import com.igorgoulart.smartpos.data.assistant.AssistantDataSource
import com.igorgoulart.smartpos.data.assistant.AssistantRepository
import com.igorgoulart.smartpos.data.AuthDataSource
import com.igorgoulart.smartpos.data.AuthRepository
import com.igorgoulart.smartpos.data.HomeDataSource
import com.igorgoulart.smartpos.data.HomeRepository
import com.igorgoulart.smartpos.data.products.ProductDataSource
import com.igorgoulart.smartpos.data.products.ProductRepository
import com.igorgoulart.smartpos.data.sales.SalesDataSource
import com.igorgoulart.smartpos.data.sales.SalesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindAssistant(repository: AssistantRepository): AssistantDataSource

    @Binds
    @Singleton
    abstract fun bindAuthDataSource(repository: AuthRepository): AuthDataSource

    @Binds
    @Singleton
    abstract fun bindHomeDataSource(repository: HomeRepository): HomeDataSource

    @Binds
    @Singleton
    abstract fun bindSales(repository: SalesRepository): SalesDataSource

    @Binds
    @Singleton
    abstract fun bindProducts(repository: ProductRepository): ProductDataSource
}
