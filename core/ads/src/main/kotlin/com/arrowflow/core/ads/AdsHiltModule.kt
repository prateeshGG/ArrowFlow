package com.arrowflow.core.ads

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
public abstract class AdsHiltModule {
    @Binds
    @Singleton
    public abstract fun bindAdsManager(impl: AdMobAdsManager): AdsManager
}
