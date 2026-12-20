package com.igorgoulart.smartpos.di

import com.igorgoulart.smartpos.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object EndpointModule {
    @Provides
    @ApiBaseUrl
    fun provideBaseUrl(): String = BuildConfig.API_BASE_URL
}
