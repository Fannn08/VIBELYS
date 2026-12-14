package com.zann.music.ui.screens.pages

import com.zann.music.core.feature.Feature
import com.zann.music.core.feature.FeatureScreen

/** Sub-pages of artists (more, library songs, library albums); album, artist and playlist pages use their routes. */
object PagesFeature : Feature {
    override val id = "pages"

    override fun screens(): Map<String, FeatureScreen> = ArtistSubPages.all

    override fun onAppStart(context: android.content.Context, graph: com.zann.music.AppGraph) {
        com.zann.music.feature.sync.SyncHooks.aliases = AliasStoreImpl(graph.prefs)
    }
}
