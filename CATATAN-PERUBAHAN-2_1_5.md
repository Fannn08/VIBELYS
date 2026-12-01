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
