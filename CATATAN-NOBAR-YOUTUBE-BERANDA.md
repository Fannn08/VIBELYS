# VIBELYS 2.1.17: Nobar Bagian 1, Beranda YouTube (Home Feed + Search)

Versi aplikasi tidak diubah (2.1.17 / versionCode 92). Server (`room.js`) tidak diubah.

## Yang berubah
Tombol **Nobar** (Host, belum ada video) dan tombol **Ganti** (Host, sedang nobar) di `WatchSection` sekarang membuka
**Beranda YouTube** layar penuh. Dialog "Tempel tautan video" sudah dihapus dari UI.

| Berkas | Status | Isi |
|---|---|---|
| `data/youtube/YtVideoFeed.kt` | baru | Model `YtVideo`, `YtFeedPage`, `YtCategory`; `YtCategories` (Semua, Langsung, Musik, Gaming, Berita, Olahraga, Film & TV, Komedi, Teknologi, Masak, Belajar); `YtFormat` (durasi, jumlah tonton "1,3 jt x ditonton", baris info); `YtVideoFeed` (home, kategori, cari, halaman berikutnya, saran ketikan, cache 5 menit) |
| `ui/screens/room/YouTubeHomeViewModel.kt` | baru | State layar, kategori, pencarian, debounce saran 250 ms, muat-lagi, pembuangan hasil basi |
| `ui/screens/room/YouTubeHomeScreen.kt` | baru | `YouTubeHomeDialog` (dialog layar penuh) + `YouTubeHomeScreen`: kolom cari, chip kategori, kartu video, kerangka pemuatan, keadaan galat/kosong |
| `ui/screens/room/WatchSection.kt` | diubah | Tombol Nobar / Ganti membuka `YouTubeHomeDialog`; `AlertDialog` tempel tautan dihapus; memanggil `vm.hostLoadYouTube` |
| `ui/screens/room/LiveRoomViewModel.kt` | diubah | `hostLoadYouTube(videoId, title)` baru; `hostLoadSource` dan `hostLoadYouTube` memakai satu jalur `loadParsedSource` (cek Host, `watchBusy`, kirim ke server, muat di pemutar Host tidak berubah) |
| `test/.../YtVideoFeedTest.kt` | baru | Tes murni: format durasi/tonton/info, avatar huruf, gabung selang-seling + buang duplikat + hanya live, daftar kategori |
| `CHANGELOG.md` | diubah | Bagian "Nobar: Beranda YouTube" di 2.1.17 |

## Cara kerja
- YouTube tidak punya "beranda" tanpa login, jadi **Semua** dan tiap kategori dibangun dari beberapa pencarian video YouTube
  paralel lewat NewPipe (filter `videos`), digabung selang-seling tanpa duplikat. Shorts dan jadwal tayang (belum bisa diputar) dibuang.
- Halaman berikutnya mengikuti kueri pertama kategori. Kategori **Langsung** hanya menampilkan siaran langsung.
- Memilih kartu: `vm.hostLoadYouTube(id, judul)` mengirim `Load(youtube, https://www.youtube.com/watch?v=<id>, judul)` ke server;
  judul dipotong 120 karakter (sama dengan `WATCH_TITLE_MAX` di server). Hanya Host yang bisa memilih; anggota lain tetap ikut lewat polling.
- Judul yang tersimpan sudah judul asli video, jadi panel judul di bawah pemutar memakai nilai ini. **Nama channel belum ikut
  tersinkron ke anggota lain** (server hanya menyimpan `title`); itu bagian Detail Nonton di tahap berikutnya.

## Yang masih ada di kode tapi tidak terjangkau dari UI
`WatchSources.parse` (tautan langsung / halaman web), `DirectStreamProbe`, `WebStreamSniffer`, dan jenis `direct` di server
masih ada dan masih dites, hanya saja tidak ada lagi tombol yang membukanya. Belum dihapus karena menghapusnya menyentuh
`ExoWatchPlayer`, `WatchModels`, server, dan tes; bisa dibersihkan di tahap terpisah.

## Verifikasi (jujur)
Dikerjakan di lingkungan tanpa Android SDK, Gradle, dan jaringan.
- Sudah: pemeriksaan kurung/blok semua berkas yang disentuh; pemeriksaan manual nama, impor, dan tanda tangan terhadap kode yang ada
  (`WatchSources.Parsed`, `RoomMessage.INVALID_SOURCE`, `YouTubeClient.suggestions/channelIdOf`, tema `Vyora*`).
- BELUM: `./gradlew :app:compileDebugKotlin`, `:app:testDebugUnitTest` (termasuk `YtVideoFeedTest`), `lintDebug`, build APK, dan uji di HP.
  Jangan anggap sudah terkompilasi.

## Yang perlu dicek saat build / di HP
1. `StreamInfoItem.streamType`, `.viewCount`, `.textualUploadDate` (NewPipeExtractor 0.26.5): dipakai di `YtVideoFeed.toVideo`; kalau ada nama yang beda, hanya fungsi itu yang perlu disesuaikan.
2. Beranda terbuka: chip kategori tampil, kartu muncul dengan thumbnail, menggulir ke bawah memuat halaman berikutnya.
3. Kategori **Langsung**: hasil bergantung pada apa yang dikembalikan pencarian YouTube saat itu; kalau kosong, tampil "Belum ada video di kategori ini".
4. Keyboard: mengetik di kolom cari tidak menutupi daftar saran; tombol Cari di keyboard menjalankan pencarian.
5. Dua HP: Host memilih video dari Beranda, anggota lain ikut memutar video yang sama dalam beberapa detik, judul di bawah pemutar sama dengan judul kartu.
