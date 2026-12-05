# Tahap 4: interaksi sosial & notifikasi chat (belum dikompilasi - lihat "Cek saat build")

## 1. Menu profil di room chat
- Ketuk foto profil ATAU nama di header room chat -> popup (`ProfileActionDialog`) dengan dua pilihan:
  - **Lihat Profil** -> `FriendProfileScreen`. Tombol kembali di profil mengembalikan ke room chat yang sama.
  - **Lihat Foto Profil** -> `PhotoViewer` layar penuh. Cubit untuk zoom (1x-5x), geser saat diperbesar,
    **ketuk dua kali = zoom 2,5x / kembali**, ketuk sekali (saat 1x) = tutup. Kalau pengguna belum punya foto: toast.
- Menu titik tiga di room chat juga punya "Lihat profil" dan "Ganti nama kontak".
- Batasan: server hanya menyimpan foto profil ukuran kecil (JPEG <= ~60 KB, `account_avatar`), jadi "resolusi penuh" = ukuran
  yang diunggah pemiliknya ke server. Untuk lebih tajam, server (`friends.js avatarSet`) dan `AccountSync.syncAvatar` perlu diubah.

## 2. Ganti nama kontak (lokal)
- `data/contacts/ContactNames.kt`: SharedPreferences `vibelys_contact_names`, per akun VIBELYS aktif. TIDAK dikirim ke server;
  nama asli akun orang lain tidak berubah.
- Cara mengganti: tekan lama nama di daftar Teman / daftar Pesan, tombol "Ganti nama kontak" di profil teman, atau menu titik tiga room chat.
- Nama kontak tampil di: header room chat (nama asli kecil di bawahnya "@username"), daftar Pesan, daftar Teman, popup profil,
  dan isi notifikasi. Kosongkan / "Kembalikan" untuk memakai nama asli lagi. Maks 30 karakter.

## 3. Notifikasi + suara + deep link
Tiga jenis: pesan chat baru, permintaan pertemanan baru, permintaan pertemanan diterima (plus streak, tetap ada).
- `data/notify/SocialNotifier.kt`: satu pintu.
  - App di latar belakang -> notifikasi sistem bersuara. Channel baru: `vibelys_chat_v1` (suara `res/raw/chat_pop.wav`, "pop" khas chat)
    dan `vibelys_social_v1` (suara `zann_notif.mp3`).
  - App terbuka -> banner in-app (`InAppAlertHost` di `VyoraAppRoot`) + suara; tidak ada notifikasi ganda.
    Pesan dari teman yang room-nya sedang dibuka tidak dibunyikan (`ChatPresence`).
  - Suara in-app mengikuti mode senyap/getar HP.
- `data/notify/DeepLink.kt`: ketuk notifikasi/banner ->
  - pesan baru -> room chat pengirim
  - pertemanan diterima -> room chat teman itu
  - permintaan pertemanan -> halaman Teman (bagian "Permintaan masuk", ada tombol Terima/Tolak)
  - streak -> room chat teman itu
  Alur: Intent -> `MainActivity.onCreate/onNewIntent` -> `DeepLink.pending` -> `VyoraAppRoot` (tutup pemutar penuh, buka Teman)
  -> `FriendsScreen` membuka room/profil tepat. Berfungsi juga saat app baru dibuka dingin.
  PendingIntent tiap pengirim unik (data URI `vibelys://open/...`), jadi ketukan notifikasi pengirim A tidak salah membuka pengirim B.
- `AccountSync` (`handleFriendRequests`, `handleSocialAlerts`) sekarang memanggil `SocialNotifier`.

## Batasan yang perlu kamu tahu
- (Diperbarui) Push instan FCM sudah ditambahkan, lihat `CATATAN-PUSH-FCM.md`. Tanpa FCM diisi, saat app tertutup, notifikasi datang lewat WorkManager tiap ~15 menit (batas Android),
  jadi bisa tertunda. Saat app terbuka: ~8 detik. Untuk notifikasi instan seperti WhatsApp perlu Firebase Cloud Messaging
  + kirim push dari `admin-server` saat ada pesan/permintaan (tidak termasuk di sini).
- Android 13+: izin notifikasi sudah diminta `MainActivity.askForNotifications()`; kalau ditolak, hanya banner in-app + suara yang jalan.
- Suara channel tidak bisa diubah setelah dibuat; kalau mau ganti `chat_pop.wav`, naikkan id channel (`vibelys_chat_v2`).

## Cek saat build
- Saya tidak bisa mengompilasi di sini (tidak ada Android SDK): jalankan `./gradlew :app:compileDebugKotlin`.
- Berkas baru: `data/contacts/ContactNames.kt`, `data/notify/{DeepLink,InAppAlerts,SocialNotifier}.kt`, `ui/components/ContactDialogs.kt`,
  `res/raw/chat_pop.wav`. String baru: `chat_channel`, `social_channel` (values, values-id, values-in).
- Berkas diubah: `AccountSync.kt`, `MainActivity.kt`, `VyoraApp.kt`, `VyoraAppRoot.kt`, `FriendsScreen.kt`, `FriendProfileScreen.kt`,
  `ChatScreens.kt` (`ChatRoomScreen` punya parameter baru `onOpenProfile`), `PhotoViewer.kt` (ketuk dua kali = zoom).
