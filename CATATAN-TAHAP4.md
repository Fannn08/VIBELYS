# VIBELYS - Tahap 4: Chat

Taruh di atas source 3.0.1 yang SUDAH berisi Tahap 1-2 dan Tahap 3. Timpa semua; path sama dengan di repo.

## File
- feature/vsocial/VsChatUi.kt   (BARU: seluruh ruang chat)
- feature/vsocial/VsUi.kt       (chat lama dihapus, memanggil VsChat)
- feature/vsocial/VsApi.kt      (basis versi Tahap 1-2; + media dan durasi pesan)
- ui/player/PlayerSheetHost.kt  (mini player disembunyikan selama ruang chat terbuka)

## Isi
- Kolom ketik mengikuti keyboard; musik tetap jalan.
- Bubble gaya WhatsApp, tanggal, jam, centang; teks gagal bisa diketuk untuk kirim ulang.
- Wallpaper: 6 warna atau dari galeri. Tersimpan di server (dipakai kedua pihak) dan di HP.
- Stiker bawaan, buat stiker dari foto (+ tulisan), emoji.
- Voice note: ketuk mic, ketuk kirim; maksimal ±3 menit; musik dijeda saat rekam/putar.
- Kirim foto. Tekan lama pesan untuk menghapus.

Server: tidak ada perubahan kode (chat.js sudah mendukung media dan wallpaper).
Belum dikompilasi (SDK Android tidak ada di sini).
