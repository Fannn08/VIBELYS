# VIBELYS 3.0.0 (basis Auvalys 5.0.0) - Tahap 1

Basis kode sekarang Auvalys 5.0.0. Paket `com.auvalys.music` -> `com.zann.music`, modul `engine` -> `com.zann.engine`.
BELUM DIKOMPILASI (Gradle/Android SDK tidak bisa dijangkau dari tempat saya mengerjakan). Build lewat Actions > Debug APK.

## Yang selesai di tahap 1
- applicationId `com.zann.music` (debug: `com.zann.music.debug`, sama seperti VIBELYS), versionCode 93 (VIBELYS 2.1.17 = 92), versionName 3.0.0.
- Nama aplikasi VIBELYS; logo launcher dari VIBELYS (semua varian ikon Auvalys memakai logo VIBELYS dengan latar masing-masing); wordmark splash dan watermark kartu bagikan "VIBELYS".
- Update otomatis lewat server VIBELYS sendiri: `feature/update/VibelysUpdateApi.kt` memanggil `GET <ANALYTICS_URL>/v1/update/latest?vc=<versionCode>` dengan header `x-zann-key`, mengunduh dari `/v1/update/apk/<versi>`. Cek sha256, paket, versi, dan tanda tangan Auvalys tetap dipakai. Server `admin-server` TIDAK berubah.
- Build config: `ANALYTICS_URL` (gradle.properties) dan `ANALYTICS_KEY` (env/`-P`/local.properties; di Actions dari secret `INGEST_KEY`). Rilis ditandatangani keystore VIBELYS (`VYORA_KEYSTORE*`), sama seperti release.yml lama.
- Workflow: `debug.yml`, `release.yml` (tag vX.Y.Z harus sama dengan versionName; kunci pin tetap), `deploy-admin.yml`; `admin-server/` dan `scripts/publish-update.sh` ikut.
- Seal (string terenkripsi): alamat server diarahkan ke server VIBELYS, user agent "VIBELYS".

## Yang BELUM (tahap berikutnya)
- Tahap 2: login VIBELYS menggantikan Akun Auvalys (`feature/account/auvalys`, `feature/social`).
- Tahap 3: teman, chat, Live Room + voice chat dari VIBELYS; Dengar Bersama dan Titik Temu dibuang.
- Tahap 4: Nobar, profil, push FCM, Discord, halaman Tentang ala VIBELYS, migrasi data lama VIBELYS 2.1.17.
- Sampai itu selesai, menu Akun Auvalys / Dengar Bersama / Titik Temu masih tampil tetapi tidak berfungsi (rutenya tidak ada di server VIBELYS). Filter App Link `srv.auvalys.id` di AndroidManifest juga baru dibuang di tahap 3.
- Logo vektor "AuvalysMark" di dalam aplikasi (splash, tentang) masih bentuk Auvalys; diganti di tahap 4 bersama halaman Tentang.

## Perhatian saat update di atas VIBELYS 2.1.17
Database lokal Auvalys berbeda dari VIBELYS (library, playlist, riwayat). Sebelum tahap 4 (migrasi), memasang ini di atas VIBELYS yang datanya penting bisa gagal atau mengosongkan data. Pakai debug (`.debug`) dulu untuk mencoba, atau cadangkan lewat Backup VIBELYS lama.

## Cara rilis update
1. Isi secret GitHub: `INGEST_KEY`, `VYORA_KEYSTORE_BASE64`, `VYORA_KEYSTORE_PASSWORD`, `VYORA_KEY_ALIAS`, `VYORA_KEY_PASSWORD`, `UPDATE_URL`, `UPDATE_ADMIN_TOKEN`.
2. Tambahkan bagian `## 3.0.0` di CHANGELOG.md, buat tag `v3.0.0`. Workflow Release membangun, memverifikasi tanda tangan, dan mengunggah ke server update.
