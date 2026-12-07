# VIBELYS 2.1.17: Nobar Bagian 2, Detail Nonton + Pilihan Kualitas (TrackSelector)

Versi aplikasi tidak diubah (2.1.17 / versionCode 92). Server (`room.js`) DIUBAH: kolom `channel` (deploy ulang Worker).

## Yang berubah
| Berkas | Status | Isi |
|---|---|---|
| `admin-server/src/room.js` | diubah | Kolom `live_room_watch.channel` (migrasi `ALTER TABLE` otomatis bila belum ada); `load` menerima `channel` (dibersihkan, maks 80 karakter); `watchView` mengirim `channel`; `clear` mengosongkannya |
| `admin-server/test/watch.test.mjs` | diubah | Tes channel: simpan, bersihkan, potong 80, terbaca penonton, bertahan lewat pause/sync/seek, hilang saat clear, klien lama tanpa channel |
| `data/room/watch/WatchModels.kt` | diubah | `WatchState.channel`, `WatchCommand.Load.channel`, `WatchSources.Parsed.suggestedChannel` (semua berparameter bawaan, kode lama tetap jalan) |
| `data/room/RoomApi.kt` | diubah | Kirim / baca `channel` |
| `ui/screens/room/LiveRoomViewModel.kt` | diubah | `hostLoadYouTube(videoId, title, channel)`; `YOUTUBE_CHANNEL_MAX = 80` |
| `data/room/watch/WatchQuality.kt` | baru | `WatchQuality` (Auto/360p/720p/1080p), `VideoRung`, `WatchQualityPicker` (pilih trek, ketersediaan, label) murni tanpa Android |
| `data/room/watch/WatchPlayer.kt` | diubah | `WatchPlayerStatus.quality / rungs / videoHeight`; `WatchPlayer.setQuality` (bawaan kosong, pemutar tiruan tes tidak perlu diubah) |
| `data/room/watch/ExoWatchPlayer.kt` | diubah | `DefaultTrackSelector`; `refreshTracks` + `applyQuality` (override trek video lewat `TrackSelectionOverride`); sumber DASH adaptif untuk YouTube; cadangan otomatis ke stream gabungan; kualitas disimpan di SharedPreferences `nobar_player` |
| `data/youtube/StreamSelector.kt` | diubah | `VideoCandidate` / `AudioCandidate` + rentang init/indeks (berparameter bawaan); `pickAdaptive` |
| `data/youtube/StreamResolver.kt` | diubah | `resolveAdaptive` + `AdaptiveStreams`; membaca rentang dari `itagItem`; durasi |
| `data/youtube/YoutubeDashManifest.kt` | baru | Penyusun manifes DASH statis (murni) |
| `ui/screens/room/WatchSection.kt` | diubah | `WatchDetailPanel`, `QualityChip`, `QualityMenu`, `FullscreenChatOverlay`; bar atas layar penuh menampilkan judul + channel |
| `gradle/libs.versions.toml`, `app/build.gradle` | diubah | `media3-exoplayer-dash` |
| `test/.../NobarDetailQualityTest.kt` | baru | Channel, pemilihan kualitas, pemilihan trek adaptif, manifes DASH (diurai dengan parser XML) |

## Cara kerja kualitas
1. YouTube hanya memberi satu stream gabungan (360p, kadang 720p). Resolusi lebih tinggi hanya ada sebagai trek video terpisah.
2. `StreamSelector.pickAdaptive` memilih satu keluarga kodek (H.264 dulu, lalu VP9; AV1 dilewati), satu trek per tinggi sampai 1080p
   (fps <= 30 diutamakan), dan satu audio (M4A diutamakan).
3. `YoutubeDashManifest` menyusun MPD statis: SEMUA trek video dalam satu AdaptationSet, audio dalam satu AdaptationSet. Manifes diurai di HP
   dengan `DashManifestParser` (tanpa permintaan jaringan), lalu dimainkan lewat `DashMediaSource`.
4. ExoPlayer melihat semua trek video sebagai satu grup, jadi:
   - **Auto** = tanpa override, ABR bawaan memilih menurut kecepatan jaringan (label menampilkan tinggi yang sedang tampil, mis. "Auto · 720p").
   - **360p / 720p / 1080p** = `TrackSelectionOverride` ke trek tertinggi yang tingginya <= batas (`WatchQualityPicker.pick`).
5. Pilihan HANYA lokal. Tidak ada yang dikirim ke server; sinkronisasi posisi dan putar/jeda tidak berubah.
6. Sumber satu kualitas (stream gabungan cadangan, tautan langsung biasa) hanya mengaktifkan Auto; pilihan lain redup. Sumber HLS (tautan langsung / sniffer)
   otomatis ikut karena variannya juga satu grup trek video.
7. Cadangan: bila manifes tidak lengkap (tanpa rentang, siaran langsung) atau gagal diputar, `fallbackToMuxed` memutar ulang dari posisi terakhir lewat stream gabungan (sekali).

## Detail Nonton
Judul (maks 2 baris, ketuk untuk membuka semua), avatar huruf + nama channel, keterangan "Kamu mengontrol putaran" / "Dikontrol oleh Host", tombol Ganti / Hentikan (Host),
dan baris pilihan kualitas. Tautan langsung tanpa channel menampilkan "Tautan langsung".

## Layar penuh, chat, sinkronisasi
- Polling room dan chat milik `LiveRoomViewModel` (level aplikasi), bukan layar, jadi tidak terputus saat layar penuh / mini-bar.
- Layar penuh: `FullscreenChatOverlay` menampilkan maks. 4 pesan terakhir selama 7 detik sejak ada pesan baru, atau terus bila "Chat" disematkan. Hanya baca; mengetik tetap di tab Chat.
- Menu kualitas: ketuk di luar menutup menu saja (kontrol tidak ikut berganti); kontrol tidak menghilang otomatis selama menu terbuka.

## Verifikasi (jujur)
Dikerjakan di lingkungan tanpa Android SDK dan tanpa jaringan.
- SUDAH dijalankan: seluruh tes server Node (`watch`, `room`, `chat`, `contract`, `voice`) lulus, termasuk tes channel baru dan uji migrasi pada tabel lama tanpa kolom `channel`.
- SUDAH: pemeriksaan keseimbangan kurung semua berkas Kotlin yang disentuh; pemeriksaan manual nama / impor / tanda tangan terhadap kode yang ada.
- BELUM: `./gradlew :app:compileDebugKotlin`, `:app:testDebugUnitTest` (termasuk `NobarDetailQualityTest`), lint, build APK, uji di HP. Jangan anggap sudah terkompilasi.

## Yang perlu dicek saat build / di HP
1. NewPipeExtractor 0.26.5: `ItagItem.initStart / initEnd / indexStart / indexEnd / sampleRate / audioChannels` dan `VideoStream.width / fps` dibaca di `StreamResolver`. Kalau ada nama berbeda, hanya dua fungsi `toCandidate` yang perlu disesuaikan.
2. `DashMediaSource.Factory(...).createMediaSource(DashManifest)` dan `DashManifestParser().parse(Uri, InputStream)` (media3 1.11.1).
3. HP asli: video YouTube terbuka adaptif (chip kualitas menunjukkan "Auto · NNNp"); pilih 360p lalu 1080p, resolusi berubah tanpa memutus suara; posisi tidak melompat.
4. Kalau YouTube menolak trek terpisah (403 / throttling), pemutar otomatis jatuh ke stream gabungan: pilihan kualitas lalu hanya "Auto". Itu tanda perlu `range`/`cpn` di URL trek (belum diimplementasikan).
5. Dua HP: Host memilih video, anggota melihat judul + channel yang sama; anggota bebas memilih kualitas sendiri.
6. Layar penuh: rotasi landscape, chat baru muncul di atas video, tombol Chat menyematkan, keluar dengan Back HP kembali ke portrait tanpa memutus voice chat.
7. Deploy ulang Worker (`admin-server`) supaya kolom `channel` aktif. Sebelum deploy, aplikasi tetap jalan; channel hanya kosong ("YouTube" tampil sebagai pengganti).
