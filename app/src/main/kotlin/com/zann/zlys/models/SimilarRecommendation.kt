// SimilarRecommendation.kt

package com.zann.zlys.models

import com.music.innertube.models.YTItem
import com.zann.zlys.db.entities.LocalItem

data class SimilarRecommendation(
    val title: LocalItem,
    val items: List<YTItem>,
)
