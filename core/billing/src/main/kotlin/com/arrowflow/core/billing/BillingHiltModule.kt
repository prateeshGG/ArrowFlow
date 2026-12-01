package com.arrowflow.core.billing

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
public abstract class BillingHiltModule {
    @Binds
    @Singleton
    public abstract fun bindBillingManager(impl: PlayBillingManager): BillingManager
}
