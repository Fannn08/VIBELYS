# Perubahan versi 2.1.5 (belum dikompilasi - lihat bagian "Cek saat build")

1. Crash sampul video: `LocalVideoBanner` ditulis ulang (TextureView + MediaPlayer, berkas diperiksa dulu, error ditelan,
   dilepas saat dispose/pause, poster bingkai pertama sebagai cadangan). Lihat `ExclusiveCovers.kt` (`SafeBannerVideo`).
2. Efek eksklusif tembus beranda: `FrameWash.kt` kini menangani SEMUA bingkai & sampul eksklusif (sakura, rose gold, badai,
   imut, gotik, hantu). Efek sampul (cfx) juga memenuhi beranda. 8 efek baru: Kembang Api, Prisma, Vaporwave, Kristal Es,
   Api Biru, Disko Neon, Sihir Ungu, Glitter Emas (`ProfileExtras.kt`, `FxEngine.kt`, `ProfileVisuals.kt`,
   dan daftar di `admin-server/src/accounts.js` + `admin.js` - DEPLOY ulang admin-server agar admin bisa memberikannya).
3. Sampul publik: `AccountSync.syncBanner` kini mengunggah foto DAN video (video = poster bingkai pertama), tanpa syarat profil publik.
   Riwayat: `RiwayatScreen.kt` memakai thumbnail.
4. `StatsHubScreen.kt`: tab Statistik | Recap | Top Listener. Route `settings/stats` (dan `settings/recap`, `settings/top_listener`).
5. `YouScreen.kt` = halaman Kamu dengan urutan menu baru (route `settings`).
6. `SettingsScreen` = "Pengaturan" (route `settings/main`) berisi sub-menu `settings/section/{audio|display|language|storage|integrations|privacy}`.

## Cek saat build
- `./gradlew :app:compileDebugKotlin` lalu `:app:testDebugUnitTest` (ScreenshotTest mungkin perlu golden baru karena layout Kamu berubah).
- Server `/v1/banner/set` hanya menerima gambar; video penuh belum bisa dilihat teman (hanya poster) sampai server mendukung unggah video.

## Tambahan (sesi ini, belum dikompilasi)
- Mode lirik baru: `AppSettings.lyricsMode` ("realtime" | "standard"), pilihan di `LyricsSettingsScreen` (grup "Mode lirik"),
  dipakai di `VyoraFullPlayer.kt`. Standar = tanpa sapuan karaoke, tanpa gulir otomatis, tanpa efek skala/buram.
- Label "Sampul efek" di `EditProfileScreen` diganti "Animasi".

## Discord + video sampul (sesi ini, belum dikompilasi)
- `DiscordPresence.kt`: (1) jeda minimal 4,2 dtk antar pembaruan presence (Discord membatasi 5 per 20 dtk; baris lirik tiap ~3 dtk
  sebelumnya bisa memicu putus/offline); pengiriman yang sedang menunggu tidak di-restart lagi (dulu bisa kelaparan);
  (2) setelah lagu berhenti/jeda sesi tetap online 10 menit dengan aktivitas dikosongkan (dulu diputus 1,5 dtk -> Discord offline di antara lagu);
  (3) backoff reconnect maksimum 30 dtk (dulu 60).
- Video sampul terlihat orang lain: admin-server `friends.js` + `index.js` punya `POST /v1/banner/video` (unggah per potongan, maks ~6 MB),
  `GET /v1/banner/video/<user>` dan `banner_video_ver` di profil. Tabel dibuat otomatis (`account_banner_vid`, `account_banner_vmeta`).
  App: `AccountSync.syncBanner` mengunggah video setelah poster, `FriendProfileScreen` memutar lewat `RemoteVideoBanner` (unduh ke cache lalu `LocalVideoBanner`).
  DEPLOY ulang admin-server dulu. Video > 6 MB tetap tampil sebagai poster.
- Perbaikan bug: server memakai `ver | 0` (potong 32-bit) untuk versi sampul/avatar-banner sehingga bisa jadi negatif dan sampul foto teman tak tampil; kini `Number(...)` (hanya banner).

## Animasi (pengganti Sampul Efek & Profil Efek) - sesi ini, belum dikompilasi
- `ProfileFx` kini 15 animasi baru (Liquid Glass, Glitch & Sparks, Velvet Smoke, Gold Dust, Circuit Pulse, Crimson Flame, Frost Shards,
  Void Shadow, Neon Pulse, Starfield, Indigo Storm, Raindrop, Hyper-Space Warp, Solar Flare, Zann Signature). Semua efek lama dihapus
  (kunci lama otomatis dianggap kosong). Satu animasi dipakai di semua tempat (`activeCfx` = `activeFx`).
- `FxEngine.kt`: bentuk partikel baru (SMOKE, GLASS, DUST, SPARK, CIRCUIT, FLAME, SHARD, BOLT, RIPPLE, WARP), bentuk campuran (`alt`),
  gaya 15 animasi; warna di `ProfileVisuals.fxColors`.
- Edit Profil: satu daftar "Animasi"; daftar efek sampul lama dihapus; sampul & bingkai eksklusif 3D tetap ada (bagian "Sampul eksklusif").
- Tembus semua halaman: `GlobalAnimationAura` di `VyoraAppRoot` (kecuali Beranda & Profil yang punya lapisan sendiri).
- Sinkron ke avatar: `UserAvatar(fx, effects)` di daftar teman; server menambah `fx` pada kartu pengguna (`animationKeys` di accounts.js).
- Server: `EFFECTS` & daftar panel admin memakai kunci `pfx_<animasi>` baru; akun OWNER otomatis memegang semua animasi. DEPLOY ulang admin-server.
- Catatan: app tidak punya layar komentar/member room, jadi sinkronisasi di sana belum relevan.
- Tambahan: 11 animasi lagi, jadi 26. Seram: Hujan Darah, Kawanan Kelelawar, Kabut Hantu Seram (mata merah di kabut), Api Neraka, Mata Iblis, Arwah Biru.
  Lucu pink: Hati Pink Manis, Kelopak Sakura Pink, Gelembung Permen Pink, Bintang Pink Glitter, Jejak Kucing Pink.
  Bentuk baru BAT/EYE/PAW; partikel 1,3x lebih padat; aura global 0,42 -> 0,6; bentuk campuran (`alt`) memakai warna aksen terakhir.
