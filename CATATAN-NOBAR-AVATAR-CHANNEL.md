# VIBELYS 2.1.17: Tahap 1, Foto Profil (Avatar) Channel YouTube Asli

Versi aplikasi tidak diubah (2.1.17 / versionCode 92). Server (`room.js`) DIUBAH: kolom `channel_avatar` (deploy ulang Worker).

## Yang berubah
| Berkas | Status | Isi |
|---|---|---|
| `data/youtube/YtAvatars.kt` | baru | Murni (tanpa Android): `clean` (https saja, tanpa user:password, port 443, host harus `ggpht.com` / `googleusercontent.com` / `ytimg.com`), `pick` (terkecil >= 96 px, kalau tidak ada yang terbesar), `sharpen` (`=s68` -> `=s176`, hanya menaikkan), `Memory` (meminjam avatar channel yang sama antar video / antar halaman) |
| `data/youtube/YtVideoFeed.kt` | diubah | `YtVideo.channelAvatar`; `toVideo` membaca `StreamInfoItem.uploaderAvatars` (dibungkus `runCatching`); hasil digabung lewat `YtAvatars.Memory` supaya video channel yang sama tanpa avatar tetap dapat |
| `data/youtube/StreamResolver.kt` | diubah | `Entry.uploaderName / uploaderAvatar` dibaca dari `StreamInfo` yang SAMA dengan trek stream; `StreamResolver.uploaderOf(videoId)` + `UploaderInfo` |
| `data/room/watch/WatchModels.kt` | diubah | `WatchState.channelAvatar`, `WatchCommand.Load.channelAvatar`, `WatchSources.Parsed.suggestedChannelAvatar` (semua berparameter bawaan, kode lama tetap jalan) |
| `data/room/RoomApi.kt` | diubah | Kirim `channel_avatar` (hanya kalau lolos `YtAvatars.clean`); baca `channel_avatar` (alamat tidak tepercaya dibuang) |
| `ui/screens/room/LiveRoomViewModel.kt` | diubah | `hostLoadYouTube(videoId, title, channel, channelAvatar)` |
| `ui/screens/room/ChannelAvatar.kt` | baru | Composable avatar bulat berbasis Coil `AsyncImage`; huruf inisial hanya kalau tidak ada alamat, alamat tidak tepercaya, atau gambar gagal dimuat |
| `ui/screens/room/YouTubeHomeScreen.kt` | diubah | `YtVideoCard` memakai `ChannelAvatar` (36 dp) |
| `ui/screens/room/WatchSection.kt` | diubah | `WatchDetailPanel` memakai `ChannelAvatar` (34 dp); Host mengirim avatar saat memilih video; cadangan lokal lewat `StreamResolver.uploaderOf` |
| `admin-server/src/room.js` | diubah | Kolom `live_room_watch.channel_avatar` (migrasi `ALTER TABLE` otomatis), `cleanAvatar` (aturan host sama dengan `YtAvatars.clean`), `watchView` mengirim `channel_avatar`, `clear` mengosongkannya |
| `admin-server/test/watch.test.mjs`, `contract.test.mjs` | diubah | Tes avatar (simpan, baca penonton, bertahan lewat pause / sync / seek, hilang saat clear, host tidak tepercaya ditolak, klien lama) dan field `channel_avatar` di kontrak |
| `admin-server/test/watch-migration.test.mjs` | baru | Tabel lama tanpa `channel` dan `channel_avatar` dimigrasi otomatis |
| `test/.../ChannelAvatarTest.kt` | baru | `YtAvatars` (clean, pick, sharpen, Memory), pembacaan `channel_avatar` di `RoomApi.parseWatch`, nilai bawaan |

## Cara kerja
1. Pencarian NewPipe mengembalikan `StreamInfoItem.uploaderAvatars` (daftar ukuran). `YtAvatars.pick` memilih satu, lalu `sharpen` menaikkan `=s68` menjadi `=s176` supaya tidak buram di layar padat.
2. Beranda YouTube: `YtVideoCard` menampilkan foto channel asli. Kalau YouTube tidak memberi avatar untuk satu video, `YtAvatars.Memory` meminjam dari video channel yang sama (kunci: id channel, kalau tidak ada nama channel).
3. Host memilih video: alamat avatar ikut dikirim ke server bersama judul dan channel. Semua anggota membacanya lewat polling `state`, jadi Detail Nonton semua anggota menampilkan foto yang sama.
4. Detail Nonton: `ChannelAvatar` memuat foto (Coil). Huruf inisial hanya tampil kalau fotonya tidak ada, tidak tepercaya, atau gagal dimuat. Selama memuat hanya lingkaran berwarna (tidak ada huruf yang berkedip).
5. Cadangan lokal (tanpa server): kalau server tidak mengirim channel / avatar (Worker belum di-deploy ulang, atau Host menempel tautan), Detail Nonton bertanya ke `StreamResolver.uploaderOf`. Ekstraksi itu sama dengan yang dipakai pemutar, jadi biasanya sudah ada di cache (tanpa permintaan jaringan baru). Kalau gagal, tetap huruf inisial tanpa pesan galat. Cadangan ini juga mengisi nama channel kalau kosong (menggantikan tulisan "YouTube").

## Keamanan
Alamat avatar disimpan di server dan dibuka oleh perangkat SEMUA anggota. Tanpa batas host, Host bisa menyelipkan alamat pelacak yang membocorkan IP anggota. Karena itu hanya host gambar milik Google / YouTube yang diterima, di tiga lapis: klien Host (`YtAvatars.clean` sebelum kirim), server (`cleanAvatar`, dibuang tanpa error), dan klien anggota (`RoomApi.parseWatch` + `ChannelAvatar`). Tautan langsung (`kind: direct`) tidak pernah menyimpan avatar.

## Verifikasi (jujur)
Dikerjakan di lingkungan tanpa Android SDK, tanpa kompiler Kotlin, dan tanpa jaringan.
- SUDAH dijalankan: tes server Node `watch`, `room`, `chat`, `voice`, `contract`, dan `watch-migration` semuanya lulus.
- SUDAH: pemeriksaan keseimbangan kurung semua berkas Kotlin yang disentuh; pemeriksaan manual nama / impor / tanda tangan.
- BELUM: `./gradlew :app:compileDebugKotlin`, `:app:testDebugUnitTest` (termasuk `ChannelAvatarTest`), lint, build APK, uji di HP. Jangan anggap sudah terkompilasi.

## Yang perlu dicek saat build / di HP
1. NewPipeExtractor 0.26.5: `StreamInfoItem.uploaderAvatars` dan `StreamInfo.uploaderAvatars` (daftar `Image` dengan `url`, `height`, `width`). Kalau namanya berbeda, hanya dua tempat yang perlu disesuaikan: `YtVideoFeed.bestAvatar` dan `StreamResolver.extract`.
2. Coil 2.7.0: `AsyncImage(..., onError = ...)` di `ChannelAvatar`.
3. HP asli: beranda YouTube menampilkan foto channel di tiap kartu (bukan huruf); video yang hasil pencariannya tanpa avatar tetap dapat foto dari video channel yang sama; matikan internet lalu buka beranda dari cache: huruf muncul hanya untuk foto yang gagal dimuat.
4. Dua HP: Host memilih video dari beranda, anggota melihat foto channel yang sama di Detail Nonton.
5. Deploy ulang Worker (`admin-server`) supaya kolom `channel_avatar` aktif. Sebelum deploy, aplikasi tetap jalan: anggota memakai cadangan lokal (poin 5 di atas).
6. Kalau YouTube mengembalikan avatar dari host lain di luar `ggpht.com` / `googleusercontent.com` / `ytimg.com`, foto tidak akan tampil (huruf inisial). Tambahkan domainnya di `YtAvatars.TRUSTED` DAN `AVATAR_DOMAINS` di `room.js`.
