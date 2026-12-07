# VIBELYS 2.1.17: Tahap 3, Kirim Foto di Chat Live Room

Versi aplikasi tidak diubah (2.1.17 / versionCode 92). **Server (`admin-server`) BERUBAH**: harus di-deploy ulang (lihat bagian Deploy). Tabel/kolom baru dibuat otomatis; app lama tetap jalan dan pesan lama tetap aman.

## Yang berubah
| Berkas | Status | Isi |
|---|---|---|
| `admin-server/src/room.js` | diubah | Kolom `kind` + `media_id` di `live_room_chat` (migrasi otomatis), tabel `live_room_media`, endpoint `roomChatImage` dan `roomChatMedia`, `chatView` membawa `kind` + `media`, pangkas foto yatim, foto ikut terhapus saat room tutup |
| `admin-server/src/index.js` | diubah | Rute `POST /v1/room/chat/image` dan `/v1/room/chat/media` |
| `admin-server/test/chat-image.test.mjs` | baru | 12 tes server foto chat |
| `admin-server/test/contract.test.mjs` | diubah | Endpoint `chat/image`, `chat/media` dan kode `bad_media` ikut diperiksa |
| `data/room/RoomModels.kt` | diubah | `ChatMessage` + `kind`, `mediaId`, `localPath`, `isImage`; `RoomError.INVALID_IMAGE` |
| `data/room/ChatLog.kt` | diubah | `KIND_TEXT` / `KIND_IMAGE`, `pendingImage`; pengambilalihan oleh polling mencocokkan JENIS pesan juga; `confirm` / `mergeServer` mempertahankan `localPath` |
| `data/room/RoomApi.kt` | diubah | `chatSendImage`, `chatMedia` (klien dengan batas waktu 45 detik), pemetaan `bad_media`, `parseChat` membaca `kind` / `media` (server lama = teks) |
| `ui/screens/room/LiveRoomViewModel.kt` | diubah | `sendChatImage` (optimis, maks. 3 foto mengantre), `chatImageBytes`, `pushChat` melayani teks maupun foto, "Coba lagi" memakai isi foto di memori |
| `ui/screens/room/RoomChatImages.kt` | baru | `RoomChatFiles` (pemuat + cache), `RoomImageLoad`, `RoomImageBody` (isi gelembung foto) |
| `ui/screens/room/ChatBubbleItem.kt` | diubah | Gelembung foto (foto profil + bingkai + aura pengirim tetap sama dengan gelembung teks) |
| `ui/screens/room/LiveRoomScreen.kt` | diubah | Ikon galeri di kolom `Tulis pesan…`, `GetContent`, dialog pratinjau + keterangan, layar penuh zoom |
| `ui/screens/room/WatchSection.kt` | diubah | Overlay chat layar penuh: foto tampil sebagai penanda kamera + keterangan |
| `ui/components/PhotoViewer.kt` | diubah | Parameter `contentDescription` opsional (pemakai lama tidak berubah) |
| `test/.../ChatLogTest.kt` | diubah | 6 tes baru: foto pending, confirm, pengambilalihan, jenis harus sama, dua foto beruntun, `parseChat` |

## Cara kerja
1. **Kirim**: di tab Chat ada ikon galeri di antara tombol mic dan kolom ketik. Ketuk → pemilih gambar HP (`GetContent`, `image/*`) → foto dikecilkan jadi JPEG (sisi terpanjang 1280 px, sama dengan chat teman) → dialog pratinjau dengan kolom keterangan (boleh kosong) → Kirim.
2. **Gelembung**: foto langsung muncul di daftar (dari berkas lokal) dengan "Mengirim…", lalu dikonfirmasi server. Gagal → "Gagal terkirim · Coba lagi · Hapus" seperti pesan teks; "Coba lagi" memakai `cid` yang sama sehingga tidak pernah membuat foto ganda.
3. **Tampilan**: foto 240 dp dengan sudut membulat, rasio dibatasi 0,6 sampai 1,6 supaya foto sangat panjang tidak merusak daftar. Foto profil, bingkai, dan aura pengirim memakai komponen yang sama dengan pesan teks (`StyledAvatar`), jadi otomatis sama.
4. **Zoom**: ketuk foto → layar penuh (`PhotoViewer`): cubit dua jari 1x sampai 5x, geser saat diperbesar, ketuk dua kali 2,5x, ketuk sekali (saat 1x) atau Back untuk menutup.
5. **Layar penuh video**: foto tidak ditampilkan di atas video; overlay chat memuat penanda kamera + keterangan.

## Server
- `POST /v1/room/chat/image {room, data, mime, text?, cid?}` → `{msg}`. Hanya anggota. Isi dicek: mime JPEG/PNG/WebP, awalan base64 harus cocok dengan mime (bukan sekadar nama), karakter base64 sah, maks 900.000 karakter (≈ 675 KB). Salah → `400 bad_media`.
- `POST /v1/room/chat/media {room, id}` → `{mime, data}`. Hanya anggota, hanya foto dari pesan SEJAK ia bergabung (privasi room Private), dan hanya foto milik room itu. Tidak ada / sudah kedaluwarsa → `404 not_found`.
- Anti-spam: batas 5 pesan / 5 detik yang sama dengan teks, ditambah maks 6 foto per menit per pengguna per room (`429 rate_limited`).
- Penyimpanan: hanya **30 foto terbaru per room** yang disimpan (`CHAT_IMG_KEEP`). Pesan lama tetap di riwayat, tetapi fotonya tampil "Foto sudah tidak tersedia". Foto ikut terhapus saat room ditutup dan saat riwayat dipangkas.
- Biaya: kirim foto ≈ 6 baca + 3 tulis (+1 tulis `seen` tiap ≥ 15 detik); membuka foto = 1 baca besar (di-cache di HP, jadi sekali per foto per HP).

## Deploy
1. Timpa `admin-server/src/room.js` dan `index.js`, lalu jalankan ulang workflow "Deploy panel admin". Kolom dan tabel baru dibuat otomatis saat permintaan room pertama.
2. Tes lokal (Node 22+): `node --no-warnings admin-server/test/chat-image.test.mjs` dan `chat.test.mjs`, `room.test.mjs`, `contract.test.mjs`.
3. Urutan aman: deploy server DULU, baru bagikan APK. App baru terhadap server lama: ikon galeri tampil tetapi kirim foto gagal (404); app lama terhadap server baru: foto tampil sebagai gelembung kosong (keterangannya saja, kalau ada); aman, tidak crash.

## Batasan yang perlu kamu tahu
- Foto disimpan sebagai teks base64 di D1 (cara yang sama dengan chat teman, ±650 KB per foto). Kalau Live Room ramai, pindahkan ke R2 (angka 30 foto per room bisa dinaikkan di `CHAT_IMG_KEEP`).
- Foto dikirim sebagai JPEG: transparansi PNG hilang dan GIF hanya mengirim frame pertama.
- Belum ada tombol simpan / bagikan foto dari layar penuh, dan belum ada kamera langsung (hanya galeri, sesuai permintaan).

## Verifikasi (jujur)
Dikerjakan tanpa Android SDK dan tanpa Gradle.
- SUDAH dijalankan: semua tes server (`chat` 13, `chat-image` 12, `room` 21, `watch`, `voice`, `contract` 5, `watch-migration`) lulus; `ChatLog.kt` + `RoomModels.kt` dikompilasi dengan kompiler Kotlin 2.3.10 dan 9 pemeriksaan logika foto lulus (pending, confirm, pengambilalihan polling, jenis harus sama, dua foto beruntun, gagal/buang, pesan teks tak berubah); berkas Android yang disentuh lolos pemeriksaan sintaks parser Kotlin (tanpa error sintaks).
- BELUM: `./gradlew :app:compileDebugKotlin`, `:app:testDebugUnitTest` (termasuk `ChatLogTest` yang baru ditambah), lint, build APK, uji di HP, dan server di Cloudflare Workers sungguhan (tes memakai SQLite tiruan D1). Jangan anggap UI sudah terkompilasi.

## Yang perlu dicek saat build / di HP
1. Kompilasi `RoomChatImages.kt`, `ChatBubbleItem.kt`, `LiveRoomScreen.kt` (impor `Icons.Filled.Image`, `ImageDecoder`, `PhotoSendDialog`, `prepareJpeg`, `ChatFiles` yang `internal` di modul yang sama).
2. Dua HP di satu room: kirim foto dari A → B melihatnya dalam ±2,5 detik dengan foto profil + bingkai + aura A; ketuk → zoom (cubit, ketuk dua kali, ketuk untuk menutup).
3. Mode pesawat saat kirim → "Gagal terkirim" → nyalakan jaringan → "Coba lagi" → hanya satu foto muncul.
4. Foto sangat lebar (panorama) dan sangat tinggi (screenshot) tidak merusak tinggi gelembung.
5. Keyboard terbuka: bar input tetap pas di atas keyboard dengan ikon baru; dialog pratinjau + keterangan tidak tertutup keyboard.
6. Gabung room sesudah ada foto: foto lama tidak muncul (riwayat hanya sejak bergabung).
