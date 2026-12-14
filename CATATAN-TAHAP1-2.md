# VIBELYS - Tahap 1 + Tahap 2 (digabung)

Taruh file-file ini di atas source 3.0.1 (sudah termasuk semua perubahan Tahap 1). Timpa semua file; path sama dengan di repo. Chat dan Dynamic Island TIDAK disentuh.

## File baru
- app/src/main/kotlin/com/zann/music/ui/components/DiscordFrames.kt   (gambar 10 bingkai)
- app/src/main/kotlin/com/zann/music/ui/components/DiscordCovers.kt   (gambar 10 sampul)
- app/src/test/kotlin/com/zann/music/feature/vsocial/VsCatalogTest.kt

## File berubah (timpa)
- app/src/main/kotlin/com/zann/music/data/profile/ProfileLook.kt      (katalog: enum + ProfileCatalog)
- app/src/main/kotlin/com/zann/music/ui/components/AvatarFrame.kt     (kanvas lebar + sambung ke DiscordFrames)
- app/src/main/kotlin/com/zann/music/ui/components/FrameWash.kt       (wash bingkai/sampul baru)
- app/src/main/kotlin/com/zann/music/feature/vsocial/VsProfile.kt     (pemilih; BASIS = versi Tahap 1)
- app/src/main/res/values/strings_vsocial.xml, values-en/strings_vsocial.xml (BASIS = versi Tahap 1; +3 string)
- admin-server/src/accounts.js, admin.js                              (daftar kunci; deploy ulang Worker kalau mau dipakai di panel admin)

## Bingkai (kunci)  neonhalo glassring circuitring voideclipse crimsonthorn frostcrystal auroraorbit starhalo prismring emberring
## Sampul (kunci)   twilightpeak glasswave cybergrid blackhole sakuranight crimsonmoon icecave stargazer holoprism lavendermist

Aturan kunci dari server: huruf kecil a-z saja, maks 20 karakter (kalau tidak, teman melihatnya kosong).
Belum dikompilasi (SDK Android tidak ada di sini). Jalankan: ./gradlew :app:testDebugUnitTest --tests "*VsCatalogTest" "*VsLookTest"
