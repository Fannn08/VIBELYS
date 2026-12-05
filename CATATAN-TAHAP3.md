# Tahap 3: Hapus pesan chat + Import SoundCloud (belum dikompilasi)

## 1. Hapus pesan (tekan lama)
- Tekan lama gelembung pesan -> dialog "Hapus pesan?".
  - **Hapus untuk Saya**: pesan hilang dari layar kita saja (pesan masuk maupun keluar). Disimpan di server, jadi ikut hilang di HP lain milik akun yang sama.
  - **Hapus untuk Semua**: hanya pesan milik kita. Isi (teks/foto/suara/stiker) dibuang dari server; kedua pihak melihat "🚫 Pesan ini telah dihapus". Berlaku juga di daftar obrolan (pesan terakhir).
  - Pesan yang masih dikirim tidak bisa dihapus; yang gagal terkirim bisa dibuang ("Hapus pesan").
- Berfungsi di atas foto, pesan suara, dan stiker (tekan lama tidak membuka foto).
- Streak tidak berubah (pesan yang dihapus tetap dihitung untuk streak hari itu).
- Tidak ada batas waktu: pesan lama pun bisa dihapus untuk semua (ubah di `chatDelete` kalau mau dibatasi, mis. 2 hari).
- Foto/suara yang sudah tersimpan di cache HP penerima tidak ikut terhapus dari HP itu.

File: `admin-server/src/chat.js` (+ `index.js`, `schema.sql`), `data/chat/ChatApi.kt`, `ui/screens/chat/ChatScreens.kt`.
Server: rute baru `POST /v1/chat/delete {with,id,scope:"me"|"all"}`; kolom baru `chat_msgs.deleted_all` dan tabel `chat_hidden` dibuat otomatis (aman dijalankan berulang). Respons `/v1/chat/messages` kini membawa `gone` dan `hidden` supaya perubahan pada pesan lama sampai ke klien lewat polling 2,5 detik.
Logika server sudah diuji dengan SQLite tiruan (pengirim/penerima, hapus untuk semua oleh non-pengirim ditolak, polling, daftar obrolan).

## 2. Import dari SoundCloud
Perpustakaan -> "Import dari SoundCloud".
1. Tempel link playlist / album (set) / satu lagu (boleh teks bagikan lengkap atau link pendek on.soundcloud.com).
2. **Lihat isinya**: tampil cover asli, nama, pemilik, jumlah lagu + total durasi, lalu semua lagu sesuai urutan aslinya (nomor, cover, judul, artis, durasi).
3. **Import ke Perpustakaan**: tiap lagu dicocokkan ke YouTube Music (pencocok yang sama dengan import Spotify) lalu disimpan sebagai playlist baru bernama sama dengan aslinya, urutan sama. Lagu yang tidak ketemu ditampilkan di akhir.

Cara baca SoundCloud: NewPipe Extractor (sudah ada di proyek), tanpa akun dan tanpa API key.
Judul bergaya "Artis - Lagu" otomatis dipecah jadi artis dan judul (dipakai untuk tampilan dan pencarian).

File baru: `data/importer/SoundCloudImport.kt`, `ui/screens/settings/SoundCloudScreens.kt`, `res/values{,-id}/sc_strings.xml`, `test/.../SoundCloudImportTest.kt`.
Diubah: `LibraryPages.kt`, `LibraryScreen.kt`, `VyoraAppRoot.kt` (rute + baris menu).

Batasan:
- Link profil/artis (soundcloud.com/nama) belum didukung: muncul pesan agar membuka playlist/album/lagunya dulu.
- Lagu disimpan sebagai lagu YouTube Music hasil pencocokan (bukan file SoundCloud), jadi cover/judul di Perpustakaan mengikuti YouTube Music; tampilan SoundCloud asli ada di layar pratinjau. Lagu yang hanya ada di SoundCloud (remix/bootleg) bisa tidak ketemu.
- Playlist SoundCloud privat tidak bisa dibaca; link rahasia (…/s-xxxx) bisa.
- Tidak saya bisa kompilasi atau uji ke SoundCloud langsung di sini.

## Deploy
1. Jalankan ulang workflow "Deploy panel admin" (server berubah: hapus pesan).
2. Build APK seperti biasa.

## Cek saat build
`./gradlew :app:compileDebugKotlin`
Titik yang paling mungkin perlu dibetulkan: `ChatScreens.kt` (`longPressFirst`: `withTimeoutOrNull` milik `AwaitPointerEventScope`) dan `SoundCloudImport.kt` (pemanggilan NewPipe: `PlaylistInfo.getInfo/getMoreItems`, `StreamInfo.getInfo`).
