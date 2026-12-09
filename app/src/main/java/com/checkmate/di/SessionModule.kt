package com.checkmate.di

import com.checkmate.data.session.DataStoreSession
import com.checkmate.data.session.Session
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class SessionModule {
    @Binds
    abstract fun bindSession(impl: DataStoreSession): Session
}
