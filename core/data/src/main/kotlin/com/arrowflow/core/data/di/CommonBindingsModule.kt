package com.arrowflow.core.data.di

import com.arrowflow.core.common.coroutines.DefaultDispatcherProvider
import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.common.moderation.DefaultProfanityFilter
import com.arrowflow.core.common.moderation.ProfanityFilter
import com.arrowflow.core.common.time.SystemTimeProvider
import com.arrowflow.core.common.time.TimeProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
public abstract class CommonBindingsModule {
    @Binds
    @Singleton
    public abstract fun bindTimeProvider(impl: SystemTimeProvider): TimeProvider

    @Binds
    @Singleton
    public abstract fun bindDispatcherProvider(impl: DefaultDispatcherProvider): DispatcherProvider

    @Binds
    @Singleton
    public abstract fun bindProfanityFilter(impl: DefaultProfanityFilter): ProfanityFilter
}
