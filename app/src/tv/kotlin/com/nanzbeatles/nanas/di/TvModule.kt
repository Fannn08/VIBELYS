/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas.di

import android.content.Context
import com.nanzbeatles.nanas.db.MusicDatabase
import com.nanzbeatles.nanas.spotify.ProviderRegistry
import com.nanzbeatles.nanas.spotify.SpotifyAuthManager
import com.nanzbeatles.nanas.spotify.SpotifySyncManager
import com.nanzbeatles.nanas.utils.SyncUtils
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * TV-specific DI module.
 *
 * Provides dependencies that are needed by the TV flavor but may not be
 * available in the main DI graph (e.g., SyncUtils).
 */
@Module
@InstallIn(SingletonComponent::class)
object TvModule {
    @Provides
    @Singleton
    fun provideSyncUtils(
        @ApplicationContext context: Context,
        database: MusicDatabase,
        spotifyAuthManager: SpotifyAuthManager,
        spotifySyncManager: SpotifySyncManager,
        providerRegistry: ProviderRegistry,
    ): SyncUtils = SyncUtils(
        context,
        database,
        spotifyAuthManager,
        spotifySyncManager,
        providerRegistry,
    )
}
