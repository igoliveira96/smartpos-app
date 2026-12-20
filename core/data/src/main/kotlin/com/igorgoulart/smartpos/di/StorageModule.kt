package com.igorgoulart.smartpos.di

import android.content.Context
import com.igorgoulart.smartpos.data.EncryptedSessionStore
import com.igorgoulart.smartpos.data.LocalUnitSelectionStore
import com.igorgoulart.smartpos.data.SessionStore
import com.igorgoulart.smartpos.data.UnitSelectionStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {
    @Provides
    @Singleton
    fun provideSessionStore(@ApplicationContext context: Context): SessionStore = EncryptedSessionStore(context)

    @Provides
    @Singleton
    fun provideUnitSelectionStore(@ApplicationContext context: Context): UnitSelectionStore = LocalUnitSelectionStore(context)
}
