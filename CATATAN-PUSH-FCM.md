# Push instan ala WhatsApp (FCM) - belum dikompilasi / belum diuji di HP

## Kenapa domain & hosting biasa tidak dipakai
Push instan tidak butuh server yang menahan koneksi terus-menerus. Server kamu (Cloudflare Workers `zann-music-admin`) cukup
mengirim satu permintaan HTTP ke Google (FCM) saat ada pesan, dan Google yang membangunkan HP. Jadi hosting cPanel / domain
my.id tidak ikut campur dan tidak perlu diubah. App tetap memakai alamat `workers.dev` di `gradle.properties`.

## Cara kerja
1. App mendaftarkan token FCM ke server (`POST /v1/push/register`, tabel D1 `push_tokens`, dibuat otomatis).
2. Ada pesan chat baru / permintaan pertemanan / permintaan diterima -> server memanggil FCM (`admin-server/src/push.js`).
3. Push ISINYA KOSONG (`{t:"sync"}`), prioritas tinggi (tembus mode hemat daya). Tidak ada isi pesan yang lewat Google.
4. `VibelysMessagingService` membangunkan app -> `AccountSync.sync(force=true)` -> notifikasi bersuara muncul lewat
   `SocialNotifier` (nama kontak lokal, ketuk = langsung ke room chat). Satu jalur, jadi tidak ada notifikasi ganda.
5. Kalau FCM tidak diisi / HP tanpa Google Play Services: semuanya diam, app tetap memakai jalur lama (sinkron saat app terbuka
   ~8 dtk + WorkManager ~15 mnt).

## Yang harus kamu lakukan (sekali saja, bisa dari HP)
1. Buka console.firebase.google.com -> **Create project** (matikan Google Analytics, tidak perlu).
2. Di project itu: ikon roda gigi -> **Project settings** -> tab **General** -> **Add app** -> Android.
   Package name: `com.zann.music`. Boleh lewati langkah download `google-services.json` kalau mau; yang dibutuhkan hanya 4 nilai:
   - **Project ID** (General)
   - **App ID** (General -> Your apps, bentuknya `1:1234567890:android:abc123...`)
   - **Sender ID** = *Project number* (General, angka)
   - **API key** (di `google-services.json` bagian `current_key`, atau Google Cloud Console -> APIs & Services -> Credentials -> "Android key")
3. Tab **Service accounts** -> **Generate new private key** -> file JSON terunduh. Pastikan **Cloud Messaging API (V1)** aktif
   (tab Cloud Messaging; di project baru sudah aktif).
4. GitHub repo -> Settings -> Secrets and variables -> Actions -> buat secret **`FIREBASE_SERVICE_ACCOUNT`** berisi SELURUH isi
   file JSON itu. JANGAN taruh file itu di repo / `gradle.properties`.
5. Tambahkan ke `gradle.properties` (keempat nilai ini boleh publik, sudah ikut masuk APK):
   ```
   FIREBASE_PROJECT_ID=...
   FIREBASE_APP_ID=1:...:android:...
   FIREBASE_API_KEY=AIza...
   FIREBASE_SENDER_ID=1234567890
   ```
6. Jalankan **Actions -> Deploy panel admin** (memasang secret + kode server baru), lalu build APK seperti biasa dan pasang.
7. Tes: login di 2 HP (akun berteman), tutup app di HP B dari recent apps, kirim pesan dari HP A. Notifikasi harus muncul dalam hitungan detik.

## Yang diubah
- Server: `admin-server/src/push.js` (baru), `index.js` (rute `/v1/push/register`, `/v1/push/unregister`, `ctx`), `chat.js`
  (push saat kirim pesan), `friends.js` (push saat permintaan / diterima), `.github/workflows/deploy-admin.yml` (secret baru).
- App: `push/PushRegistrar.kt`, `push/VibelysMessagingService.kt` (baru); `app/build.gradle` (dependency `firebase-messaging:24.1.0`
  + 4 BuildConfig), `AndroidManifest.xml` (service), `VyoraApp.kt`, `AccountSync.kt` (daftarkan token setelah sinkron),
  `FriendsApi.kt` (rute `push/`).
- Tanpa plugin google-services: Firebase dimulai manual dari BuildConfig.

## Catatan & batas
- Perlu Google Play Services di HP penerima (hampir semua HP Android; HP tanpa GMS memakai jalur lama).
- Aplikasi yang di-"Force stop" dari pengaturan tidak menerima push sampai dibuka lagi (aturan Android, sama seperti WhatsApp).
- Beberapa merek (Xiaomi, Oppo, Vivo, Realme) membunuh app latar belakang; kalau push telat, izinkan "Autostart" / "Tanpa batasan baterai" untuk VIBELYS.
- Satu token hanya milik satu akun: kalau ganti akun di HP yang sama, token pindah ke akun yang terakhir sinkron.
- Gratis: FCM tidak berbayar; Cloudflare Workers gratis cukup untuk puluhan ribu push per hari.
- Untuk Android < 13 izin notifikasi otomatis; Android 13+ sudah diminta `MainActivity`.
