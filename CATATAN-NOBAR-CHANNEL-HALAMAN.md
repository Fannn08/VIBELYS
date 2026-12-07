# VIBELYS 2.1.17: Tahap 2, Channel Bisa Diketuk + Halaman Video Khusus Channel

Versi aplikasi tidak diubah (2.1.17 / versionCode 92). Server (`admin-server`) TIDAK diubah: judul, nama channel, dan foto channel sudah tersinkron sejak Tahap 1, dan video yang dipilih dari halaman channel memakai jalur yang sama (`hostLoadYouTube`).

## Yang berubah
| Berkas | Status | Isi |
|---|---|---|
| `data/youtube/YtChannelModels.kt` | baru | Murni (tanpa Android): `YtChannelRef` (id / nama / foto / id video, `key`, `of(video)`), `YtChannelHeader`, `YtChannelRefs` (`isValidId` = `UC` + 22 karakter, `url`), `YtChannelFormat.subscribers` ("1,3 jt subscriber"), `YtChannelSearch` (abaikan huruf besar-kecil + aksen, semua kata harus ada di judul) |
| `data/youtube/YtChannelFeed.kt` | baru | `YtChannelPage` + `YtChannelFeed`: `open` (`ChannelInfo.getInfo` untuk header + daftar tab, lalu `ChannelTabInfo.getInfo` untuk tab Video), `more` (`ChannelTabInfo.getMoreItems`), `resolveId` (id channel dari id video lewat `StreamResolver`), cache halaman pertama 5 menit |
| `data/youtube/YtVideoFeed.kt` | diubah | `YtFormat.stats` (info tanpa nama channel; `meta` keluarannya tidak berubah), `channelVideo` (nama / id / foto channel dari header menimpa isi item), `ensureInit` jadi `internal` |
| `data/youtube/StreamResolver.kt` | diubah | `UploaderInfo.channelId` (bawaan null, kode lama tetap jalan), `Entry.uploaderId` dibaca dari `StreamInfo.uploaderUrl` yang sama dengan trek stream |
| `ui/screens/room/ChannelAvatar.kt` | diubah | Parameter `onClick` opsional (bayangan ketukan terpotong bulat) |
| `ui/screens/room/YouTubeHomeScreen.kt` | diubah | `onOpenChannel`; kartu video: foto channel dan nama channel jadi tombol sendiri, sisa kartu tetap memilih video. `SearchField` (+ `placeholder`), `YtVideoCard` (+ `onChannelClick`, `showChannel`), `SkeletonList`, `MessageState` jadi `internal` supaya dipakai ulang |
| `ui/screens/room/YouTubeChannelViewModel.kt` | baru | State halaman channel, pencarian, muat-lagi, muat otomatis saat pencarian hasilnya masih sedikit, pembuangan hasil basi |
| `ui/screens/room/YouTubeChannelScreen.kt` | baru | `YouTubeChannelDialog` (layar penuh) + `YouTubeChannelScreen`: header (foto, nama, subscriber, kembali, muat ulang), kolom cari "Cari video di channel ini", daftar video |
| `ui/screens/room/WatchSection.kt` | diubah | Detail Nonton: foto + nama channel jadi satu tombol untuk Host (panah kecil di samping nama); dialog channel dibuka dari Detail Nonton maupun dari Beranda YouTube |
| `test/.../YtChannelTest.kt` | baru | Tes murni: id channel, `YtChannelRef`, format subscriber, pencarian, `stats` vs `meta`, `UploaderInfo` lama |
| `CHANGELOG.md` | diubah | Bagian "Nobar: Halaman Channel" di 2.1.17 |

## Cara kerja
1. **Beranda YouTube**: ketuk foto channel atau nama channel di kartu membuka halaman channel DI ATAS Beranda (Back kembali ke Beranda dengan daftar yang sama). Ketuk bagian lain kartu tetap memutar video.
2. **Detail Nonton**: Host mengetuk foto atau nama channel (ada panah kecil). Anggota biasa tidak melihat tombolnya. Server hanya menyimpan nama + foto channel, jadi id channel dicari dari id video (ekstraksi yang sama dengan pemutar, biasanya sudah ada di cache).
3. **Halaman channel**: header langsung tampil dari nama / foto yang sudah diketahui, lalu diganti data asli (nama, foto, jumlah subscriber kalau channel menampilkannya) setelah `ChannelInfo` selesai. Daftar = tab Video channel, halaman berikutnya dimuat saat menggulir. Channel tanpa tab Video (mis. "- Topic") menampilkan "Channel ini belum punya video".
4. **Cari di dalam channel**: NewPipe tidak punya pencarian-di-channel untuk YouTube, jadi kolom cari menyaring video yang sudah dimuat. Selagi ada kata kunci dan hasil cocok < 8, halaman berikutnya dimuat otomatis (maks. 6 halaman per pencarian). Kalau belum ketemu tapi masih ada halaman, muncul tombol "Muat video lebih banyak" yang memberi jatah baru.
5. **Memilih video dari halaman channel**: semua dialog ditutup dan `vm.hostLoadYouTube(id, judul, channel, foto)` dipanggil. Nama dan foto channel diambil dari header (item tab channel tidak selalu membawanya), jadi judul + nama channel + foto channel tersinkron ke semua anggota lewat jalur Tahap 1.

## Keamanan
Foto channel dari header melewati `YtAvatars.pick` -> `YtAvatars.clean` (hanya host Google / YouTube) sebelum dipakai, sama dengan Tahap 1. Id channel dicek `YtChannelRefs.isValidId` (`UC` + 22 karakter `[A-Za-z0-9_-]`) sebelum membentuk alamat channel, jadi masukan aneh tidak pernah menjadi bagian URL.

## Verifikasi (jujur)
Dikerjakan di lingkungan tanpa Android SDK, tanpa kompiler Kotlin, tanpa Gradle, dan tanpa jaringan.
- SUDAH: pemeriksaan keseimbangan kurung semua berkas Kotlin yang disentuh; pemeriksaan manual nama / impor / tanda tangan terhadap kode Tahap 1; panjang id contoh di `YtChannelTest` dihitung.
- BELUM: `./gradlew :app:compileDebugKotlin`, `:app:testDebugUnitTest` (termasuk `YtChannelTest`, `YtVideoFeedTest`, `ChannelAvatarTest`), lint, build APK, uji di HP. Jangan anggap sudah terkompilasi.

## Yang perlu dicek saat build / di HP
1. NewPipeExtractor 0.26.5: `ChannelInfo.getInfo(service, url)`, `ChannelInfo.tabs / name / avatars / subscriberCount`, `ListLinkHandler.contentFilters`, `ChannelTabs.VIDEOS`, `ChannelTabInfo.getInfo(service, tab)` + `.relatedItems / .nextPage`, `ChannelTabInfo.getMoreItems(service, tab, page)` + `.items / .nextPage`. Kalau ada nama yang beda, hanya `YtChannelFeed.kt` yang perlu disesuaikan.
2. Beranda: ketuk foto channel dan nama channel di kartu membuka halaman channel; ketuk judul / thumbnail tetap memutar video.
3. Halaman channel: header berganti dari nama sementara ke data asli; subscriber muncul (hilang kalau channel menyembunyikannya); kolom cari menyaring; Back menutup halaman dan kembali ke Beranda / Detail Nonton.
4. Detail Nonton (Host): ketuk foto / nama channel membuka halaman channel video yang sedang diputar, termasuk untuk video yang dipilih dari tautan atau server lama. Anggota biasa: tidak ada panah dan tidak bisa diketuk.
5. Dua HP: Host memilih video dari halaman channel; anggota melihat judul, nama channel, dan foto channel yang sama di Detail Nonton.
6. Channel dengan alamat @handle di hasil pencarian (id tidak terbaca): kartu tetap bisa dibuka, id dicari dari video; kalau gagal tampil "Video channel belum bisa dimuat" + "Coba lagi".
