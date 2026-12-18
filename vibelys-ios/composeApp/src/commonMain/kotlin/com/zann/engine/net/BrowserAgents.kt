package com.zann.engine.net

/**
 * The browser-like user agent the engine sends to YouTube's web clients. On Android these strings are sealed inside the app; on
 * the iPhone the screen puts a [source] in at start (a plain Chrome string). Until then, [GENERIC] is used.
 */
object BrowserAgents {
    const val GENERIC = "Mozilla/5.0"

    const val CHROME_140 = "ua.chrome140"

    const val CHROME_142 = "ua.chrome142"

    var source: (String) -> String? = { null }

    private fun of(name: String): String = source(name)?.takeIf { it.isNotBlank() } ?: GENERIC

    val chrome140: String get() = of(CHROME_140)

    val chrome142: String get() = of(CHROME_142)
}
