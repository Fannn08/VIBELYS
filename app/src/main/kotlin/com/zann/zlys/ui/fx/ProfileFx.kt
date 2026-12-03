package com.zann.zlys.ui.fx

import androidx.compose.ui.graphics.Color

/** Animasi profil VIBELYS (dibawa dari versi 2.1.7). */
enum class ProfileFx(val key: String, val label: String, val coverLabel: String) {
    NONE("", "Tanpa animasi", "Tanpa animasi"),
    // 20 Aura Aesthetic baru (halus, estetik, memenuhi layar)
    AURORA("aurora", "Aurora Borealis", "Aurora Borealis"),
    SUNSETHAZE("sunsethaze", "Sunset Haze", "Sunset Haze"),
    LAVENDERDREAM("lavenderdream", "Lavender Dream", "Lavender Dream"),
    MIDNIGHTRAIN("midnightrain", "Midnight Rain", "Midnight Rain"),
    COSMICDUST("cosmicdust", "Cosmic Dust", "Cosmic Dust"),
    GOLDRAIN("goldrain", "Golden Rain", "Golden Rain"),
    EMERALDMIST("emeraldmist", "Emerald Mist", "Emerald Mist"),
    ROSEPETALS("rosepetals", "Rose Petal Storm", "Rose Petal Storm"),
    MOONLIGHT("moonlight", "Moonlight Silver", "Moonlight Silver"),
    FIREFLY("firefly", "Firefly Night", "Firefly Night"),
    SOFTSNOW("softsnow", "Soft Snowfall", "Soft Snowfall"),
    CHERRYGLITCH("cherryglitch", "Cherry Glitch", "Cherry Glitch"),
    OCEANBUBBLE("oceanbubble", "Ocean Bubble", "Ocean Bubble"),
    PURPLEHAZE("purplehaze", "Purple Haze", "Purple Haze"),
    ELECTRICARC("electricarc", "Electric Blue Arc", "Electric Blue Arc"),
    MATCHADRIFT("matchadrift", "Matcha Leaf Drift", "Matcha Leaf Drift"),
    COTTONCANDY("cottoncandy", "Cotton Candy Clouds", "Cotton Candy Clouds"),
    NEONGRID("neongrid", "Neon Grid Pulse", "Neon Grid Pulse"),
    GALAXYSWIRL("galaxyswirl", "Galaxy Swirl", "Galaxy Swirl"),
    DREAMYPEARL("dreamypearl", "Dreamy Pearl Shimmer", "Dreamy Pearl Shimmer"),
    // 15 animasi aura penuh (menggantikan efek profil & efek sampul lama). Satu animasi dipakai di seluruh app:
    // sampul, avatar, kartu profil, dan semua halaman.
    LIQUIDGLASS("liquidglass", "Liquid Glass Neon Aura", "Liquid Glass Neon Aura"),
    GLITCHSPARK("glitchspark", "Dark Cyberpunk Glitch & Sparks", "Dark Cyberpunk Glitch & Sparks"),
    VELVETSMOKE("velvetsmoke", "Velvet Midnight Smoke", "Velvet Midnight Smoke"),
    GOLDDUST("golddust", "Golden Monochrome Dust", "Golden Monochrome Dust"),
    CIRCUIT("circuit", "Cybernetic Circuit Pulse", "Cybernetic Circuit Pulse"),
    CRIMSONFLAME("crimsonflame", "Royal Crimson Flame", "Royal Crimson Flame"),
    FROSTSHARDS("frostshards", "Mystic Frost Shards", "Mystic Frost Shards"),
    VOIDSHADOW("voidshadow", "Void Shadow Aura", "Void Shadow Aura"),
    NEONPULSE("neonpulse", "Neon Cyber Pulse", "Neon Cyber Pulse"),
    STARFIELD("starfield", "Celestial Starfield", "Celestial Starfield"),
    INDIGOSTORM("indigostorm", "Electric Indigo Storm", "Electric Indigo Storm"),
    RAINDROP("raindrop", "Monochrome Raindrop", "Monochrome Raindrop"),
    WARP("warp", "Hyper-Space Warp", "Hyper-Space Warp"),
    SOLARFLARE("solarflare", "Solar Flare Aura", "Solar Flare Aura"),
    SIGNATURE("signature", "Ultimate VIBELYS Signature Aura", "Ultimate VIBELYS Signature Aura"),
    // Seram & garang
    BLOODRAIN("bloodrain", "Hujan Darah", "Hujan Darah"),
    BATSWARM("batswarm", "Kawanan Kelelawar", "Kawanan Kelelawar"),
    GHOSTFOG("ghostfog", "Kabut Hantu Seram", "Kabut Hantu Seram"),
    HELLFIRE("hellfire", "Api Neraka", "Api Neraka"),
    DEMONEYES("demoneyes", "Mata Iblis", "Mata Iblis"),
    SOULS("souls", "Arwah Biru", "Arwah Biru"),
    // Lucu & pink
    PINKHEARTS("pinkhearts", "Hati Pink Manis", "Hati Pink Manis"),
    SAKURAPINK("sakurapink", "Kelopak Sakura Pink", "Kelopak Sakura Pink"),
    CANDYBUBBLE("candybubble", "Gelembung Permen Pink", "Gelembung Permen Pink"),
    PINKSPARKLE("pinksparkle", "Bintang Pink Glitter", "Bintang Pink Glitter"),
    CATPAWS("catpaws", "Jejak Kucing Pink", "Jejak Kucing Pink");

    companion object {
        fun fromKey(k: String?): ProfileFx = entries.firstOrNull { it.key == k && it != NONE } ?: NONE
    }
}

/** Warna tiap animasi. */
fun fxColors(fx: ProfileFx): List<Color> = when (fx) {
    ProfileFx.NONE -> emptyList()
    ProfileFx.LIQUIDGLASS -> listOf(Color(0xFF7CF7FF), Color(0xFFB388FF), Color(0xFFFFFFFF), Color(0xFFFF8AD8))
    ProfileFx.GLITCHSPARK -> listOf(Color(0xFFFF2BD6), Color(0xFF00F0FF), Color(0xFFFFFFFF), Color(0xFF7A00FF))
    ProfileFx.VELVETSMOKE -> listOf(Color(0xFF6C5B9E), Color(0xFF3B2A63), Color(0xFF8E7CC3))
    ProfileFx.GOLDDUST -> listOf(Color(0xFFFFE9A0), Color(0xFFFFC857), Color(0xFFFFFFFF), Color(0xFFD4A017))
    ProfileFx.CIRCUIT -> listOf(Color(0xFF00F0FF), Color(0xFF00FFA3), Color(0xFF3D7BFF))
    ProfileFx.CRIMSONFLAME -> listOf(Color(0xFF8E0E1B), Color(0xFFC81D25), Color(0xFFFF4D2E), Color(0xFF5A0A12))
    ProfileFx.FROSTSHARDS -> listOf(Color(0xFFDFF6FF), Color(0xFF9EDCFF), Color(0xFFFFFFFF), Color(0xFFB9C6FF))
    ProfileFx.VOIDSHADOW -> listOf(Color(0xFF3B1E6E), Color(0xFF1A0B3B), Color(0xFF000000), Color(0xFF5B3A9E))
    ProfileFx.NEONPULSE -> listOf(Color(0xFF00F0FF), Color(0xFFFF2BD6), Color(0xFF7CFFB0))
    ProfileFx.STARFIELD -> listOf(Color(0xFFFFFFFF), Color(0xFFBFD7FF), Color(0xFFFFF3C4))
    ProfileFx.INDIGOSTORM -> listOf(Color(0xFF7C6BFF), Color(0xFF4B3AFF), Color(0xFFB9B2FF))
    ProfileFx.RAINDROP -> listOf(Color(0xFFFFFFFF), Color(0xFFB8BEC8), Color(0xFF8A93A0))
    ProfileFx.WARP -> listOf(Color(0xFFFFFFFF), Color(0xFFC9CED6), Color(0xFF9AA1AC))
    ProfileFx.SOLARFLARE -> listOf(Color(0xFFFF9A3C), Color(0xFFFF5E3A), Color(0xFFFFD27A), Color(0xFFFFF0C2))
    ProfileFx.SIGNATURE -> listOf(Color(0xFFFF8A1F), Color(0xFFB46CFF), Color(0xFFFFFFFF), Color(0xFFFFD36E))
    ProfileFx.BLOODRAIN -> listOf(Color(0xFFB00020), Color(0xFF7A0010), Color(0xFFFF3B3B))
    ProfileFx.BATSWARM -> listOf(Color(0xFF7A4DB8), Color(0xFF3A2160), Color(0xFFB388FF))
    ProfileFx.GHOSTFOG -> listOf(Color(0xFFCFE8D8), Color(0xFF6FA58A), Color(0xFFA8D5BC), Color(0xFFFF2D2D))
    ProfileFx.HELLFIRE -> listOf(Color(0xFFB3150F), Color(0xFFFF3D00), Color(0xFFFF8A00), Color(0xFFFFE08A))
    ProfileFx.DEMONEYES -> listOf(Color(0xFFFF1A1A), Color(0xFFB00000), Color(0xFFFF4D4D), Color(0xFF4A0F5C))
    ProfileFx.SOULS -> listOf(Color(0xFF9FE8FF), Color(0xFFD6F5FF), Color(0xFF7FB6FF), Color(0xFF2979FF))
    ProfileFx.PINKHEARTS -> listOf(Color(0xFFFF6FB5), Color(0xFFFF9ACB), Color(0xFFFFC2DD), Color(0xFFFFFFFF))
    ProfileFx.SAKURAPINK -> listOf(Color(0xFFFFB7D5), Color(0xFFFF8FC0), Color(0xFFFFE0EC))
    ProfileFx.CANDYBUBBLE -> listOf(Color(0xFFFF9ACB), Color(0xFFFFD1E8), Color(0xFFB8F0FF), Color(0xFFFF5FA8))
    ProfileFx.PINKSPARKLE -> listOf(Color(0xFFFF8FD0), Color(0xFFFFC2E8), Color(0xFFFFFFFF), Color(0xFFFF5FB8))
    ProfileFx.CATPAWS -> listOf(Color(0xFFFF8FC0), Color(0xFFFFB3D4), Color(0xFFFFD6E8), Color(0xFFFF5FA8))
    ProfileFx.AURORA -> listOf(Color(0xFF5CFFC6), Color(0xFF3DDCFF), Color(0xFFB07CFF), Color(0xFF9CFFE0))
    ProfileFx.SUNSETHAZE -> listOf(Color(0xFFFF9A5C), Color(0xFFFF5E8A), Color(0xFFB05CFF), Color(0xFFFFD27A))
    ProfileFx.LAVENDERDREAM -> listOf(Color(0xFFC9B3FF), Color(0xFFE6D9FF), Color(0xFF9C86FF), Color(0xFFFFFFFF))
    ProfileFx.MIDNIGHTRAIN -> listOf(Color(0xFF6FA8FF), Color(0xFF3D6BFF), Color(0xFFB9D3FF))
    ProfileFx.COSMICDUST -> listOf(Color(0xFFB9A6FF), Color(0xFF7CE0FF), Color(0xFFFFC2F2), Color(0xFFFFFFFF))
    ProfileFx.GOLDRAIN -> listOf(Color(0xFFFFE08A), Color(0xFFFFC857), Color(0xFFFFF3C4))
    ProfileFx.EMERALDMIST -> listOf(Color(0xFF2CE6A0), Color(0xFF0F9E6E), Color(0xFF8CFFD0), Color(0xFFE0FFF2))
    ProfileFx.ROSEPETALS -> listOf(Color(0xFFFF4D7A), Color(0xFFE01F56), Color(0xFFFF9AB5))
    ProfileFx.MOONLIGHT -> listOf(Color(0xFFDCE6FF), Color(0xFFB5C7F0), Color(0xFFFFFFFF), Color(0xFFFFF6D6))
    ProfileFx.FIREFLY -> listOf(Color(0xFFD6FF5C), Color(0xFFA8FF3D), Color(0xFFFFF59A))
    ProfileFx.SOFTSNOW -> listOf(Color(0xFFFFFFFF), Color(0xFFDCEBFF), Color(0xFFBFD9FF))
    ProfileFx.CHERRYGLITCH -> listOf(Color(0xFFFF2D55), Color(0xFFFF7A9C), Color(0xFF1A0008), Color(0xFFFFFFFF))
    ProfileFx.OCEANBUBBLE -> listOf(Color(0xFF3DE0FF), Color(0xFF3D8BFF), Color(0xFFB8F5FF))
    ProfileFx.PURPLEHAZE -> listOf(Color(0xFFB05CFF), Color(0xFFFF4DD2), Color(0xFF6A2DFF))
    ProfileFx.ELECTRICARC -> listOf(Color(0xFF3DB8FF), Color(0xFF7CF0FF), Color(0xFFFFFFFF))
    ProfileFx.MATCHADRIFT -> listOf(Color(0xFF9CE06A), Color(0xFF5CB84A), Color(0xFFD6F5A8))
    ProfileFx.COTTONCANDY -> listOf(Color(0xFFFFB3DA), Color(0xFFB3E6FF), Color(0xFFE6C9FF), Color(0xFFFFFFFF))
    ProfileFx.NEONGRID -> listOf(Color(0xFFFF2BD6), Color(0xFF00F0FF), Color(0xFF7A5CFF))
    ProfileFx.GALAXYSWIRL -> listOf(Color(0xFF8C7CFF), Color(0xFFFF7CE0), Color(0xFF5CB8FF), Color(0xFFFFFFFF))
    ProfileFx.DREAMYPEARL -> listOf(Color(0xFFFFFFFF), Color(0xFFFFD6EC), Color(0xFFE0D6FF), Color(0xFFFFF0C2))
}
