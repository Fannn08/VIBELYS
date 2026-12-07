package com.zann.music.data.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

/** Lagu yang dipajang di profil. */
data class FavSong(val id: String, val title: String, val artist: String, val thumbnail: String?)

/** Efek tampilan username. Dipilih sendiri, tapi hanya yang sudah diberikan admin yang bisa dipakai. */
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

/** Badge profil. [EARLY] hanya dari admin; sisanya terbuka otomatis dari statistik dengar. */
enum class BadgeKind(val key: String) {
    EARLY("early"), STREAK7("streak7"), STREAK30("streak30"), STREAK100("streak100"), LISTEN10H("listen10h"), SONGS100("songs100"),
    // Badge baru: hanya dari admin.
    CROWN("crown"), DIAMOND("diamond"), SKULL("skull"), GHOST("ghost"), DEVIL("devil"), BOLT("bolt"),
    HEART("heart"), CAT("cat"), ALIEN("alien"), DEV("dev"), DRAGON("dragon"), CLOWN("clown");

    companion object {
        fun fromKey(k: String?): BadgeKind? = entries.firstOrNull { it.key == k }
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

/**
 * Data profil publik satu akun VIBELYS.
 *
 * Bagian yang diatur pengguna: [bio], [bannerPreset], foto, [favorites], [pinned], [effect].
 * Bagian yang HANYA boleh diisi admin (lewat [ProfileExtras.applyAdminGrants], nanti dari server): [verified],
 * [official], [grantedBadges], [grantedEffects], [listenerNo], [rank]. Tidak ada tombol di aplikasi untuk mengubahnya.
 */
/** Tag di samping nama (DEVELOPER, OWNER, ADMIN, STAFF atau nama bebas) dengan warna #RRGGBB. Hanya diberi admin. */
data class ProfileTag(val name: String, val color: String)

data class ProfileData(
    val bio: String = "",
    val bannerPreset: Int = 0,
    val hasAvatar: Boolean = false,
    val hasBanner: Boolean = false,
    /** Sampul kustom berupa video (bukan foto). Berkasnya disimpan sebagai .mp4 di penyimpanan aplikasi. */
    val bannerVideo: Boolean = false,
    val favorites: List<FavSong> = emptyList(),
    val pinned: List<String> = emptyList(),
    val effect: NameEffect = NameEffect.NONE,
    /** Efek profil: cincin animasi di foto profil dan aura yang memancar ke beranda. */
    val fx: ProfileFx = ProfileFx.NONE,
    /** Efek sampul: animasi di atas foto sampul, terpisah dari efek profil. */
    val cfx: ProfileFx = ProfileFx.NONE,
    /** Bingkai foto profil (cincin logam). Eksklusif: hanya dipakai kalau sudah diberikan admin. */
    val frame: AvatarFrame = AvatarFrame.NONE,
    /** Sampul eksklusif beranimasi. Hanya dipakai kalau sudah diberikan admin. */
    val cover: ProfileCover = ProfileCover.NONE,
    /** Privasi: profil terlihat orang lain. Kalau mati, orang lain tidak melihat bio, sampul, foto, favorit, dan statistik. */
    val publicProfile: Boolean = true,
    /** Privasi: teman boleh melihat lagu yang sedang kamu putar. */
    val showListening: Boolean = true,
    val verified: Boolean = false,
    val official: Boolean = false,
    val tags: List<ProfileTag> = emptyList(),
    val checks: Int = 0,
    /** Warna centang verifikasi (#RRGGBB) yang dipilih owner. Kosong = biru bawaan. */
    val checkColor: String = "",
    val grantedBadges: Set<String> = emptySet(),
    val grantedEffects: Set<String> = emptySet(),
    val listenerNo: Int? = null,
    val rank: Int? = null,
    /** API Streak dari owner (null = tidak ada). Hanya diisi server lewat [ProfileExtras.applyFlame]. */
    val flame: FlameGrant? = null,
    /** Akun ini owner menurut server; dipakai hanya untuk menampilkan tombol owner (server tetap memeriksa sendiri). */
    val owner: Boolean = false,
    /** Naik tiap foto diganti, supaya gambar dimuat ulang. */
    val imageVersion: Long = 0L,
) {
    /** Efek profil yang benar-benar dipakai (sampul + avatar): hanya kalau sudah diberikan admin. */
    val activeFx: ProfileFx get() = if (fx != ProfileFx.NONE && fx.grantKey in grantedEffects) fx else ProfileFx.NONE

    /** Efek sampul yang dipakai: hanya kalau sudah diberikan admin. */
    val activeCfx: ProfileFx get() = activeFx

    /** Bingkai yang benar-benar dipakai: hanya kalau sudah diberikan admin. */
    val activeFrame: AvatarFrame get() = if (frame != AvatarFrame.NONE && frame.grantKey in grantedEffects) frame else AvatarFrame.NONE

    /** Sampul eksklusif yang benar-benar dipakai: hanya kalau sudah diberikan admin. */
    val activeCover: ProfileCover get() = if (cover != ProfileCover.NONE && cover.grantKey in grantedEffects) cover else ProfileCover.NONE

    /** Efek nama yang benar-benar dipakai: hanya kalau sudah diberikan admin. */
    val activeEffect: NameEffect get() = if (effect != NameEffect.NONE && effect.key in grantedEffects) effect else NameEffect.NONE
}

object ProfileExtras {
    private const val PREFS = "zann_profile_extras"
    private const val KEY = "data_v1"
    const val MAX_BIO = 160
    const val MAX_FAVORITES = 3
    const val MAX_PINNED = 6
    const val PRESET_COUNT = 8

    private var appContext: Context? = null
    private var prefs: android.content.SharedPreferences? = null

    private val _data = MutableStateFlow(ProfileData())
    val data: StateFlow<ProfileData> = _data.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        appContext = app
        prefs = app.getSharedPreferences(ProfileStore.scoped(PREFS), Context.MODE_PRIVATE)
        _data.value = runCatching { decode(prefs?.getString(KEY, null)) }.getOrDefault(ProfileData())
    }

    fun avatarFile(context: Context): File = File(context.filesDir, "profile_avatar${ProfileStore.loadedSuffix}.jpg")
    fun bannerFile(context: Context): File = File(context.filesDir, "profile_banner${ProfileStore.loadedSuffix}.jpg")
    fun bannerVideoFile(context: Context): File = File(context.filesDir, "profile_banner${ProfileStore.loadedSuffix}.mp4")

    fun setBio(bio: String) = update { it.copy(bio = bio.take(MAX_BIO)) }

    fun setBannerPreset(index: Int) = update {
        // Memilih warna menggantikan foto sampul.
        it.copy(bannerPreset = index.coerceIn(0, PRESET_COUNT - 1), hasBanner = false, bannerVideo = false, imageVersion = it.imageVersion + 1)
    }

    fun setFavorites(list: List<FavSong>) = update { it.copy(favorites = list.distinctBy { s -> s.id }.take(MAX_FAVORITES)) }

    fun setPinned(keys: List<String>) = update { it.copy(pinned = keys.distinct().take(MAX_PINNED)) }

    fun setEffect(effect: NameEffect) = update {
        if (effect == NameEffect.NONE || effect.key in it.grantedEffects) it.copy(effect = effect) else it
    }

    fun setFx(fx: ProfileFx) = update {
        if (fx == ProfileFx.NONE || fx.grantKey in it.grantedEffects) it.copy(fx = fx) else it
    }

    fun setFrame(frame: AvatarFrame) = update {
        if (frame == AvatarFrame.NONE || frame.grantKey in it.grantedEffects) it.copy(frame = frame) else it
    }

    fun setCover(cover: ProfileCover) = update {
        if (cover == ProfileCover.NONE || cover.grantKey in it.grantedEffects) it.copy(cover = cover) else it
    }

    fun setPublicProfile(on: Boolean) = update { it.copy(publicProfile = on) }

    fun setShowListening(on: Boolean) = update { it.copy(showListening = on) }

    fun setCfx(fx: ProfileFx) = update {
        if (fx == ProfileFx.NONE || fx.grantKey in it.grantedEffects) it.copy(cfx = fx) else it
    }

    /** Menyalin foto pilihan ke penyimpanan aplikasi (diperkecil). Mengembalikan true bila berhasil. */
    suspend fun importAvatar(context: Context, uri: Uri): Boolean {
        val ok = importImage(context, uri, avatarFile(context), 640)
        if (ok) update { it.copy(hasAvatar = true, imageVersion = it.imageVersion + 1) }
        return ok
    }

    /** Sampul dari foto atau video. Video disalin apa adanya (dibatasi [MAX_VIDEO_BYTES]); foto diperkecil. */
    suspend fun importBanner(context: Context, uri: Uri): Boolean {
        val isVideo = context.contentResolver.getType(uri)?.startsWith("video/") == true
        val ok = if (isVideo) importVideo(context, uri, bannerVideoFile(context))
        else importImage(context, uri, bannerFile(context), 1440)
        if (ok) update { it.copy(hasBanner = true, bannerVideo = isVideo, imageVersion = it.imageVersion + 1) }
        return ok
    }

    /**
     * Satu-satunya pintu untuk centang biru, badge admin, efek nama, dan peringkat.
     * Dipanggil oleh sinkron server (tahap panel admin); tidak dipanggil dari layar mana pun.
     */
    fun applyAdminGrants(
        verified: Boolean,
        official: Boolean,
        badges: Set<String>,
        effects: Set<String>,
        listenerNo: Int?,
        rank: Int?,
        tags: List<ProfileTag> = emptyList(),
        checks: Int = 0,
        checkColor: String = "",
    ) = update {
        var keptEffect = if (it.effect == NameEffect.NONE || it.effect.key in effects) it.effect else NameEffect.NONE
        // Efek yang baru diberi admin langsung dipakai, supaya langsung "keluar" di profil.
        val fresh = effects - it.grantedEffects
        if (fresh.isNotEmpty()) keptEffect = NameEffect.entries.firstOrNull { e -> e.key in fresh } ?: keptEffect
        // Bingkai eksklusif: cabut kalau tidak lagi diberikan, pakai langsung kalau baru diberikan.
        var keptFrame = if (it.frame == AvatarFrame.NONE || it.frame.grantKey in effects) it.frame else AvatarFrame.NONE
        AvatarFrame.entries.firstOrNull { f -> f != AvatarFrame.NONE && f.grantKey in fresh }?.let { f -> keptFrame = f }
        var keptCover = if (it.cover == ProfileCover.NONE || it.cover.grantKey in effects) it.cover else ProfileCover.NONE
        ProfileCover.entries.firstOrNull { c -> c != ProfileCover.NONE && c.grantKey in fresh }?.let { c -> keptCover = c }
        // Badge baru dari admin langsung disematkan di profil.
        val freshBadges = (badges - it.grantedBadges).filter { k -> BadgeKind.fromKey(k) != null }
        val pinned = (it.pinned + freshBadges).distinct().take(MAX_PINNED)
        it.copy(
            verified = verified, official = official, grantedBadges = badges, grantedEffects = effects,
            listenerNo = listenerNo, rank = rank, effect = keptEffect, frame = keptFrame, cover = keptCover, pinned = pinned, tags = tags, checks = checks, checkColor = checkColor,
        )
    }

    /** API Streak dari owner (server). null = dicabut. Dipanggil sinkron server dan pemulihan cadangan. */
    fun applyFlame(flame: FlameGrant?) = update { if (it.flame == flame) it else it.copy(flame = flame) }

    /** Status owner dari server; hanya memunculkan tombol, bukan hak akses. */
    fun setOwner(owner: Boolean) = update { if (it.owner == owner) it else it.copy(owner = owner) }

    /**
     * Pulihkan pilihan profil dari server (HP baru / instal ulang). Hak admin (centang, tag, badge) TIDAK disentuh:
     * itu datang dari [applyAdminGrants]. Dipanggil setelah hak admin diterapkan, jadi pilihan tersimpan menang atas pilihan otomatis.
     */
    fun applyRestored(o: JSONObject) = update {
        val favArr = o.optJSONArray("favorites")
        val favs = if (favArr == null) emptyList() else (0 until favArr.length()).mapNotNull { i ->
            val f = favArr.optJSONObject(i) ?: return@mapNotNull null
            val id = f.optString("id")
            if (id.isBlank()) null else FavSong(id, f.optString("title"), f.optString("artist"), f.optString("thumbnail").ifBlank { null })
        }
        val pinArr = o.optJSONArray("pinned")
        val pins = if (pinArr == null) emptyList() else (0 until pinArr.length()).map { i -> pinArr.optString(i) }.filter { k -> k.isNotBlank() }
        it.copy(
            bio = o.optString("bio").take(MAX_BIO),
            bannerPreset = o.optInt("banner", 0).coerceIn(0, PRESET_COUNT - 1),
            favorites = favs.distinctBy { f -> f.id }.take(MAX_FAVORITES),
            pinned = pins.distinct().take(MAX_PINNED),
            effect = NameEffect.fromKey(o.optString("effect")),
            fx = ProfileFx.fromKey(o.optString("fx")),
            cfx = ProfileFx.fromKey(o.optString("cfx")),
            frame = AvatarFrame.fromKey(o.optString("frm")),
            cover = ProfileCover.fromKey(o.optString("cvr")),
            publicProfile = o.optBoolean("public", true),
            showListening = o.optBoolean("showl", true),
        )
    }

    /** Tandai foto profil / sampul yang baru diunduh dari server (berkasnya sudah ditulis ke penyimpanan aplikasi). */
    fun applyRestoredMedia(avatar: Boolean, banner: Boolean, bannerVideo: Boolean) = update {
        it.copy(
            hasAvatar = it.hasAvatar || avatar,
            hasBanner = it.hasBanner || banner,
            bannerVideo = if (banner) bannerVideo else it.bannerVideo,
            imageVersion = it.imageVersion + 1,
        )
    }

    /** Dipanggil saat akun dihapus. [suffix] adalah akhiran berkas akun itu. */
    fun deleteFilesFor(context: Context, suffix: String) {
        File(context.filesDir, "profile_avatar$suffix.jpg").delete()
        File(context.filesDir, "profile_banner$suffix.jpg").delete()
        File(context.filesDir, "profile_banner$suffix.mp4").delete()
    }

    @Synchronized
    private fun update(block: (ProfileData) -> ProfileData) {
        val next = block(_data.value)
        _data.value = next
        prefs?.edit()?.putString(KEY, encode(next))?.apply()
    }

    private const val MAX_VIDEO_BYTES = 30L * 1024 * 1024

    private suspend fun importVideo(context: Context, uri: Uri, target: File): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val input = context.contentResolver.openInputStream(uri) ?: return@withContext false
                input.use { src -> target.outputStream().use { dst -> src.copyTo(dst) } }
                if (target.length() <= 0L || target.length() > MAX_VIDEO_BYTES) {
                    target.delete()
                    return@withContext false
                }
                true
            } catch (_: Throwable) {
                target.delete()
                false
            }
        }

    /** Dekode foto. BitmapFactory dulu; kalau format tidak dikenalinya (mis. HEIC di sebagian HP), pakai ImageDecoder. */
    private fun decodeSampled(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) sample *= 2
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
            if (decoded != null) return decoded
        }
        return decodeWithImageDecoder(context, uri, maxDim)
    }

    @android.annotation.TargetApi(android.os.Build.VERSION_CODES.P)
    private fun decodeWithImageDecoder(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) return null
        return runCatching {
            val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
            android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > maxDim) {
                    val f = maxDim.toFloat() / longest
                    decoder.setTargetSize((info.size.width * f).toInt().coerceAtLeast(1), (info.size.height * f).toInt().coerceAtLeast(1))
                }
            }
        }.getOrNull()
    }

    private suspend fun importImage(context: Context, uri: Uri, target: File, maxDim: Int): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val decoded = decodeSampled(context, uri, maxDim) ?: return@withContext false
                val longest = max(decoded.width, decoded.height)
                val bmp = if (longest > maxDim) {
                    val f = maxDim.toFloat() / longest
                    Bitmap.createScaledBitmap(decoded, (decoded.width * f).toInt().coerceAtLeast(1), (decoded.height * f).toInt().coerceAtLeast(1), true)
                } else decoded
                target.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                true
            } catch (_: Throwable) {
                false
            }
        }

    private fun encode(d: ProfileData): String {
        val favs = JSONArray()
        d.favorites.forEach { favs.put(JSONObject().put("i", it.id).put("t", it.title).put("a", it.artist).put("p", it.thumbnail ?: "")) }
        return JSONObject()
            .put("bio", d.bio).put("preset", d.bannerPreset).put("av", d.hasAvatar).put("bn", d.hasBanner).put("bv", d.bannerVideo)
            .put("favs", favs).put("pinned", JSONArray(d.pinned)).put("fx", d.effect.key).put("pfx", d.fx.key).put("cfx", d.cfx.key).put("frm", d.frame.key).put("cvr", d.cover.key).put("pubp", d.publicProfile).put("showl", d.showListening)
            .put("verified", d.verified).put("official", d.official).put("checks", d.checks).put("cc", d.checkColor)
            .put("tags", JSONArray().also { a -> d.tags.forEach { t -> a.put(JSONObject().put("n", t.name).put("c", t.color)) } })
            .put("gb", JSONArray(d.grantedBadges.toList())).put("ge", JSONArray(d.grantedEffects.toList()))
            .put("no", d.listenerNo ?: -1).put("rank", d.rank ?: -1).put("v", d.imageVersion)
            .put("own", d.owner)
            .apply { d.flame?.let { put("fl", it.toJson()) } }
            .toString()
    }

    private fun decode(raw: String?): ProfileData {
        if (raw.isNullOrBlank()) return ProfileData()
        val o = JSONObject(raw)
        fun strings(name: String): List<String> {
            val a = o.optJSONArray(name) ?: return emptyList()
            return (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
        }
        val favArr = o.optJSONArray("favs")
        val favs = if (favArr == null) emptyList() else (0 until favArr.length()).mapNotNull { i ->
            val f = favArr.optJSONObject(i) ?: return@mapNotNull null
            val id = f.optString("i")
            if (id.isBlank()) null else FavSong(id, f.optString("t"), f.optString("a"), f.optString("p").ifBlank { null })
        }
        return ProfileData(
            bio = o.optString("bio"),
            bannerPreset = o.optInt("preset", 0).coerceIn(0, PRESET_COUNT - 1),
            hasAvatar = o.optBoolean("av"),
            hasBanner = o.optBoolean("bn"),
            bannerVideo = o.optBoolean("bv"),
            favorites = favs.take(MAX_FAVORITES),
            pinned = strings("pinned").take(MAX_PINNED),
            effect = NameEffect.fromKey(o.optString("fx")),
            fx = ProfileFx.fromKey(o.optString("pfx")),
            cfx = ProfileFx.fromKey(o.optString("cfx")),
            frame = AvatarFrame.fromKey(o.optString("frm")),
            cover = ProfileCover.fromKey(o.optString("cvr")),
            publicProfile = o.optBoolean("pubp", true),
            showListening = o.optBoolean("showl", true),
            verified = o.optBoolean("verified"),
            official = o.optBoolean("official"),
            checks = o.optInt("checks", 0),
            checkColor = o.optString("cc", ""),
            tags = o.optJSONArray("tags")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { t -> ProfileTag(t.optString("n"), t.optString("c", "#8E8E93")).takeIf { it.name.isNotBlank() } } } } ?: emptyList(),
            grantedBadges = strings("gb").toSet(),
            grantedEffects = strings("ge").toSet(),
            listenerNo = o.optInt("no", -1).takeIf { it > 0 },
            rank = o.optInt("rank", -1).takeIf { it > 0 },
            flame = FlameGrant.fromJson(o.optJSONObject("fl")),
            owner = o.optBoolean("own"),
            imageVersion = o.optLong("v"),
        )
    }
}
