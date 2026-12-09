package com.checkmate.di

import com.checkmate.text.AndroidStringResolver
import com.checkmate.text.StringResolver
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** L10N-1: string resources for code outside composables. */
@Module
@InstallIn(SingletonComponent::class)
abstract class StringsModule {
    @Binds
    abstract fun bindStringResolver(impl: AndroidStringResolver): StringResolver
}
