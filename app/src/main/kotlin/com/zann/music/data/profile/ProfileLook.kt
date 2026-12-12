package com.zann.music.data.profile

/**
 * Efek profil ala Discord: animasi di sampul + cincin avatar. TERPISAH dari efek nama ([NameEffect]).
 * Diberikan admin lewat kunci "pfx_<key>" di daftar efek.
 */
enum class ProfileFx(val key: String, val label: String, val coverLabel: String) {
    NONE("", "Tanpa animasi", "Tanpa animasi"),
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
    SIGNATURE("signature", "Ultimate Zann Signature Aura", "Ultimate Zann Signature Aura"),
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
    CATPAWS("catpaws", "Jejak Kucing Pink", "Jejak Kucing Pink"),
    // 15 animasi baru (fase 3). Hanya bisa diberi owner lewat kunci "pfx_<key>".
    AURORAWAVE("aurorawave", "Aurora Gelombang", "Aurora Gelombang"),
    FIREFLY("firefly", "Kunang-kunang Malam", "Kunang-kunang Malam"),
    SNOWFALL("snowfall", "Salju Lembut", "Salju Lembut"),
    MATRIXRAIN("matrixrain", "Hujan Kode Hijau", "Hujan Kode Hijau"),
    CONFETTI("confetti", "Konfeti Pesta", "Konfeti Pesta"),
    BOBAPOP("bobapop", "Boba Meletup", "Boba Meletup"),
    LAVALAMP("lavalamp", "Lava Lamp Senja", "Lava Lamp Senja"),
    MUSICNOTES("musicnotes", "Not Musik Melayang", "Not Musik Melayang"),
    METEOR("meteor", "Hujan Meteor", "Hujan Meteor"),
    TOXICGAS("toxicgas", "Gas Beracun", "Gas Beracun"),
    ROSEPETALS("rosepetals", "Kelopak Mawar Merah", "Kelopak Mawar Merah"),
    STARDROP("stardrop", "Bintang Jatuh", "Bintang Jatuh"),
    SYNTHWAVE("synthwave", "Synthwave Neon", "Synthwave Neon"),
    JELLYFISH("jellyfish", "Ubur-ubur Neon", "Ubur-ubur Neon"),
    EMERALDFIRE("emeraldfire", "Api Zamrud", "Api Zamrud");

    val grantKey: String get() = "pfx_$key"

    companion object {
        fun fromKey(k: String?): ProfileFx = entries.firstOrNull { it.key == k && it != NONE } ?: NONE
    }
}

/**
 * Bingkai foto profil (cincin logam di sekeliling foto). TERPISAH dari efek profil [ProfileFx].
 * [exclusive] = hanya bisa dipakai kalau diberikan admin lewat kunci "frm_<key>" di daftar efek.
 */
enum class AvatarFrame(val key: String, val label: String, val exclusive: Boolean, val ring: Boolean) {
    NONE("", "Tanpa bingkai", false, true),
    ROSEGOLD("rosegold", "Tembaga Rose Gold", true, true),
    SAKURA_BLOOM("sakurabloom", "Sakura Bloom", true, false),
    // Efek eksklusif 3D: menggelegar, lucu-imut, dan seram-aesthetic.
    STORM("stormring", "Cincin Petir Menggelegar", true, false),
    CUTE("cutebubble", "Gelembung Imut 3D", true, false),
    GOTHIC("gothicbat", "Kelelawar Gotik Aesthetic", true, false),
    GHOST("ghostwisp", "Asap Hantu Seram", true, false);

    val grantKey: String get() = "frm_$key"

    companion object {
        fun fromKey(k: String?): AvatarFrame = entries.firstOrNull { it.key == k && it != NONE } ?: NONE
    }
}

/** Sampul eksklusif beranimasi (menggantikan foto sampul). Hanya dipakai kalau diberikan admin lewat kunci "cvr_<key>". */
enum class ProfileCover(val key: String, val label: String) {
    NONE("", "Sampul biasa"),
    SAKURA("sakura", "Sakura Mekar"),
    THUNDER("thunder", "Badai Menggelegar 3D"),
    CUTE("cute", "Awan Gula-gula Imut 3D"),
    GOTHIC("gothic", "Bulan Gotik Aesthetic 3D"),
    GHOST("ghostfog", "Kabut Hantu Seram"),
    // 10 sampul eksklusif baru (fase 3). Hanya bisa diberi owner lewat kunci "cvr_<key>".
    AURORA("aurora", "Aurora Kutub 3D"),
    OCEAN("ocean", "Laut Senja Bergelombang"),
    GALAXY("galaxy", "Galaksi Spiral 3D"),
    SNOWMOON("snowmoon", "Salju Malam Tenang"),
    NEONCITY("neoncity", "Kota Neon Berhujan"),
    FIREFLYFOREST("fireflyforest", "Hutan Kunang-kunang"),
    VOLCANO("volcano", "Gunung Api Menyala"),
    MATRIX("matrix", "Kode Hijau Jatuh"),
    DEEPSEA("deepsea", "Laut Dalam Bergelembung"),
    ROYALGOLD("royalgold", "Mahkota Emas Mewah");

    val grantKey: String get() = "cvr_$key"

    companion object {
        fun fromKey(k: String?): ProfileCover = entries.firstOrNull { it.key == k && it != NONE } ?: NONE
    }
}

/** Efek tampilan nama; hanya yang diberikan admin yang bisa dipakai. */
enum class NameEffect(val key: String, val label: String? = null) {
    NONE("none"), GRADIENT("gradient"), GLOW("glow"), SHIMMER("shimmer"), RAINBOW("rainbow"), FIRE("fire"), NEON("neon"),
    // Efek baru: serem + lucu. Semuanya hanya bisa diberi admin.
    GLITCH("glitch"), BLOOD("blood"), GHOST("ghost"), TOXIC("toxic"), ICE("ice"), GOLD("gold"),
    JELLY("jelly"), CANDY("candy"), ALIEN("alien"), PUMPKIN("pumpkin"),
    // 10 efek nama baru (5 aesthetic + 5 lucu). Hanya bisa diberi owner/admin.
    AURORA("aurora", "Aurora Malam ✨"), SAKURANAME("sakuraname", "Sakura Lembut 🌸"), GALAXY("galaxy", "Galaksi Ungu 🌌"),
    SUNSET("sunset", "Senja Pastel 🌇"), HOLOGRAM("hologram", "Hologram Pelangi 💿"),
    BUBBLETEA("bubbletea", "Boba Gemas 🧋"), KITTY("kitty", "Kucing Goyang 🐱"), WOBBLE("wobble", "Oleng Pastel 🥴"),
    POPCORN("popcorn", "Popcorn Loncat 🍿"), PIXEL("pixel", "Pixel 8-bit 👾");

    companion object {
        fun fromKey(k: String?): NameEffect = entries.firstOrNull { it.key == k } ?: NONE
    }
}
