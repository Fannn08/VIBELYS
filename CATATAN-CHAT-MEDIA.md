# Fase 2: room chat gaya WhatsApp (foto, pesan suara, wallpaper bersama) - belum dikompilasi

## Fitur
- Kirim foto: tombol galeri atau kamera di kotak ketik, ada pratinjau + keterangan sebelum dikirim. Foto dikecilkan otomatis (maks 1280 px, JPEG).
- Pesan suara: TAHAN tombol mic untuk merekam, LEPAS untuk kirim, GESER KELUAR dari tombol untuk batal. Maks 2 menit. Gelembung punya tombol putar/jeda, gelombang suara, dan durasi.
- Wallpaper room: menu titik tiga di header -> "Wallpaper chat". 12 tema bawaan atau foto dari galeri, atau hapus. Berlaku untuk KEDUA pihak: teman melihatnya otomatis dalam beberapa detik (ikut polling 2,5 detik).
- Gelembung otomatis lebih pekat saat ada wallpaper supaya tetap terbaca. Daftar obrolan menampilkan "Foto" / "Pesan suara" sebagai pesan terakhir.

## File
Server: admin-server/src/chat.js (kirim foto/suara, /v1/chat/media, /v1/chat/wall/set, /v1/chat/wall/get, migrasi kolom otomatis), index.js (rute), schema.sql
App: data/chat/ChatApi.kt, ui/screens/chat/ChatScreens.kt, ui/screens/chat/ChatMedia.kt (baru)

## Deploy
1. Jalankan ulang workflow "Deploy panel admin". Kolom baru (kind, media_id, dur) dan tabel chat_media + chat_wall dibuat otomatis, pesan lama tetap aman.
2. Build APK. Tidak perlu izin baru (RECORD_AUDIO sudah ada; kamera lewat aplikasi kamera bawaan).

## Batasan yang perlu kamu tahu
- Foto/suara disimpan sebagai teks base64 di D1 (maks ±650 KB foto, ±600 KB suara per berkas, 10 media/menit per pengguna). Belum ada penghapusan otomatis: kalau ramai, nanti pindah ke R2.
- Wallpaper hanya bisa diganti oleh dua orang di room itu, dan perubahan oleh siapa pun berlaku untuk keduanya.
- Notifikasi pesan baru belum ada (itu nomor 4 di daftar).

## Cek saat build
./gradlew :app:compileDebugKotlin
Titik yang paling mungkin perlu dibetulkan kalau error: ChatMedia.kt (ImageDecoder / MediaRecorder) dan ChatScreens.kt (ChatRoomScreen).
