package com.zann.music.feature.island

import android.content.Context
import com.zann.music.AppGraph
import com.zann.music.core.feature.Feature
import com.zann.music.core.feature.SettingsPage

/** Dynamic Island (spec 18): a floating overlay pill over other apps while music plays. */
object IslandFeature : Feature {
    override val id = "island"

    override fun onAppStart(context: Context, graph: AppGraph) {
        IslandController.start(context, graph)
    }

    override fun settingsPages(): List<SettingsPage> = listOf(IslandSettings.page())
}
