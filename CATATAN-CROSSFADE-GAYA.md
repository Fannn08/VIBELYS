# Crossfade src-final + Kustomisasi gaya (paket setengah jadi, belum dikompilasi)

## Selesai
### Crossfade (dari VIBELYS src-final)
- `playback/service/Crossfader.kt` ditulis ulang. Crossfader "ekor" lama (pemutar ekor + handoff) DIHAPUS.
- Cara baru = src-final: sisa lagu = durasi fade -> lagu berikutnya mulai di pemutar kedua
  (`CrossmixHost.createIncoming`), langsung diserahkan ke sesi (`swapIn`), lalu rampa daya-sama
  (sin/cos) tiap 16 ms. Waktu rampa dihitung dari posisi lagu baru yang benar-benar terdengar
  (bukan jam dinding), jeda menahan kedua lagu, pemutar lama dilepas di akhir.
- `PlaybackService`: `CrossfadeHost` memakai mesin pemutar kedua yang sama dengan Crossmix; `tailRenderers` dibuang;
  `promote` dipecah jadi `promote` (Crossmix) dan `swapIn` (dipakai juga crossfade).
- Dilewati: repeat satu, tidak ada lagu berikut, album tanpa jeda (opsi), casting, sleep timer akhir lagu.

### Kustomisasi gaya
- Halaman baru Pengaturan > Tampilan > Kustomisasi (`StyleCustomizeScreen.kt`, rute `settings/customise`):
  kartu Gaya playlist / Gaya pemutar / Gaya beranda dengan pratinjau, persis dari src-final.
- `AppSettings`: `homeStyle`, `playlistStyle`, `playerStyle` (SharedPreferences).
- Gaya playlist: Flow (sampul penuh, judul kiri), Classic (sampul persegi di atas blur), Minimal (sampul kecil + judul) di `PlaylistScreen`.
- Gaya beranda: VIBELYS (carousel hero), Listen now (daftar), Hop in (kisi pilihan cepat = tampilan lama) di `HomeScreen`.
- String: `strings_styles.xml` (en, id, in).

### Fade saat jeda / putar / lewati (dari src-final)
- `zlys/playback/TransportTransitions.kt` (disalin dari src-final): jeda memudar lalu berhenti, putar memudar naik, lewati memudar keluar -> ganti lagu -> memudar masuk. Efek crossmix bisa dilapiskan (Echo, Rewind, Tape stop, Fade to far, Reverb wash, Filter sweep).
- `zlys/playback/TransportFadingPlayer.kt` (versi ringkas, tanpa DAC): pembungkus pemutar untuk sesi media, jadi tombol notifikasi, layar kunci, headset, dan tombol di aplikasi semuanya ikut fade.
- `PlaybackService`: `transport`, `TransportHost` (tidak fade saat cast / crossfade / Crossmix berjalan), `forSession()` membungkus pemutar lokal (pemutar cast tetap polos), `active` kini membuka pembungkus supaya `active === player` tetap benar. Volume tidak lagi ditimpa timer tidur/ticker selama fade (`transport.isFading`).
- `PlayerManager`: `next()`/`previous()` tidak lagi memanggil `play()` sesudah lewati (itu membatalkan fade). Ikon putar/jeda dan ketukan berikutnya mengikuti tujuan fade lewat `TransportState.intent`.
- Pengaturan: Audio Lab > Transisi, bagian baru "Transisi jeda, putar, lewati" (`TransportFadeSection.kt`): saklar, durasi 0,5-10 dtk, efek berlapis, dengan gambar kurva. Kunci: `transportFadeEnabled`, `transportFadeSeconds`, `transportEffect` (DataStore Audio Lab). Bawaan: aktif, 2 dtk, tanpa efek.
- String: `transport_*` di `strings_crossmix.xml` (en, id).

### Pemutar Flagship, tahap 1: latar Ambient
- Dibawa dari src-final: `ui/component/AgslShader.kt`, `ui/player/flagship/AmbientColors.kt` (dipasang ulang ke Coil 2), `AmbientBackdrop.kt`.
- `VyoraFullPlayer.FullPlayerContent`: dengan Gaya pemutar = Flagship (bawaan), latar pemutar penuh jadi warna sampul yang bergeser pelan (shader AGSL di Android 13+, gradien bergerak di bawahnya), dengan sedikit gelap di bawah. Latar hitam dan bingkai video tetap memakai jalur lama.
- Sisa Flagship (cover frost, baris kontrol Flagship, bottom bar, landscape, studio) bergantung pada glass kit (`GlassState`, `DownscaledBlur`, `drawGlassNode`, dst.) yang belum ada di 2.1.16; itu tahap berikutnya.

## Belum
- Gaya pemutar: kartu + pilihan tersimpan sudah ada, tapi pemutar Flagship/Turntable/iPod/Poster/dst. src-final
  (±100 file, bergantung Hilt + sistem skin) belum dibawa; pemutar 2.1.15 (`VyoraFullPlayer`) tetap dipakai. Ketuk kartu = toast "segera hadir".
- Blend skip (lewati sebagai crossfade di pemutar kedua) dan `startQueue` (antrean baru dari daftar) dari src-final belum dibawa; fade jeda/putar/lewati sudah (lihat bawah).
- Belum dikompilasi: cek di GitHub Actions. Titik yang paling mungkin perlu dibetulkan:
  `PlaybackService.CrossfadeHost`, `Crossfader.kt`, `HomeScreen.HeroCarousel`, `PlaylistScreen.Header`,
  dan yang baru: `PlaybackService.TransportHost`/`forSession`, `PlayerManager.isPlaying` (combine + stateIn), `TransportFadeSection.kt`.
