# Changelog

## 3.0.0
- Sampul animasi (Canvas) Spotify memakai cara pengambilan yang sama dengan VIBELYS 2.1.19
- Basis aplikasi baru dengan nama dan logo VIBELYS, id `com.zann.music`
- Pembaruan otomatis lewat server VIBELYS
- Logo, halaman Tentang (ZANN), dan QRIS milik VIBELYS
- Masuk dengan username dan password (sama seperti 2.1.x)
- Data dari build uji 3.0.0 sebelumnya (pustaka, sesi, cadangan) dipindahkan otomatis
- Profil: sampul video, animasi layar penuh dari bingkai saat profil dibuka, dan API Streak pemberian owner dipindahkan dari 2.1.19
- Edit profil: pilih lagu favorit (maks 3), sematkan badge (maks 6), dan statistik dengar HP hanya dikirim ke satu akun

## Tahap 3 lanjutan: Live Room dari 2.1.19 (belum dikompilasi)
- Suara tetap tersambung saat pindah halaman (VsRoomSession), foto di chat, volume per peserta, konfirmasi keluarkan/pindah host, musik dijeda saat nobar.
- Ditambah: pil kembali ke room, bingkai/aura peserta, kirim ulang pesan gagal, pemutar tautan web (sniffer) + HLS. Beranda/channel YouTube belum.
- Ditambah: beranda dan halaman channel YouTube untuk nobar (VsNobarBrowse, memakai engine).
- Beranda/channel YouTube sekarang memakai data youtube.com langsung (YtWeb), dengan avatar channel dan seluruh unggahan.
