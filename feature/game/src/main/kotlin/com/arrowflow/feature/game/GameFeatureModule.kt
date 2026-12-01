package com.arrowflow.feature.game

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for puzzle board renderer and tactile/audio feedback.
 */
@Module
@InstallIn(SingletonComponent::class)
public abstract class GameFeatureModule {
    @Binds
    @Singleton
    public abstract fun bindGameFeedback(impl: AndroidGameFeedback): GameFeedback

    public companion object {
        @Provides
        @Singleton
        public fun provideBoardRenderer(): BoardRenderer = ComposeCanvasBoardRenderer()
    }
}
