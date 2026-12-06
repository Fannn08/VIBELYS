# Fase 3: 10 sampul eksklusif, 15 animasi, warna centang/tag bebas, badge 3D, 5 notifikasi (belum dikompilasi - cek saat build)

Tidak ada Kotlin/Gradle di tempat saya bekerja, jadi aplikasi BELUM dikompilasi dan tes BELUM dijalankan. Server (JS) sudah dicek sintaksnya.

## 1. 15 animasi baru + 10 sampul baru (hanya owner yang bisa memberi)
Animasi (kunci `pfx_<key>`): Aurora Gelombang, Kunang-kunang Malam, Salju Lembut, Hujan Kode Hijau, Konfeti Pesta, Boba Meletup,
Lava Lamp Senja, Not Musik Melayang, Hujan Meteor, Gas Beracun, Kelopak Mawar Merah, Bintang Jatuh, Synthwave Neon, Ubur-ubur Neon, Api Zamrud.
Sampul (kunci `cvr_<key>`): Aurora Kutub 3D, Laut Senja Bergelombang, Galaksi Spiral 3D, Salju Malam Tenang, Kota Neon Berhujan,
Hutan Kunang-kunang, Gunung Api Menyala, Kode Hijau Jatuh, Laut Dalam Bergelembung, Mahkota Emas Mewah.
- Animasi masuk ke FxEngine yang sama (sampul, avatar, kartu profil, Beranda). Sampul baru juga memancar ke Beranda lewat FrameWash.
- Daftar "Animasi" dan "Sampul eksklusif" di Edit Profil otomatis menampilkan semuanya (terkunci sampai diberikan).
- Server: panel admin mengizinkan `pfx_` dan `cvr_` HANYA untuk role owner (admin/staf yang mencoba mengubahnya ditolak 403).
  Akun owner otomatis memegang semua `pfx_` (seperti sebelumnya); `cvr_` tetap diberikan manual.
Cara beri: panel owner -> pilih akun -> "Efek nama" (chip Animasi:/Sampul:) -> centang -> Simpan.

## 2. Warna centang & tag nama (owner yang pilih)
- Panel owner -> pilih akun: "Warna centang (bebas)" (pemilih warna + tombol "Biru bawaan"), dan pemilih warna untuk SETIAP tag yang sudah ada.
- Warna centang tampil di profil sendiri, profil teman, daftar teman, dan chat. Kolom `check_color` dibuat otomatis di tabel `account_tags`.
- Hanya owner yang boleh mengubah warna centang (admin lain ditolak 403). Warna tag lama sudah bisa dipilih per tag; sekarang dari panel juga bisa diubah.

## 3. Badge 3D
`BadgeCircle` digambar ulang sebagai medali 3D: cincin logam bersudut, muka cembung bersinar dari kiri-atas, ikon timbul dengan bayangan,
kilau cermin + kilau menyapu, bayangan jatuh, dan miring pelan (rotasi 3D). Badge yang belum didapat tampil abu-abu dan tidak miring.

## 4. Lima notifikasi baru
1. Pesan baru (teks / foto / pesan suara) - satu notifikasi per pengirim dengan pratinjau; tidak muncul saat aplikasi terbuka.
2. Permintaan pertemananmu diterima.
3. Hadiah baru dari owner (animasi, sampul, bingkai, efek nama, badge, warna centang baru).
4. Streak chat hampir putus (sore hari >= jam 18, kamu belum kirim pesan hari itu; sekali sehari per teman).
5. Streak chat naik tonggak (3, 7, 14, 30, 50, 100, 200, 365 hari).
(Permintaan pertemanan masuk dan siaran owner sudah punya notifikasi sejak dulu.)
Server: `admin-server/src/alerts.js` (baru), dipanggil dari `/v1/sync` -> field `alerts`. Aplikasi yang memutuskan mana yang baru (disimpan per akun).
Sinkron pertama setelah update hanya mencatat keadaan, jadi tidak ada banjir notifikasi lama.
Ketuk notifikasi membuka halaman Teman (belum langsung ke room chat tertentu).
Batasan: notifikasi latar belakang memakai sinkron berkala 15 menit (WorkManager), jadi bisa tertunda; push instan butuh FCM (tidak ada di proyek ini).

## File yang berubah
Server: admin-server/src/accounts.js, admin.js, index.js, alerts.js (baru)
App: data/profile/ProfileExtras.kt, data/profile/AccountSync.kt, data/friends/FriendsApi.kt, ui/components/FxEngine.kt,
ui/components/ExclusiveCoversTheme.kt (baru), ui/components/SakuraCover.kt, ui/components/FrameWash.kt,
ui/screens/profile/ProfileVisuals.kt, ProfileScreen.kt, EditProfileScreen.kt, ui/screens/friends/FriendProfileScreen.kt, FriendsScreen.kt, ui/screens/chat/ChatScreens.kt
Tes baru: app/src/test/kotlin/com/zann/music/Fase3Test.kt

## Deploy
1. Jalankan ulang workflow "Deploy panel admin" (kolom check_color dibuat otomatis, data lama aman).
2. Build APK.
## Cek saat build
./gradlew :app:compileDebugKotlin lalu ./gradlew :app:testDebugUnitTest
Titik yang paling mungkin perlu dibetulkan kalau error: ExclusiveCoversTheme.kt (Canvas), BadgeCircle di ProfileVisuals.kt, handleSocialAlerts di AccountSync.kt.
