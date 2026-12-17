# VIBELYS - Lirik Kinetik 3 (revisi "Aether kinetic2")

Taruh di atas source yang SUDAH berisi Aether kinetic2. Timpa semua; path sama dengan repo.
HAPUS file lama: app/src/main/kotlin/com/zann/music/feature/kinetic/KineticStyles.kt (digantikan file Style*.kt).

## Yang berubah dari kinetic2
- Dulu: 6 gaya, urutan hampir sama tiap lagu (hanya 4 variasi urutan). Sekarang: "Sutradara" (KineticDirector.kt)
  menyusun alur tiap lagu dari identitas lagu (songKey = id + judul): watak, palet, panjang adegan, urutan gaya,
  gerak transisi, dan variasi tata letak. Lagu sama = alur sama; lagu beda = alur beda.
- 5 watak: CODE_DARK (editor kode dominan), STORY_POP (notes/browser/chat/kertas/cari/bold berganti), CALM (serif, baris aktif, gerak halus),
  ENERGY (bold/stack/zine, cepat), MELANCHOLY (catatan ke layar kunci, serif, zine). Dipilih dari kata lirik (ID/EN) dan tempo.
- 6 gaya baru dari video: NOTES, BROWSER, PAPER, SEARCH, BOLD, ZINE (total 12).
- Gaya lama diperdalam: CODE (autocomplete, gutter, bilah status Ln/Col, tilt 3D, 3 bahasa), CHAT (bubble menumpuk, indikator mengetik),
  ACTIVE (kata menyala mengikuti waktu), NOTES_LOCK (stickman berjalan, payung, percikan hujan, jam dua warna).
- Transisi antar-adegan: flip 3D, slide, zoom, whip + blur gerak arah (BlurEffect, Android 12+; di bawahnya tanpa blur).
- Kecepatan ketik tidak lagi melar saat jeda ke baris berikut panjang; ada jeda ketik di spasi/tanda baca; jeda instrumental
  menampilkan latar bernapas + tiga titik.
- Sinkronisasi: semua dihitung dari currentPositionMs (tanpa animasi sendiri), aman untuk seek/pause/ganti lagu.
  Lirik tanpa timestamp dibagi rata ke durasi lagu; timestamp dipaksa naik.

## File
BARU/GANTI di feature/kinetic/: KineticTimeline, KineticDirector, KineticKit, KineticLyrics, StyleCode, StyleChatNotes, StyleWeb, StyleType, StylePaper
Diubah: feature/lyrics/LyricsPrefs.kt (LockLyricStyle + 6 nilai, pref lyrics_kinetic_style), LyricsSettings.kt (pilihan gaya panel + label),
LyricsPanel.kt (songKey + pilihan gaya), lockscreen/LockScreenActivity.kt (songKey), res/values(+en)/strings_lyrics.xml.

## Pengaturan
Lirik > Gaya lirik kinetik (nyalakan) > "Gaya lirik kinetik (panel lirik)": Otomatis (alur beda tiap lagu) atau satu gaya tetap.
Layar kunci memakai pilihan "Gaya lirik layar kunci" yang sama, kini dengan 12 gaya.

Belum dikompilasi (SDK Android tidak ada di sini); build lewat GitHub Actions dan kirim log bila ada error.
Foto di zine dibuat prosedural (halftone), tanpa aset gambar. Nama merek tidak dipakai (wordmark "Vibelys", ikon putar generik).
