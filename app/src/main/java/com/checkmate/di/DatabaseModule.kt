package com.checkmate.di

import android.content.Context
import com.checkmate.data.db.CheckMateDatabase
import com.checkmate.data.db.dao.ContactDao
import com.checkmate.data.db.dao.ItemDao
import com.checkmate.data.db.dao.MateDao
import com.checkmate.data.db.dao.ReceiptDao
import com.checkmate.data.db.dao.SettingsDao
import com.checkmate.data.db.dao.UserDao
import com.checkmate.util.Clock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): CheckMateDatabase =
        CheckMateDatabase.create(context)

    @Provides fun provideReceiptDao(db: CheckMateDatabase): ReceiptDao = db.receiptDao()
    @Provides fun provideItemDao(db: CheckMateDatabase): ItemDao = db.itemDao()
    @Provides fun provideMateDao(db: CheckMateDatabase): MateDao = db.mateDao()
    @Provides fun provideContactDao(db: CheckMateDatabase): ContactDao = db.contactDao()
    @Provides fun provideSettingsDao(db: CheckMateDatabase): SettingsDao = db.settingsDao()
    @Provides fun provideUserDao(db: CheckMateDatabase): UserDao = db.userDao()

    @Provides fun provideClock(): Clock = Clock.System
}
