package com.kaoyan.bell.core.di

import android.content.Context
import com.kaoyan.bell.core.data.AppDatabase
import com.kaoyan.bell.core.data.BellGroupDao
import com.kaoyan.bell.core.data.BellSlotDao
import com.kaoyan.bell.core.data.GroupRepository
import com.kaoyan.bell.core.data.GroupRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        AppDatabase.getInstance(context)

    @Provides
    fun provideGroupDao(db: AppDatabase): BellGroupDao = db.bellGroupDao()

    @Provides
    fun provideSlotDao(db: AppDatabase): BellSlotDao = db.bellSlotDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindGroupRepository(impl: GroupRepositoryImpl): GroupRepository
}
