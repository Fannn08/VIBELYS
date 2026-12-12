# Changelog

## 3.0.0
VIBELYS dibangun ulang di atas basis baru: tampilan, pemutar, dan fitur sosialnya diperbarui.

### 🎨 Canvas Spotify dan pemutar
- Sampul animasi (Canvas) Spotify diperbaiki, termasuk di HP yang gagal memeriksa sertifikat Spotify
- Sampul layar penuh, pilihan latar pemutar, warna tombol, dan gaya slider
- Mode performa (Otomatis, Hemat, Seimbang, Maksimal, Kustom) sesuai kemampuan HP

### 👤 Akun dan profil
- Masuk atau daftar cukup dengan username dan password; akun 2.1.x tetap bisa dipakai
- Profil baru: sampul foto atau video, aura, bingkai, efek nama, centang, bio, dan lagu yang sedang didengar
- Animasi bingkai layar penuh saat profil dibuka
- Edit profil: pilih sampai 3 lagu favorit dan sematkan sampai 6 badge
- Statistik dengar (waktu, lagu, streak) di profil, dan API Streak pemberian owner
- Kartu profil di tab Kamu

### 💬 Teman, chat, dan Live Room
- Daftar teman, chat teks, dan streak pertemanan
- Live Room publik atau privat, dengan voice chat, foto di chat, dan volume per peserta
- Nobar YouTube: pilih kualitas video, chat melayang saat layar penuh, dan live chat YouTube

### 🎮 Discord
- Halaman Discord lengkap: gambar, teks, tombol, jenis aktivitas, status, dan pratinjau

### 🔄 Pindah dari 2.1.x
- Lagu, lagu disukai, playlist, riwayat putar, dan riwayat cari dipindahkan otomatis
- Login YouTube, pengaturan, antrean, dan unduhan **tidak ikut**; masuk dan atur lagi setelah update

## Tahap 3 lanjutan: Live Room dari 2.1.19 (belum dikompilasi)
- Suara tetap tersambung saat pindah halaman (VsRoomSession), foto di chat, volume per peserta, konfirmasi keluarkan/pindah host, musik dijeda saat nobar.
- Ditambah: pil kembali ke room, bingkai/aura peserta, kirim ulang pesan gagal, pemutar tautan web (sniffer) + HLS. Beranda/channel YouTube belum.
- Ditambah: beranda dan halaman channel YouTube untuk nobar (VsNobarBrowse, memakai engine).
- Beranda/channel YouTube sekarang memakai data youtube.com langsung (YtWeb), dengan avatar channel dan seluruh unggahan.
