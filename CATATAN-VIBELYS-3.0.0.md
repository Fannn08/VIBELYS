# VIBELYS 3.0.0 (basis VIBELYS 5.0.0) - Tahap 1

Basis kode sekarang VIBELYS 5.0.0. Paket `com.zann.music (asal)` -> `com.zann.music`, modul `engine` -> `com.zann.engine`.
BELUM DIKOMPILASI (Gradle/Android SDK tidak bisa dijangkau dari tempat saya mengerjakan). Build lewat Actions > Debug APK.

## Yang selesai di tahap 1
- applicationId `com.zann.music` (debug: `com.zann.music.debug`, sama seperti VIBELYS), versionCode 93 (VIBELYS 2.1.17 = 92), versionName 3.0.0.
- Nama aplikasi VIBELYS; logo launcher dari VIBELYS (semua varian ikon VIBELYS memakai logo VIBELYS dengan latar masing-masing); wordmark splash dan watermark kartu bagikan "VIBELYS".
- Update otomatis lewat server VIBELYS sendiri: `feature/update/VibelysUpdateApi.kt` memanggil `GET <ANALYTICS_URL>/v1/update/latest?vc=<versionCode>` dengan header `x-zann-key`, mengunduh dari `/v1/update/apk/<versi>`. Cek sha256, paket, versi, dan tanda tangan VIBELYS tetap dipakai. Server `admin-server` TIDAK berubah.
- Build config: `ANALYTICS_URL` (gradle.properties) dan `ANALYTICS_KEY` (env/`-P`/local.properties; di Actions dari secret `INGEST_KEY`). Rilis ditandatangani keystore VIBELYS (`VYORA_KEYSTORE*`), sama seperti release.yml lama.
- Workflow: `debug.yml`, `release.yml` (tag vX.Y.Z harus sama dengan versionName; kunci pin tetap), `deploy-admin.yml`; `admin-server/` dan `scripts/publish-update.sh` ikut.
- Seal (string terenkripsi): alamat server diarahkan ke server VIBELYS, user agent "VIBELYS".

## Tahap 1b (perbaikan dari video uji)
- Logo di dalam aplikasi (splash, loader, Tentang, poster, kartu bagikan): `drawVIBELYSMark` sekarang menggambar logo VIBELYS (`res/drawable-nodpi/vibelys_mark.png`, dimuat di `VIBELYSApp`). Poster/kartu yang berwarna khusus mewarnai logo sesuai tinta.
- Tentang: nama ZANN, foto `about_photo.jpg` dan avatar `about_avatar.png` dari VIBELYS, Telegram @zannhdr, TikTok @hydrococoz. Video banner DAPZ dan foto DAPZ dihapus.
- Donasi: QRIS memakai `qris.png` = QRIS VIBELYS (TOKO TASHIMA), nama berkas simpan `vibelys_qris.png`.
- Catatan lisensi pihak ketiga (misal modnet/realesrgan "Modified by DAPZ.DEV") sengaja tidak diubah: itu atribusi hukum.

## Yang BELUM (tahap berikutnya)
- Tahap 2: login VIBELYS menggantikan Akun VIBELYS (`feature/account/vibelys`, `feature/social`).
- Tahap 3: teman, chat, Live Room + voice chat dari VIBELYS; Dengar Bersama dan Titik Temu dibuang.
- Tahap 4: Nobar, profil, push FCM, Discord, halaman Tentang ala VIBELYS, migrasi data lama VIBELYS 2.1.17.
- Sampai itu selesai, menu Akun VIBELYS / Dengar Bersama / Titik Temu masih tampil tetapi tidak berfungsi (rutenya tidak ada di server VIBELYS). Filter App Link `srv.vibelys.id` di AndroidManifest juga baru dibuang di tahap 3.

## Perhatian saat update di atas VIBELYS 2.1.17
Database lokal VIBELYS berbeda dari VIBELYS (library, playlist, riwayat). Sebelum tahap 4 (migrasi), memasang ini di atas VIBELYS yang datanya penting bisa gagal atau mengosongkan data. Pakai debug (`.debug`) dulu untuk mencoba, atau cadangkan lewat Backup VIBELYS lama.

## Cara rilis update
1. Isi secret GitHub: `INGEST_KEY`, `VYORA_KEYSTORE_BASE64`, `VYORA_KEYSTORE_PASSWORD`, `VYORA_KEY_ALIAS`, `VYORA_KEY_PASSWORD`, `UPDATE_URL`, `UPDATE_ADMIN_TOKEN`.
2. Tambahkan bagian `## 3.0.0` di CHANGELOG.md, buat tag `v3.0.0`. Workflow Release membangun, memverifikasi tanda tangan, dan mengunggah ke server update.

---
# Tahap 2: masuk dengan Google (tanpa username/password)

Server (`admin-server/src/google.js`, 13 tes di `test/google.test.mjs`, semua lulus; tes lama chat/room/dll juga tetap lulus):
- `GET /v1/auth/google/start`, `GET /v1/auth/google/callback`, `POST /v1/auth/handoff`: Google lewat browser + kode serah-terima sekali pakai (PKCE).
- Token akun = HMAC(AUTH_PEPPER, id) sebagai "rahasia" 64 heks; server menyimpan SHA-256-nya di `accounts.secret_hash`, jadi endpoint VIBELYS lama (teman, chat, Live Room) yang memakai (username, rahasia) berjalan tanpa diubah (tahap 3 memakai ini).
- `GET/PATCH/DELETE /v1/users/me`, `GET /v1/usernames/{nama}`, `PUT /v1/users/me/username` (sekali; nama jadi kunci di teman/chat), `/v1/sessions`, `/v1/auth/logout`, cadangan awan `/v1/backup` (R2, 3 terbaru, maks 4 MB).
- Akun VIBELYS lama ditautkan otomatis lewat email yang terverifikasi (tepat satu yang cocok); Google yang emailnya belum terverifikasi tidak bisa mengambil akun lama.

Aplikasi:
- Layar masuk, pilih username, halaman akun, dan cadangan awan VIBELYS dipakai ulang, tetapi sekarang berbicara dengan server VIBELYS. Skema balik browser: `vibelys://auth/done`.
- Titik Temu dan Dengar Bersama tidak didaftarkan lagi (menu hilang). Kodenya dibuang di tahap 3.
- Tombol "Masuk dengan Google" hanya muncul bila build memuat Client ID (secret GitHub `GOOGLE_CLIENT_ID`).

Yang harus kamu siapkan: lihat `admin-server/README.md` bagian "Masuk dengan Google" (Client ID di Google Cloud, 3 rahasia Worker, 1 rahasia GitHub).

Batasan yang diketahui:
- Foto profil, statistik profil, dan profil publik gaya VIBELYS memanggil rute yang belum ada di server VIBELYS (akan diganti punya VIBELYS di tahap 3/4).
- Username tidak bisa diganti setelah dipilih (di VIBELYS username adalah kunci teman, chat, dan room).
- Daftar perangkat hanya menampilkan "Perangkat ini"; keluar hanya menghapus sesi di HP.
- `admin-server/test/contract.test.mjs` membaca kode klien VIBELYS lama (`RoomApi.kt`) dan akan gagal sampai klien Live Room dipindahkan di tahap 3.
- Belum dikompilasi.

## Tahap 3a — Teman & Chat (belum dikompilasi)
- Paket baru `feature/vsocial` (VsApi, VsUi, VsFeature) + `res/values*/strings_vsocial.xml`, terdaftar di `Features.kt`.
- Dibuka dari Pengaturan > Akun > "Teman & Chat". Memakai server VIBELYS (`/v1/friends/*`, `/v1/chat/*`) dengan username + token Google dari Tahap 2.
- Sudah: daftar chat (polling 10 dtk), ruang chat teks (polling 3 dtk, centang, hapus untuk saya/semua, streak), cari/tambah/terima/tolak/hapus teman.
- Belum: foto & pesan suara di chat, wallpaper chat, profil teman, badge/aura/frame (Tahap 4), Live Room + voice (3b), pembuangan kode Titik Temu/Dengar Bersama (3c).
- `admin-server/test/contract.test.mjs` masih gagal sampai klien Live Room dipindah (3b).

## Tahap 3b — Live Room (belum dikompilasi)
- `feature/vsocial/VsRoomApi.kt` + `VsRoomUi.kt`: daftar room (8 dtk), buat (publik/privat+password), gabung, anggota, aksi host (bisukan, jadikan host, keluarkan), chat teks room (polling 2,5 dtk), keluar. Dibuka dari Pengaturan > Akun > Teman & Chat > Live Room.
- Foto di chat room tampil sebagai keterangannya saja untuk sementara.
- Voice chat (LiveKit 2.29.2) SENGAJA belum dibawa: library baru harus didaftarkan di `app/licenses/components.json` (task licensee menggagalkan build kalau ada yang belum terdaftar). Rencana 3b2: tambah dependency, build sekali, tempel daftar yang diminta licensee, lalu pasang mesin suara + UI mic.

## Tahap 3b2 + 3c
- Voice chat: `feature/vsocial/voice/*` (LiveKit 2.29.2, disalin dari VIBELYS) + tombol Gabung suara / mic / senyapkan di HP ini / aksi host di layar Live Room. Dependency `io.livekit:livekit-android` ditambahkan; `licenses/components.json` diberi entri `livekit`, `webrtc` (teks `webrtc-LICENSE.txt`) dan `protobuf-javalite`. Task licensee kemungkinan MASIH meminta entri tambahan (audioswitch, timber, dll.): tempel pesan errornya, nanti dilengkapi.
- Izin ditambah: MODIFY_AUDIO_SETTINGS, BLUETOOTH_CONNECT. Proguard: keep livekit/webrtc.
- 3c (versi aman): kode Titik Temu / Dengar Bersama TIDAK dihapus (40 rb baris saling terkait, terlalu berisiko tanpa kompilasi); sudah tidak terdaftar di `Features`, barisnya di tab Kamu diganti "Teman & Chat" + "Live Room", dan semua App Link `srv.vibelys.id` dibuang dari manifest. Penghapusan fisik bisa dilakukan setelah build hijau.

## Tahap 4a — Update langsung dari VIBELYS 2.1.17 (belum dikompilasi)
- `feature/vsocial/VibelysImport.kt`: saat pertama dibuka setelah update, membaca `databases/vyora.db` (hanya baca, berkas lama tidak diubah) dan menyalin lagu, lagu disukai (likedAt/addedAt), playlist (id `local:vibelys-<id>`, tag impor "vibelys"), riwayat putar dan riwayat cari ke `vibelys.db`. Sekali jalan (flag `vibelys_import/done_v1`); gagal = diulang di pembukaan berikutnya. Dipanggil dari `VsFeature.onAppStart`.
- Tidak diimpor: antrean, cache lirik, akun YouTube (login ulang), pengaturan lama, data multi-akun (`vyora_*.db`), unduhan.
- VIBELYS memakai `fallbackToDestructiveMigration` dan nama DB lain, jadi update di atas 2.1.17 tidak crash.
## Belum dikerjakan (Tahap 4 sisanya)
- Push FCM: library Firebase berlisensi "Android SDK License" (bukan permisif) dan perlu kunci FCM di server; butuh keputusan lisensi + build hijau dulu.
- Discord rich presence (~1,8 rb baris), Nobar, profil (aura/frame/efek nama), foto & suara di chat, wallpaper chat.

## Tahap 5a - Halaman Discord lengkap (belum dikompilasi)
- `feature/discord/DiscordPage.kt` (baru) menggantikan layar ringkas di `DiscordFeature`: kartu akun (avatar, status koneksi, masuk lewat browser), hidup/mati, tampil saat dijeda, tombol, jenis aktivitas, status online, gambar besar/kecil (cover, foto artis, logo, cover/foto artis berputar, foto sendiri), kecepatan dan kehalusan putaran, teks tiap baris, dua tombol, pratinjau, masuk ulang, keluar. Dibawa dari `DiscordScreens`/`DiscordLookScreen` VIBELYS 2.1.17 dan digambar ulang dengan komponen pengaturan v3.
- `data/settings/DiscordSettings.kt`: semua setelan Discord sekarang disimpan (sebelumnya hanya 5 yang tersimpan).
- Teks baru: `res/values/strings_discord.xml` (Indonesia) dan `res/values-en/strings_discord.xml`, awalan `dcx_`.
- Lapisan data Discord (`data/discord/*`) sama persis dengan 2.1.17, tidak diubah.
- Belum: baris lirik di status (pemutar v3 belum mengisi `PresenceTrack.lyric`), jadi sakelar lirik sengaja tidak ditampilkan. Pratinjau memakai teks contoh, bukan lagu yang sedang diputar.

## Tahap 5b — Profil lengkap (dari fix4, belum dikompilasi)
- Layar baru `feature/vsocial/VsProfileHome.kt` (Pengaturan > Akun > Teman & Chat > Profil; juga dari tombol "Profil" di daftar teman dan kartu profil): sampul (foto kustom + bingkai/sampul bawaan + aura), foto profil dengan bingkai dan aura, nama dengan efek, centang, lagu yang sedang didengar, bio, daftar teman (bisa dibuka berantai), tombol teman/chat.
- Profil sendiri: Ganti/Hapus foto (galeri -> JPEG 256 px <= 65 KB, /v1/avatar/set), Ganti/Hapus sampul (JPEG 720x405 <= 115 KB, /v1/banner/set), bio (disimpan lewat /v1/sync tanpa menghapus bidang lain), tautan ke "Hiasan profil" (pilih bingkai/aura/sampul/efek nama yang dimiliki) dan "Kaitkan Discord" (halaman Discord).
- `VsApi`: `profile`, `patchProfile`, `setAvatar`, `setBanner`, `bannerUrl`; `VsScreen` menerima arg `peer` untuk membuka chat langsung.

## Tahap 5c: nama VIBELYS diganti VIBELYS
Nama yang tampil ke pengguna dan nama file/folder: vibelys-recap.png, VIBELYS-Song/Streak/Recap/Poster, folder Music/Downloads/Pictures/Movies "VIBELYS", cadangan VIBELYS_*.backup, APK Vibelys-<kode>.apk, laporan crash, teks licence. Nama class, tag log, skema vibelys:// dan nama database tidak diubah.

## Tahap 5d
- Nobar YouTube: IFrame di WebView diganti stream langsung (video + suara digabung, ExoPlayer), seperti 2.1.17; layar hitam karena IFrame ditolak YouTube. Host bisa mencari video YouTube dari panel Nobar.
- Voice: error "suara belum aktif di server" (voice_unavailable) kini jelas. Itu berarti secret LIVEKIT_URL, LIVEKIT_API_KEY, LIVEKIT_API_SECRET belum ada di Worker.
- Profil: semua aura, bingkai, sampul, dan efek nama bisa dipilih semua orang dan tampil ke semua orang (server tidak membatasi).
- Pemilih hiasan dibuat seperti 2.1.17: baris bergambar (efek nama, aura animasi, bingkai, sampul), bingkai tebal kalau terpilih; aura dan bingkai saling menggantikan.

## Tahap 5f: masuk dengan username + password (tanpa Google), seperti 2.1.17
- `feature/vsocial/VsAuth.kt`: Masuk/Daftar. Rahasia sinkron = PBKDF2 yang sama dengan 2.1.17 (salt "vibelys-sync:<username>", 120000 putaran), jadi akun 2.1.17 masuk dengan password yang sama. Masuk = /v1/auth/login, daftar = /v1/sync.
- Layar Selamat datang: tombol "Masuk atau daftar". Pengaturan > Akun VIBELYS: formulir masuk, atau menu Profil/Hiasan/Teman/Room/Discord/Keluar.
- Google dimatikan (`VIBELYSLogin.enabled = false`), jadi halaman "Akun VIBELYS" dan "Profil" lama (dengan email) tidak muncul lagi. Profil sekarang `VsProfileHome`.
- GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET, AUTH_PEPPER tidak dibutuhkan lagi.

## Tahap 5g: profil seperti 2.1.17
- `VsProfileHome` jadi tampilan saja: aura memenuhi halaman, sampul, foto berbingkai, nama berefek, bio, tombol "Edit profil", ubin statistik (waktu dengar, lagu, streak dari server), kartu "sedang didengar", daftar teman.
- `VsProfileEdit` (baru): foto, sampul, bio, hiasan. Baris "Kaitkan Discord" dihapus dari profil; Discord hanya di Pengaturan.

## Tahap 5h
- VsStatsSync: statistik dengar (waktu, lagu, streak, rekor, 30 hari) dikirim ke profil VIBELYS tiap 6 jam saat sudah masuk, mengikuti pengaturan Tampilkan statistik di profil.

## Tahap 5i
- Tab Kamu: kartu profil di atas kartu streak (foto berbingkai beraura, nama berefek, centang, tag DEVELOPER/OWNER animasi, "Lihat dan atur profil"); aura profil memenuhi seluruh halaman (`VsYouProfile.kt`, `VsTags.kt`). Belum masuk: kartu mengajak masuk/daftar.
- Nobar: pemutar bersudut bulat dengan kontrol seperti 2.1.17 (ketuk tampil/sembunyi, tombol putar besar dengan -10/+10, waktu, seekbar tipis, layar penuh miring, ketuk dua kali loncat 10 detik). Host saja yang mengontrol.

## Tahap 5j — Nobar: kualitas, chat melayang, live chat YouTube
- Kualitas video (YouTube saja): chip "720p" di pojok kanan atas pemutar → menu 1080/720/480/360/240. Memuat ulang stream di posisi yang sama. Pilihan per-perangkat (tidak disinkronkan ke room).
- Layar penuh: chat melayang (5 pesan terakhir, memudar 6 detik, bisa disematkan lewat chip "Chat"); chip "Room/YouTube" mengganti sumber.
- Live chat YouTube: tab "Live YouTube" di room (muncul saat Nobar YouTube), `VsLiveChat.kt` (API internal YouTube, tanpa login).
- Belum diverifikasi di perangkat: siaran langsung (live) mungkin tidak bisa diputar karena `videoStream` untuk VOD; chat-nya tetap tampil.

---
# Tahap 4b: profil dari 2.1.19 (belum dikompilasi)

Dipindahkan dari VIBELYS 2.1.19 ke 3.0.0 (server 3.0.0 sudah punya semua rutenya, `admin-server` TIDAK diubah):
- **Sampul video**: `ui/components/VideoBanner.kt` (LocalVideoBanner, RemoteVideoBanner, SafeBannerVideo, disalin apa adanya dari 2.1.19) dan `feature/vsocial/VsBannerVideo.kt` (pilih video, poster JPEG lewat `banner/set` dengan `novideo` tidak dikirim, lalu video berpotong-potong 450 KB ke `banner/video`). Tombol "Sampul video" di Edit profil. Batas 6 MB (batas server; 2.1.19 membolehkan 30 MB lokal tetapi hanya mengunggah <= 6 MB). Profil sendiri dan orang lain memutar video dari server.
- **Animasi bingkai saat profil dibuka**: `ui/components/ProfileOpenFx.kt` (disalin dari 2.1.19), dipasang di `VsProfileHome`. Diputar sekali tiap profil dibuka.
- **Kartu Flame/API Streak pemberian owner**: `data/profile/FlameGrant.kt`, `feature/vsocial/VsFlame.kt` (kartu + dialog owner), `VsApi.isOwner` / `ownerSetFlame`, `VsUser.flame`. Api 3.0.0 punya 10 tingkat, jadi gaya lama dipetakan: oranye=Menyala, biru=Api Biru, ungu=Plasma, emas=Legenda, pelangi=Abadi, otomatis=mengikuti angka. Tombol "Beri/Ubah API Streak (owner)" tampil di profil orang lain kalau akunmu owner (dicek lewat `/v1/sync` tanpa bidang `p`, yang tidak mengubah profil).
- **Lagu favorit**: bagian di Edit profil (cari dari lagu yang pernah diputar, lagu lokal disaring, maks 3), disimpan lewat `VsApi.patchProfile`.
- **Sematkan badge**: ketuk badge di Edit profil (maks 6). Selama belum diatur, profil menampilkan maksimal 4 badge yang sudah didapat.
- **Statistik HP vs akun**: pustaka dan riwayat HP TETAP satu database untuk semua akun (memisahkannya = database per akun + memulai ulang proses, dan akun YouTube/Spotify/Discord ikut tersimpan di database itu). Yang diperbaiki: statistik dengar kini hanya dihitung/dikirim untuk SATU akun, pemilik data HP (`VsStatsScope`, akun pertama yang memintanya). Akun lain mengirim `stats: null` (membersihkan angka yang dulu salah terkirim) dan profilnya memakai angka server. Pemilik bisa dipindah lewat tombol "Pakai statistik HP ini untuk akun ini" di Edit profil.

File baru: `VideoBanner.kt`, `ProfileOpenFx.kt`, `FlameGrant.kt`, `VsBannerVideo.kt`, `VsFlame.kt`, `VsStatsScope.kt`, `res/values{,-en}/strings_vsextra.xml`.
File berubah: `VsApi.kt`, `VsProfileHome.kt`, `VsProfileEdit.kt`, `VsStatsSync.kt`, `strings_vsprofile.xml` (id + en), `CHANGELOG.md`.
Belum dikompilasi; titik yang paling mungkin perlu dibetulkan bila ada error: `VsProfileEdit.kt` (SongPicker, LazyRow badge), `VsFlame.kt` (pemetaan FlameTiers), `VideoBanner.kt`.

## Tahap 4 (terakhir): penyeragaman nama menjadi VIBELYS (belum dikompilasi)
- Paket, folder, class, resource, properti Gradle, dan nama penyimpanan lama diganti menjadi VIBELYS.
- Data build lama dipindahkan otomatis: database, sesi YouTube/Spotify, cadangan, alamat lagu, alarm, kanal notifikasi. Nama lama hanya ada di `core/LegacyNames.kt`.
- Atribusi lisensi pihak ketiga (app/licenses) dan asal kode di README sengaja dipertahankan (kewajiban GPL-3.0 / Apache-2.0).

## Perbaikan profil hilang di tab Kamu (belum dikompilasi)
- Penyebab: `rememberVsMe` mengosongkan profil lalu memuat ulang dari server tiap tab Kamu dibuka; selama memuat / gagal, kartu menampilkan "Masuk atau daftar".
- Profil sendiri kini disalin di HP (`VsMeCache.kt`) dan langsung tampil, lalu disegarkan. Halaman profil juga memakai salinan itu.
- Ketuk kartu profil langsung membuka halaman profil selama sudah masuk (termasuk saat offline).
- Pengaman: 401 dari jalur lama tidak lagi menghapus sesi akun username + password (`SocialIdentity.wipeRefused`).

## Perbaikan Canvas Spotify (belum dikompilasi, belum diuji dengan akun Spotify)
- Kalau jalur utama (searchDesktop) tidak menghasilkan klip, dicoba cara 2.1.19 (searchTracks + pencocokan judul/artis).
- Cache "tidak ada Canvas" lama dibuang (index_v3).
- Status pencarian terakhir tampil di bawah sakelar "Sampul animasi dari Spotify".

## Perbaikan Canvas Spotify + foto artis Discord (belum dikompilasi)
- Canvas tidak bergerak: token Spotify sekarang diambil lewat peramban tersembunyi saja, seperti Auvalys (yang Canvas-nya bergerak). Jalur TOTP lewat HTTP (`SpotifyTotp.kt`, bergantung pada gist pihak ketiga) DIBUANG: tokennya diterima untuk perpustakaan tetapi tanpa cookie `sp_t`/client token sehingga kueri Canvas ditolak. Pencarian cadangan cara 2.1.19 kini memakai jalur `query()` yang sama (client token ikut dikirim). Berkas cache Canvas dinaikkan ke `index_v4.json` supaya jawaban "tidak ada" dari build lama tidak dipakai.
- Discord, foto artis: `PresenceTrack.artistArtworkUrl` tidak pernah diisi (hanya `artworkUrl`), jadi "Foto artis" selalu jatuh ke sampul. Kini `trackOf` membawa `artistId`; `data/discord/ArtistPhotos.kt` mencari fotonya (artis yang sudah tersimpan dulu, lalu halaman artis YouTube Music), di latar belakang, lalu mengirim ulang status.
- Discord, sampul: gambar besar kini berjenjang (pilihan -> sampul lagu -> logo) sehingga tidak pernah kosong; gambar kecil "Foto artis" yang belum ada fotonya memakai logo, bukan menggandakan sampul.

## Canvas Spotify: jalur 2.1.19 dipindahkan apa adanya (belum dikompilasi, belum diuji dengan akun Spotify)
- Berkas baru `feature/canvas/ClassicSpotify.kt` = `SpotifyAccount.canvasFor` dari VIBELYS 2.1.19: token web-player lewat HTTP (server-time + kode TOTP + cookie `sp_dc` ke `open.spotify.com/api/token`), kueri `searchTracks` (cadangan `searchDesktop`) dengan nilai judul + artis + durasi, lalu kueri `canvas`; hanya klip mp4 yang dipakai.
- `AnimatedCovers.spotifyCanvas`: jalur 2.1.19 DICOBA PERTAMA (batas 40 dtk, tanpa client token dan tanpa peramban tersembunyi). Jalur peramban tersembunyi (`searchDesktop` + client token) hanya jadi cadangan bila Spotify tidak menjawab; kalau lagunya memang tidak punya Canvas, hasilnya "tidak ada" dan cadangan tidak dicoba.
- Ini membalik catatan sebelumnya: jalur TOTP yang dulu dibuang kini dipakai lagi. Perbedaan dengan 2.1.19: rahasia TOTP terakhir yang berhasil disimpan ke disk (`canvas_classic`) sehingga daftar "nuances" yang sesekali tak terjangkau tidak lagi mematikan Canvas; kunci kueri yang dicabut dibaca ulang dari bundel utama dan potongan web-player; ambang kecocokan lagu 50 (3 kandidat teratas dicoba).
- Cache Canvas dinaikkan ke `index_v5.json`. Teks status di bawah sakelar "Sampul animasi dari Spotify" kini memuat alasan gagal (sesi kedaluwarsa, tak ada jaringan, kunci kueri berubah, dibatasi Spotify, waktu habis).
- Tes baru `ClassicSpotifyTest` (vektor RFC 6238 untuk TOTP, base32, penilaian judul).
- Tidak diubah: tampilan Canvas layar penuh (`CanvasBackdrop`), pemutar klip, cache klip, jalur Apple Music, `SpotifyApi` (fungsi `classicSearchTracks`/`classicCanvasUrl` di sana kini tidak dipakai lagi).

---
# 3.0.1: lupa password (belum dikompilasi)
- Layar masuk: tautan "Lupa password?" -> `VsRecoverForm` (`feature/vsocial/VsRecovery.kt`): username -> kode 6 digit ke email pemulihan (`/v1/recover/request`) -> kode + password baru (`/v1/recover/confirm`) -> langsung masuk. "Sudah punya kode" melompat ke langkah 2 untuk kode 8 karakter dari admin (panel admin, berlaku 24 jam). Jeda kirim ulang 60 dtk, sama dengan server.
- Edit profil: bagian "Email pemulihan" (`VsMailSection`): `/v1/auth/email-status`, `email-set`, `email-verify`. Tanpa email terverifikasi, hanya kode admin yang bisa memulihkan.
- Server `admin-server` TIDAK diubah; email butuh `MAIL_RELAY_URL` + `MAIL_RELAY_KEY` (atau Brevo/Resend) di Worker. Password lama tidak pernah ada di server; yang diganti rahasia sinkron akun, jadi HP lain yang masih memakai rahasia lama akan diminta masuk ulang.
- Versi: versionCode 101, versionName 3.0.1.
