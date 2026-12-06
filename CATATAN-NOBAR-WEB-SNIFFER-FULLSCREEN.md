# Nobar: Universal Web Stream Sniffer + layar penuh (2.1.17)

## Alur tautan web
1. Host menempel tautan `https://...` -> `WatchSources.parse` (klien) dan `parseSource` di `room.js` (server) menerimanya sebagai `direct`.
   Yang tetap ditolak: http, user:password, port selain 443, host lokal/privat, YouTube sebagai `direct`, dan ekstensi jelas bukan video (js, css, gambar, arsip, program, dokumen).
   Server hanya menyimpan teks URL; tidak pernah membukanya.
2. Setiap perangkat (Host dan penonton) memutar sendiri: `ExoWatchPlayer.buildSource` -> `DirectStreamProbe`.
   - Ekstensi video / HLS -> diputar langsung seperti biasa.
   - Halaman HTML (`NOT_MEDIA`) -> `WebStreamSniffer.sniff` membuka halaman di WebView tersembunyi (JS aktif, 1280x720 di luar layar),
     `shouldInterceptRequest` menangkap `.m3u8 / .mp4 / .webm / .mkv` atau respons `video/*` / `application/vnd.apple.mpegurl`.
   - Hasilnya (URL + `Referer`, `User-Agent`, dan `Origin`/`Cookie` bila ada) dipasang ke `DefaultHttpDataSource.Factory().setUserAgent(...).setDefaultRequestProperties(...)`.
   - Cadangan: tautan tanpa ekstensi yang gagal diputar langsung dicoba lewat sniffer satu kali.
3. Alasan tiap perangkat mencari sendiri: URL stream sering terikat IP/token, jadi tidak aman dibagikan lewat server.
   Sinkronisasi posisi memakai `WatchSync` yang sudah ada; penonton menyusul ke posisi Host setelah stream ditemukan.

## Pemblokir iklan / popup (dasar)
Host iklan dijawab kosong, jendela baru ditolak, alert/confirm/prompt dibatalkan, skema non-http(s) diblokir,
navigasi ke situs lain setelah halaman termuat diblokir, video halaman disenyapkan, WebView dihancurkan begitu stream ditemukan.
Batas waktu pencarian 30 detik.

## Pemutar & layar penuh (`WatchSection.kt`, `WatchSeekBar.kt`)
- Kontrol (Play/Pause Host, +-10 dtk, `0:06 / 5:25`, ikon layar penuh, `WatchEdgeSeekBar` di tepi bawah) hilang 3 detik setelah sentuhan terakhir selama video diputar; tetap tampil saat jeda, galat, atau seekbar digeser.
- Layar penuh = `Dialog` penuh layar: System Bars disembunyikan, layar tetap menyala, orientasi `SCREEN_ORIENTATION_SENSOR_LANDSCAPE`.
  Keluar (tombol, ikon, Back HP, atau nobar dihentikan) -> `SCREEN_ORIENTATION_UNSPECIFIED`.
  `MainActivity` sudah menangani `configChanges`, dan pemutar milik `RoomSession`, jadi video dan voice chat tidak putus.

## Tes
- `WatchUniversalLinkTest`, `WebStreamSnifferTest` (Kotlin), `admin-server/test/watch.test.mjs` (Node).

## Perbaikan: iklan pra-tayang terputar menggantikan film
Gejala: situs seperti IDLIX memutar iklan 30 dtk dulu; sniffer dulu mengambil stream PERTAMA yang tertangkap (= iklan) sehingga nobar memutar iklan.
Sekarang setiap kandidat dinilai di thread latar (`Verdict`):
- `isAdLikeUrl`: nama jalur/host jelas iklan (ads, preroll, vast, iklan, promo, ...) -> diabaikan.
- HLS: unduh playlist (master -> varian pertama); VOD < 120 dtk = iklan, VOD panjang / live = film (`hlsVodSeconds`).
- Berkas (mp4/webm/mkv): ukuran lewat `Content-Range`; < 20 MB = iklan, lebih besar = film.
- Tidak bisa dinilai = `UNKNOWN`: dipakai bila 12 dtk berlalu tanpa film terkonfirmasi, atau mendekati batas waktu (iklan terkonfirmasi tidak pernah dipilih).
- Iklan dilewati: tiap ~1,8 dtk video <= 2 menit dilompatkan ke akhir dan tombol "Lewati/Skip" yang aktif diklik, supaya pemutar halaman lanjut meminta film aslinya.
- Batas waktu 30 -> 60 dtk, percobaan putar otomatis 14 -> 30 kali.
