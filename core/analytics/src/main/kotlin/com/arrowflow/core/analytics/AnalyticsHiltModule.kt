package com.arrowflow.core.analytics

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
public abstract class AnalyticsHiltModule {
    @Binds
    @Singleton
    public abstract fun bindAnalyticsTracker(impl: FirebaseAnalyticsTracker): AnalyticsTracker

    @Binds
    @Singleton
    public abstract fun bindRemoteConfigProvider(impl: FirebaseRemoteConfigProvider): RemoteConfigProvider
}
