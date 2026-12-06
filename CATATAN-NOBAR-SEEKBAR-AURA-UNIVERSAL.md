# VIBELYS 2.1.17: seekbar nobar, foto + aura di chat, tautan video universal

Versi tidak diubah (2.1.17 / versionCode 92). Tidak ada dependency Gradle baru. Kode BELUM dikompilasi (tidak ada Android SDK di lingkungan kerja); hanya tes server yang dijalankan.

## A. Seekbar ala YouTube (`WatchSeekBar.kt`, `WatchSection.kt`, `WatchTime.kt`)
- Garis dasar, garis penyangga (yang sudah terunduh), garis putar aksen, kenop yang membesar saat digeser.
- Kiri = waktu berjalan, kanan = durasi total, format `mm:ss` (video >= 1 jam: `h:mm:ss`). Durasi belum diketahui: `--:--`.
- Posisi dibaca 4x/detik dari pemutar. Penonton melihat posisi real-time (pemutar mereka disinkronkan ke Host).
- Host: ketuk / geser untuk pindah posisi. Selama digeser, waktu di kiri menampilkan posisi tujuan; perintah seek dikirim SEKALI saat jari diangkat (`vm.hostSeekTo`), jadi server tidak dibanjiri perintah.
- Penonton: seekbar hanya tampil (tanpa kenop, tidak bisa disentuh). Ini disengaja: server menolak perintah nobar dari non-Host (`not_host`) dan `WatchSync` selalu menarik penonton ke posisi Host, jadi geseran penonton akan dibatalkan dalam hitungan detik.
- Siaran langsung (HLS live) tidak punya durasi: tampil lencana "LANGSUNG", tanpa seekbar dan tanpa tombol mundur/maju 10 detik.
- Aksesibilitas: TalkBack membaca "mm:ss dari mm:ss"; Host bisa mengatur posisi lewat aksi progres.

## B. Foto profil + bingkai + aura di chat (`ChatBubbleItem.kt`, `StyledAvatar.kt`, `MemberStyles.kt`, `LiveRoomScreen.kt`)
- Tiap pesan menampilkan foto pengirim di samping gelembung (pesan orang lain: kiri; pesan sendiri: kanan), dengan bingkai dan aura yang sedang aktif.
- "Aktif" memakai aturan yang sama dengan halaman profil: dipilih pemiliknya DAN sudah diberikan admin (`pfx_*` / `frm_*`). Profil privat: tanpa aura, bingkai, dan foto dari profil.
- Server room hanya mengirim versi foto tiap anggota. Aura dan bingkai diambil lewat `FriendsApi.profile` SEKALI per pengirim, disimpan 10 menit; gagal dicoba lagi tiap 60 detik (gaya lama tetap dipakai); maks 3 permintaan sekaligus, maks 200 pengguna di cache. Selama belum dimuat, foto tampil tanpa efek.
- Catatan biaya: `friends/profile` juga mengembalikan daftar teman (sampai 200), jadi lebih berat daripada yang dibutuhkan. Pilihan yang lebih hemat: tambah `fx`, `frm`, dan efek yang diberikan ke `roomView` di `admin-server/src/room.js`, lalu baca dari `RoomMember`. Itu perubahan server + model; belum dilakukan.
- Aura beranimasi untuk tiap pesan yang terlihat. Kalau di HP lama terasa berat, batasi animasi ke pesan terbaru tiap pengirim di `ChatBubbleItem`.

## C. Tautan video universal (`WatchModels.kt`, `DirectStreamProbe.kt`, `ExoWatchPlayer.kt`, `admin-server/src/room.js`)
- Diterima: https publik, port 443, tanpa user:password, bukan host YouTube, ekstensi apa pun KECUALI yang jelas bukan video (html, gambar, arsip, program, dokumen) dan tautan tanpa ekstensi (stream). Aturan klien dan server sama persis.
- Cara putar: `.m3u8` (termasuk live) lewat modul HLS; `.mp4 .mov .webm .mkv .ts .3gp .flv` dan audio lewat sumber progresif (format dikenali dari isi berkas); tautan tanpa ekstensi diperiksa dulu (GET Range 1 KB: Content-Type dan awal isi). Halaman HTML ditolak dengan "Video tidak bisa dimuat". Gagal memeriksa karena jaringan: tetap dicoba diputar.
- Tidak didukung: DASH `.mpd` / Smooth Streaming (butuh `media3-exoplayer-dash`, belum ada), `http://` biasa (Android memblokir cleartext), port selain 443, halaman web pemutar (Vimeo, Facebook, TikTok, Drive, dll. bukan tautan video langsung). Format yang tidak didukung Media3 (mis. `.avi`, `.wmv`) lolos validasi tetapi gagal diputar ("Video gagal diputar"), begitu juga `.mov`/`.mkv` dengan kodek yang tidak didukung HP.
- SERVER HARUS DI-DEPLOY ULANG (`room.js` berubah). Tanpa itu server lama menolak format baru dengan `invalid_source`.

## Berkas
Baru: `data/room/watch/WatchTime.kt`, `data/room/watch/DirectStreamProbe.kt`, `data/room/MemberStyles.kt`, `ui/components/StyledAvatar.kt`, `ui/screens/room/WatchSeekBar.kt`, `ui/screens/room/ChatBubbleItem.kt`, tes `WatchUniversalLinkTest.kt`, `MemberStylesTest.kt`.
Diubah (utuh): `WatchModels.kt`, `WatchPlayer.kt` (`isLive`, `bufferedMs()` dengan implementasi bawaan, jadi pemutar tiruan lama tetap valid), `ExoWatchPlayer.kt`, `WatchSection.kt`, `LiveRoomScreen.kt` (`ChatBubble` privat diganti `ChatBubbleItem`, pesan "tautan tidak didukung" diperbarui), `admin-server/src/room.js`, `admin-server/test/watch.test.mjs`.

## Status pengujian
- Dijalankan: `node --no-warnings admin-server/test/{room,voice,watch,chat,contract}.test.mjs` semua lulus (watch.test.mjs sudah ditambah kasus format baru dan penolakan).
- Belum dijalankan: kompilasi Kotlin, tes JUnit (`WatchUniversalLinkTest`, `MemberStylesTest`, `WatchSyncTest` yang ada), uji di HP. Jalankan:
  `./gradlew :app:compileDebugKotlin` lalu `:app:testDebugUnitTest --tests "*WatchUniversalLinkTest" --tests "*MemberStylesTest" --tests "*WatchSyncTest"`.
- Uji di HP: Host geser seekbar (penonton ikut < 3 dtk), tautan `.mov`, `.mkv`, `.m3u8` live, tautan tanpa ekstensi, tautan halaman web (harus gagal rapi), chat dengan pengirim beraura dan berbingkai, pengirim berprofil privat, pengirim yang sudah keluar room.
