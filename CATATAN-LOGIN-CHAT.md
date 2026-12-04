# Perbaikan login + Chat teman (belum dikompilasi - lihat "Cek saat build")

## 1. Login: kenapa "password salah" padahal benar
Akun VIBELYS disimpan LOKAL di HP (`ProfileStore`, hash PBKDF2). Setelah instal ulang / hapus data / ganti HP, daftar akun lokal
kosong, tapi `login()` dulu langsung menjawab "Username atau password salah" (padahal akunnya hanya tidak ada di HP itu).

Perbaikan:
- `ProfileStore.login()`: kalau tidak cocok di HP, app bertanya ke server (`ServerAuth.verify` -> `POST /v1/auth/login`).
  Yang dikirim hanya rahasia sinkron turunan PBKDF2 (bukan password). Kalau benar, akun lokal dibuat ulang dan langsung masuk.
- Pesan error baru yang jujur: "Akun tidak ditemukan" (`NOT_FOUND`) dan "Tidak bisa tersambung ke server" (`SERVER_UNREACHABLE`).
- Server: `admin-server/src/auth.js` (+ batas 10 salah / 10 menit per username).

Tidak perlu Supabase/Firebase: server Cloudflare Workers + D1 milikmu sudah ada dan cukup.

Catatan: akun yang dulu didaftarkan sebelum "rahasia dari password" dipakai punya rahasia acak di server. Untuk akun seperti itu
login server akan menjawab salah; pakai "Lupa password?" (pemulihan email) sekali, setelah itu aman.

## 2. Chat teman (gaya WhatsApp) + streak ala TikTok
Server (`admin-server/src/chat.js`, tabel `chat_msgs` & `chat_rooms` dibuat otomatis):
- `POST /v1/chat/rooms`, `/v1/chat/messages`, `/v1/chat/send`. Hanya teman (status accepted) yang bisa chat.
- Centang pesan: ✓ terkirim, ✓✓ abu-abu sampai di HP teman, ✓✓ biru dibaca.
- Streak: naik 1 per hari (WIB) kalau KEDUANYA kirim minimal 1 pesan hari itu. Hari terlewat = kembali 0.
  Jam pasir ⏳ muncul kalau streak hampir putus hari ini. Api 🔥 tampil mulai 3 hari (`FLAME_MIN_DAYS`).
- Batas 30 pesan/menit per pengguna, maks 1000 karakter per pesan.

App:
- `data/chat/ChatApi.kt`, `ui/screens/chat/ChatScreens.kt` (daftar obrolan + ruang chat).
- Nama lawan bicara menampilkan centang biru dan tag (DEVELOPER, VIP, dst.) memakai komponen yang sudah ada.
- Pintu masuk: layar Teman -> tombol "💬 Pesan" (dengan jumlah belum dibaca) dan tombol "Chat" di samping nama teman.
- Pesan baru diambil tiap ±2,5 detik selama ruang chat terbuka (polling, tanpa biaya tambahan di Cloudflare gratis).

## 3. Profil tidak lagi "harus buat lagi" setelah masuk
Penyebab: profil (bio, favorit, pin badge, efek pilihan, foto, sampul) disimpan lokal. Di akun baru di HP (instal ulang / HP baru),
profil lokal kosong, lalu sinkron pertama MENGIRIM profil kosong itu ke server dan menimpa data lama.

Perbaikan:
- Akun yang baru dibuat di HP ini (daftar ulang, masuk lewat server, pemulihan password) ditandai `restore_<id>`.
- Sinkron pertama: TIDAK mengirim profil lokal; mengambil `POST /v1/profile/mine` (`admin-server/src/profile.js`), memulihkan bio, sampul pilihan,
  favorit, pin, efek/bingkai/sampul yang dipilih, privasi, lalu mengunduh foto profil + sampul (`ProfileRestore.kt`). Baru setelah itu sinkron normal.
- Server menyimpan salinan lengkap profil di tabel `account_own` (juga untuk profil privat). Hanya pemilik yang bisa membacanya.
- Centang, tag, badge, dan efek dari admin sudah otomatis kembali lewat sinkron seperti biasa.

Batasan: foto profil dipulihkan dari salinan server (192 px). Kalau profil sedang privat, foto/sampul tidak ada di server, jadi tidak bisa dipulihkan.
Profil yang SUDAH telanjur tertimpa kosong di server sebelum update ini tidak bisa dikembalikan (foto/sampul biasanya masih ada).
Library, playlist, dan riwayat putar tetap lokal: pakai Backup.

## Deploy
1. Jalankan ulang workflow "Deploy panel admin" (kode server berubah). Tabel baru dibuat otomatis.
2. Build APK seperti biasa.

## Cek saat build
- `./gradlew :app:compileDebugKotlin` (saya tidak bisa mengompilasi di sini).
- `FriendsApi.call` & `parse` kini `internal` (dipakai `ChatApi`), jalur `chat/...` -> `/v1/chat/...`.
- `UserRow` punya parameter baru `onChat` (sebelum `onOpen`).
- Tidak ada push notification pesan baru (hanya saat app terbuka); bisa ditambah lewat `AccountSyncWorker`.
