# VIBELYS - Tahap 3: Dynamic Island (Sampul / Lirik / Equalizer)

Taruh file-file ini di atas source 3.0.1 (sudah termasuk Tahap 1 + 2). Timpa semua file; path sama dengan di repo.
Hanya Dynamic Island yang disentuh (chat, profil, dan lainnya tidak). Tidak ada tumpang tindih dengan file Tahap 1-2.

## File baru
- feature/island/IslandModes.kt          PillMode (COVER, LYRIC, EQ) + PillModeState (state, spring per wajah, arah geser, titik indikator)
- test/.../island/IslandModesTest.kt     11 tes untuk state mode (tanpa kelas Android)

## File berubah (timpa, utuh)
- feature/island/IslandMotion.kt         Spring.snap(value, now) dan Spring.mode()
- feature/island/IslandPrefs.kt          pref ModeSwitch (island_mode_switch), ViewMode (island_view_mode); IslandConfig.modeSwitch
- feature/island/IslandLook.kt           lebar pill tetap 240 dp saat mode aktif (jendela tidak berubah ukuran saat ganti mode)
- feature/island/IslandRenderer.kt       tiga wajah pill digambar dengan bobot (cross-fade + geser 14 dp), titik indikator, selector di kartu
- feature/island/IslandController.kt     gesture geser, state mode, simpan/pulihkan mode, pengaturan laju frame, lirik dicari saat wajah Lirik aktif
- feature/island/IslandSettings.kt       saklar "Ganti isi pill dengan geser" + pilihan "Tampilan pill" (preview ikut)
- res/values/strings_island.xml, res/values-en/strings_island.xml   6 string baru

## Cara pakai
- Geser pill ke kiri = mode berikutnya, ke kanan = sebelumnya (Sampul -> Lirik -> Equalizer -> Sampul). Ada getar ringan dan tiga titik penanda yang hilang sendiri.
- Di kartu yang terbuka: tombol kapsul 3 ikon di kiri tombol putar (hanya muncul kalau kartu cukup lebar).
- Pengaturan > Dynamic Island > Pill: saklar dan pilihan mode. Saat saklar mati, pengaturan "Isi" yang lama dipakai lagi seperti sebelumnya.
- Mode terakhir diingat setelah app dimulai ulang. Kalau "Tampilkan lirik" mati, wajah Lirik dilewati.

## Sinkron dan tidak lag
- Mode hanya mengubah apa yang digambar; player, posisi, dan baris lirik tetap dibaca dari pemutar yang sama.
- Equalizer bergerak saat memutar dan diam saat jeda (pakai eqLevel yang sama dengan sebelumnya).
- Bobot tiap wajah dari spring tertutup (tanpa integrasi), wajah yang bobotnya < 1 % tidak digambar, tidak ada alokasi per frame.
- Frame penuh hanya selama transisi (~0.4 dtk); setelah itu kembali ke laju hemat seperti sebelumnya.
- Lirik hanya dicari online untuk wajah yang sedang dipilih.

## Yang perlu diketahui
- Wajah Sampul = sampul + judul bergulir; Lirik = baris lirik di tengah (judul kalau belum ada baris); Equalizer = equalizer di tengah pill.
- Karena lebar pill dikunci minimal 240 dp (seperti pill lirik), pill pengguna lama yang lebarnya 190 dp jadi 240 dp. Matikan saklar untuk kembali ke perilaku lama.
- Belum dikompilasi penuh (SDK Android tidak ada di sini). Logika state diuji: ./gradlew :app:testDebugUnitTest --tests "*IslandModesTest"
