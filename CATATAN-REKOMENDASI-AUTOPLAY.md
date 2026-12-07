# Rekomendasi lagu berikutnya (Autoplay) — diambil dari src-final

## Kenapa sebelumnya terasa tidak enak
- Autoplay hanya mau memasukkan lagu yang SUDAH dikenal (antrean, favorit, riwayat, playlist). Lagu baru dari radio dibuang, jadi rekomendasi cuma mengulang lagu lama.
- Radio hanya diambil halaman pertamanya, dan tiap kali antrean habis radio dimulai lagi dari awal.
- Tidak ada cadangan kalau radio kosong, dan tidak ada cara menyembunyikan lagu yang tidak cocok.

## Yang berubah (mengikuti antrean tak berujung di src-final)
- `data/library/AutoplayEngine.kt` (baru): 1) lanjutkan radio berjalan ke halaman berikutnya, 2) radio baru dari lagu di ujung antrean (seed bergeser maju), 3) daftar "terkait", 4) lagu artis seed. Lagu baru boleh masuk; yang dibuang hanya yang sudah di antrean, rekaman kembar, dan lagu yang disembunyikan.
- `data/library/NotRecommended.kt` (baru): daftar lagu "jangan rekomendasikan lagi". Menu lagu > "Jangan rekomendasikan lagi" (hanya lagu YouTube).
- `data/youtube/YtMusicRadio.kt` (baru): radio lewat YouTube Music (`youtubei/v1/next`, klien WEB_REMIX, `RDAMVM<id>`) seperti `YouTube.next` di src-final, termasuk lanjutan halaman, ikut daftar automix, dan membawa sesi YouTube-mu kalau sudah login (radio personal). Kalau gagal/kosong, otomatis jatuh ke mix YouTube lewat NewPipe.
- `YouTubeClient`: `radioPage`, `radioMore` (halaman radio, YT Music dulu lalu NewPipe), `related`, `artistSongs`.
- `Recommend.extend`: parameter `relaxed` (tanpa batas per artis) untuk radio kecil.
- `PlaybackService.maybeAutoplay` memakai AutoplayEngine; `PlayerManager.startRadio/playWithRecommendations` memakai radio berhalaman + penyaring yang sama.
- Tes: `AutoplayEngineTest`, `YtMusicRadioTest`.

## Catatan: kenapa bukan modul InnerTube src-final
Modul itu 106 file dengan dependensi baru (ktor, brotli, compileSdk 37, JVM 21) dan versi NewPipe berbeda; tanpa bisa membangunnya di sini terlalu mungkin merusak build. Sebagai gantinya dipakai klien ringan yang memanggil endpoint YouTube Music yang sama (`next`) lewat klien OkHttp/org.json yang sudah ada di 2.1.17.

## Tidak ikut
Mesin putar (MusicService src-final) dan gaya player (Flagship, iPod, Bedside, Styles) TIDAK dipindah: arsitekturnya beda total (paket com.zann.zlys, Hilt/Room, 65 ribu baris UI).

## Pembaruan: antrean mengikuti YouTube Music
- Radio YouTube Music dipakai sesuai urutan aslinya: tanpa batas per artis, video tidak dibuang. Yang dilewati hanya lagu kembar dan yang disembunyikan.
- Sisa halaman radio disimpan, lalu radio yang sama dilanjutkan (PlayerManager dan PlaybackService berbagi `AutoplayEngine.shared`).
- Autoplay menunggu selama radio awal dimuat, supaya antrean tidak terisi dobel.
- Beranda: Quick Picks, Terakhir diputar, Replay, dan Favorit memutar radio dari lagu yang diketuk.

## Pembaruan: menu "Buat Stasiun" dihapus
- Item "Buat Stasiun" di menu lagu (`SongMenu.kt`) dihapus: antrean sudah otomatis mengikuti radio YouTube Music, jadi tombol itu hanya mengulang hal yang sama.
- String `create_station` dihapus dari semua bahasa.
- `PlayerManager.startRadio` tetap ada karena masih dipakai kartu "Stasiun untuk Kamu" di Beranda.
