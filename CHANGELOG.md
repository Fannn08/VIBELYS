# Changelog

## 2.1.19
- 🔁 Rekomendasi Autoplay: mesin autoplay baru dan daftar "Tidak direkomendasikan"
- 📻 Radio YouTube Music
- 🔥 API Streak dengan backup OTA, dan pemberian Flame dari server admin
- 🛠️ Skrip publish-update.sh untuk menerbitkan pembaruan

## 2.1.18
- Nobar YouTube live dan live chat
- Pilihan gaya pemutar

## 2.1.17
### 🔴 Nobar: Siaran Langsung + Live Chat
- ▶️ Video YouTube yang sedang live diputar lewat manifes HLS
- 💬 Tab **Live Chat** (hanya baca) muncul di room saat video sedang live
- 🎛️ Gaya Flagship: ikon play/jeda dan loncat beranimasi dari src-final
- 🎨 Gaya pemutar bisa dipilih di Kustomisasi: Flagship, Turntable, iPod, Poster, Timeline, Lyrics stage, Bedside clock, Bedside

### 🖼️ Live Room: Kirim Foto di Chat
- 📎 Ikon galeri di kolom `Tulis pesan…`: pilih foto dari HP (`GetContent`), lihat pratinjau, tambahkan keterangan (boleh kosong), lalu kirim
- 💬 Foto tampil rapi di gelembung chat lengkap dengan foto profil, bingkai, dan aura pengirim; muncul langsung dengan status "Mengirim…", gagal bisa "Coba lagi" tanpa foto ganda
- 🔍 Ketuk foto untuk layar penuh: cubit untuk zoom (1x–5x), ketuk dua kali 2,5x, ketuk sekali atau Back untuk menutup
- 📺 Layar penuh video: foto di overlay chat tampil sebagai penanda 📷 + keterangan
- 🗄️ Server (`room.js`, `index.js`) BERUBAH, deploy dulu sebelum APK: endpoint `chat/image` + `chat/media`, kolom `kind` / `media_id` + tabel `live_room_media` (migrasi otomatis), isi foto dicek (bukan sekadar nama mime), anti-spam 6 foto/menit, hanya 30 foto terbaru per room yang disimpan, riwayat foto hanya sejak bergabung, foto terhapus saat room ditutup

### 📺 Nobar: Halaman Channel
- 👆 Foto profil dan nama channel di kartu Beranda YouTube serta di Detail Nonton kini bisa diketuk oleh Host
- 📄 Halaman video khusus channel: header (foto, nama, jumlah subscriber kalau tersedia), kolom cari judul di dalam channel, dan daftar video channel lewat ekstraktor channel NewPipe
- ▶️ Memilih video dari halaman channel langsung memutarnya untuk seluruh room; judul, nama channel, dan foto channel ikut tersinkron
- 🔎 Pencarian di channel memuat halaman berikutnya otomatis selagi hasilnya masih sedikit; ada tombol "Muat video lebih banyak"
- 🗄️ Server tidak berubah

### 📺 Nobar Bagian 2: Detail Nonton + Kualitas Video
- 🧾 Panel **Detail Nonton** di bawah pemutar: judul lengkap video (ketuk "Selengkapnya" untuk membuka semua baris), nama channel pemilik video, dan siapa yang mengontrol putaran. Judul dan channel disimpan di server saat Host memilih video, jadi semua anggota room melihat yang sama
- 🎚️ **Pilihan kualitas** Auto / 360p / 720p / 1080p lewat TrackSelector ExoPlayer: tombol roda gigi di kontrol pemutar (kecil maupun layar penuh) dan baris "Kualitas" di Detail Nonton. Pilihan hanya berlaku di HP sendiri dan diingat; posisi dan putar/jeda tetap mengikuti Host
- 🔧 YouTube kini diputar adaptif (trek video-only per resolusi + audio disusun jadi manifes DASH di perangkat); kalau gagal otomatis kembali ke stream gabungan seperti sebelumnya
- 💬 Layar penuh: pesan chat baru muncul sebentar di atas video, tombol **Chat** di bar atas menyematkannya terus
- 🗄️ Server: kolom `channel` di tabel nobar (migrasi otomatis, aman untuk tabel lama; klien lama tetap jalan)
- 📦 Dependensi baru: `media3-exoplayer-dash`

### 📺 Nobar: Beranda YouTube
- 🏠 Tombol Nobar di Live Room kini membuka Beranda YouTube (kolom cari + chip kategori + kartu video dengan thumbnail, durasi, judul, nama channel, jumlah tonton); kolom tempel tautan dihapus
- 🔎 Cari video langsung di dalam aplikasi, lengkap dengan saran ketikan; menggulir sampai dekat ujung memuat halaman berikutnya
- 🔴 Siaran langsung ditandai LANGSUNG dan punya kategori sendiri
- ▶️ Mengetuk kartu memutar video itu untuk semua anggota room (judul asli ikut tersimpan di server)

### 📺 Nobar: semua tautan web + layar penuh
- 🌐 Host bisa menempel tautan halaman web https apa saja (situs streaming, pemutar pihak ketiga, atau video langsung): video aslinya dicari otomatis di latar belakang (Universal Web Stream Sniffer), lengkap dengan Referer dan User-Agent supaya tidak 403
- 🛡️ Pemblokir iklan dan popup dasar saat mencari video
- ▶️ Pemutar ala YouTube: kontrol transparan hilang sendiri setelah 3 detik, tampil saat disentuh (Play/Pause untuk Host, waktu 0:06 / 5:25, seekbar tipis di tepi bawah)
- ⛶ Ikon Layar Penuh: landscape, System Bars tersembunyi; keluar lewat tombol atau Back HP dan kembali ke portrait tanpa memutus video maupun voice chat
- ⏩ Host: ketuk dua kali sisi kiri / kanan video untuk mundur / maju 10 detik
- 🎯 Tautan situs streaming kini memutar FILM-nya, bukan iklan pra-tayang: kandidat stream dinilai (nama iklan, durasi HLS, ukuran berkas), iklan dilewati otomatis (tombol Lewati / lompat ke akhir), batas pencarian 60 detik

### 🔀 Crossfade & transisi
- 🔀 Crossfade ditulis ulang: lagu berikutnya mulai di pemutar kedua lalu dicampur halus saat lagu sekarang hampir habis
- 🎚️ Jeda, putar, dan lewati kini memudar lembut (bisa diatur di Audio Lab > Transisi)

### 🎨 Kustomisasi gaya
- 🖌️ Halaman baru Pengaturan > Tampilan > Kustomisasi: pilih gaya playlist, gaya pemutar, dan gaya beranda
- 🌈 Latar pemutar penuh kini bergeser pelan mengikuti warna sampul

## 2.1.16
### 🎛️ Audio Lab
- 🏷️ Menu Equalizer di halaman Kamu diganti namanya menjadi Audio Lab
- 🎚️ Audio Quality aktif: pilih kualitas Wi-Fi, data seluler, dan unduhan langsung dari Audio Lab
- 🔀 Transition aktif: atur crossfade dan durasinya dari Audio Lab
- 🔌 Audio Pass aktif: pilih format keluaran (16-bit atau float 32-bit) dan utamakan USB DAC
- 📊 Kartu di Audio Lab menampilkan status terkini, tidak lagi "Segera hadir"
- 🎧 Crossmix penuh: lagu dicampur mengikuti beat dengan puluhan gaya (silk blend, bass swap, echo out, backspin, tape stop, dll.)
- 🔀 Transition punya empat mode: Off, Auto crossfade, Manual crossfade, dan Crossmix, lengkap dengan panjang, tempo, gaya, stunts, dan album tanpa jeda
- ⚠️ Crossmix dilewati untuk keluaran hi-res/float, file surround, ulang satu lagu, casting, dan skip silence

## 2.1.15
### 👤 Profil di room chat
- 🖼️ Ketuk foto atau nama di atas room chat, lalu pilih Lihat Profil atau Lihat Foto Profil
- 🔍 Foto profil layar penuh: cubit untuk zoom, ketuk dua kali untuk perbesar, geser saat diperbesar
- ↩️ Tombol kembali di profil teman langsung membawamu ke room chat yang sama

### ✏️ Nama kontak
- 🏷️ Ganti nama kontak sesukamu: tekan lama nama di daftar Teman atau Pesan, atau lewat menu titik tiga di room chat
- 🔒 Hanya terlihat olehmu, nama asli akun orang lain tidak berubah

### 🔔 Notifikasi instan
- ⚡ Pesan baru, permintaan pertemanan, dan permintaan diterima langsung muncul dalam hitungan detik
- 👆 Ketuk notifikasi untuk langsung masuk ke room chat
- 🛡️ Isi pesan tidak pernah lewat server notifikasi

### 🔄 Update
- 📲 Nama paket tetap sama, jadi bisa langsung diperbarui di atas versi lama tanpa hapus data

## 2.1.14
### 💬 Chat media
- 📷 Kirim foto dan pesan suara di chat
- 🗑️ Tekan lama pesan: Hapus untuk Saya atau Hapus untuk Semua (pesan diganti "Pesan ini telah dihapus")

### 📥 Import
- ☁️ Import dari SoundCloud di menu Perpustakaan: lihat cover, judul, artis, dan urutan playlist/album aslinya, lalu simpan sebagai playlist

### 🎨 Fase 3
- ✨ 15 animasi baru dan 10 sampul eksklusif
- 🏅 Badge 3D, warna centang dan tag bebas
- 🔔 Notifikasi baru: pesan, pertemanan, hadiah, streak

### 🔄 Update
- 📲 Nama paket tetap sama, jadi bisa langsung diperbarui di atas versi lama tanpa hapus data

## 2.1.13
### 🧹 Profil
- 🗑️ Kartu ID dihapus dari halaman profil

### 🔄 Update
- 📲 Nama paket tetap sama, jadi bisa langsung diperbarui di atas versi lama tanpa hapus data

## 2.1.7
### 🎭 Animasi profil baru (26 animasi)
- ✨ Pengganti Sampul Efek dan Profil Efek: 26 animasi, dipakai di semua tempat (profil, Beranda, avatar teman)
- 👻 Animasi seram: Hujan Darah, Kawanan Kelelawar, Kabut Hantu Seram, Api Neraka, Mata Iblis, Arwah Biru
- 🌸 Animasi lucu pink: Hati Pink Manis, Kelopak Sakura Pink, Gelembung Permen Pink, Bintang Pink Glitter, Jejak Kucing Pink
- 🎆 Partikel lebih padat dan efek di seluruh halaman aplikasi
- 🏷️ Di Edit Profil, label "Sampul efek" diganti "Animasi"

### 🎬 Sampul video terlihat teman
- 📹 Video sampul profil kini bisa dilihat teman (maks. sekitar 6 MB; video lebih besar tetap tampil sebagai poster)

### 🎤 Mode lirik
- 📝 Pilihan baru Mode lirik: Realtime (dengan sapuan karaoke, gulir otomatis, dan efek) atau Standar (tanpa efek tersebut)

### 🎮 Discord lebih stabil
- 🟢 Status Discord tidak lagi sering putus saat lirik berganti cepat
- 💤 Setelah lagu berhenti atau dijeda, status tetap online 10 menit (aktivitas dikosongkan) sehingga tidak offline di antara lagu
- 🔄 Sambung ulang Discord lebih cepat (jeda maksimal 30 detik)

### 🛠️ Perbaikan
- 🖼️ Sampul foto teman yang sebelumnya tidak tampil kini tampil kembali

## 2.1.5
### 🛠️ Perbaikan crash
- 🎬 Aplikasi tidak lagi keluar sendiri (force close) saat membuka profil yang sampulnya video. Pemutar video sampul ditulis ulang: lebih stabil, tidak bocor memori, dan kalau videonya bermasalah yang tampil gambar bingkai pertamanya

### ✨ Efek eksklusif tembus ke Beranda
- 🏠 Semua bingkai dan sampul eksklusif kini ikut memancar di Beranda, bukan hanya sakura dan rose gold: badai (hujan dan kilat), imut (gelembung dan hati), gotik (kabut dan kelelawar), serta hantu (kabut dan mata berkedip)
- 🌠 Efek sampul sekarang memenuhi seluruh Beranda
- 🎆 8 efek eksklusif baru yang lebih ramai: Kembang Api, Prisma Pelangi, Vaporwave, Kristal Es, Api Biru, Disko Neon, Sihir Ungu, dan Glitter Emas
- 🔑 Kunci admin: `pfx_firework`, `pfx_prism`, `pfx_vapor`, `pfx_crystal`, `pfx_blueflame`, `pfx_disco`, `pfx_magic`, `pfx_glitter` (sudah ada di panel admin; admin-server perlu di-deploy ulang)

### 👀 Sampul terlihat semua orang
- 🖼️ Foto sampul profil kini terlihat oleh teman dan orang lain, tidak lagi bergantung pada pengaturan profil publik
- 🎞️ Sampul video ikut diunggah sebagai gambar poster (bingkai pertama video) supaya orang lain tidak melihat sampul kosong

### 🕘 Riwayat
- 🎵 Daftar riwayat sekarang menampilkan thumbnail sampul lagu beserta judul dan artisnya

### 📊 Statistik dan recap
- 🧩 Statistik, Recap, dan Top Listener digabung jadi satu halaman bertab
- 📈 Tab Statistik kini lengkap: waktu dengar, grafik harian, hari aktif, streak, artis dan lagu teratas

### 🧭 Menu dirapikan
- 👤 Halaman Kamu disusun ulang: akun utama dengan tag, streak, kelola akun, riwayat, statistik dan recap, dengar bersama + kenali lagu + teman, equalizer, akun YouTube Music dan Spotify berdampingan, lalu pengaturan dan tentang
- ⚙️ Menu lainnya dipindah ke halaman Pengaturan dan dikelompokkan: Suara dan pemutaran, Efek tampilan, Bahasa dan konten, Penyimpanan, Integrasi, serta Privasi dan riwayat (termasuk sakelar profil publik)

## 2.1.3
### 🌸 Sakura Bloom dibuat 3D seperti Discord
- 💗 Bingkai **Sakura Bloom** dirombak: cincin pink mengkilap dengan pantulan cahaya, pendar pink berdenyut, bunga sakura 3D (kelopak berbayang, putik emas), hati 3D mengkilap, gelembung kaca bening, dan kilau bintang berkedip
- 🍃 Kelopak sakura 3D berputar mengorbit foto dan berjatuhan di Beranda dan animasi buka profil

### 💀 Horor Tinta kembali, gaya manga Discord
- 🖤 Bingkai **Horor Tinta (Hantu)**: tengkorak berambut mengintip, jari tulang merayap di tepi, kelabang menyusuri cincin; garis tinta bergetar seperti gambar tangan
- 😬 Sampul **Horor Tinta: Seringai**: tekstur halftone, tangan pucat merayap dari sisi, seringai bergigi turun dengan air liur menetes
- 🎬 Animasi buka profil: layar meredup, tangan merayap, seringai turun; di Beranda pinggir layar menggelap dan abu putih jatuh pelan
- 🔑 Kunci admin: `frm_inkghoul` dan `cvr_inkmaw` (sudah ada di panel admin)

### 🌸 Sampul eksklusif baru: Sakura Mekar
- 🖼️ Bingkai bunga sakura jadi sampul beranimasi: tiap sudut bergoyang dan bernapas sendiri, ada pendar pink, kilau cahaya menyapu bunga, kelopak 3D berjatuhan, dan bintang berkedip
- 🏠 Di Beranda, sampul ini menjatuhkan hujan sakura; diberikan admin lewat kunci `cvr_sakura` (sudah ada di daftar panel admin)

### 🐦‍⬛ Sampul eksklusif baru
- 🖤 Sampul eksklusif **Gagak Bayangan**: gagak hitam putih beterbangan pelan di sampul profil, lengkap dengan vignette gelap dan semburat merah anggur tipis
- 🪶 Di Beranda, sampul ini menggelapkan pinggir layar dan menjatuhkan bulu hitam pelan-pelan

### 🧹 Dihapus
- Sampul eksklusif **Horor Tinta: Seringai** dan bingkai **Horor Tinta (Manga)** dihapus

## 2.1.2
### 💎 Bingkai & sampul eksklusif (baru)
- 🪙 Bingkai **Tembaga Rose Gold**: cincin logam dengan kilau berputar
- 🌸 Bingkai **Sakura Bloom**: gelembung, bunga sakura, hati, dan kilau di tepi foto profil
- 💀 Bingkai **Horor Tinta (Manga)**: jari tulang merayap dan hantu menjerit di foto profil
- 🖤 Sampul eksklusif **Horor Tinta: Seringai**: mulut manga menyeringai, tangan tulang, hantu mengintip
- 🎬 Animasi layar penuh diputar sekali setiap profil dibuka
- 🏠 Bingkai dan sampul eksklusif tembus ke Beranda dan tampil di tombol profil kanan atas
- 👀 Bingkai dan sampul terlihat oleh semua orang di profilmu (diberikan admin lewat panel)

### 🌠 Efek profil dirombak total (gaya Discord)
- ✨ Cincin yang cuma berputar diganti: partikel kini MENGORBIT foto profil dengan jarak bergelombang dan ukuran berdenyut
- 💫 Partikel memancar keluar dari foto lalu hanyut sesuai karakter efek (kelopak jatuh, bara naik, bintang berkelip, petir menyambar, dll)
- 🌟 Cahaya lembut berdenyut di belakang foto dan busur warna tipis yang berputar
- 🎆 11 efek baru: Debu Bintang, Kunang-kunang, Hati Melayang, Gelembung Sabun, Sambaran Petir, Kode Hijau, Lava Cair, Ekor Komet, Daun Musim Gugur, Kabut Mimpi, Nada Menari (total 19 efek)
- 🎨 Tiap efek punya bentuk partikel dan gerak sendiri: kelopak, bintang 4 sudut, hati, kepingan salju, gelembung, garis neon, nada musik, dan lainnya

### 🖼️ Efek sampul
- 🏷️ Efek profil dan efek sampul kini punya nama dan gaya masing-masing (contoh: "Cincin Sakura" untuk profil, "Hujan Kelopak" untuk sampul)
- 👀 Layar Edit profil menampilkan pratinjau bergerak di setiap pilihan efek, jadi bisa dilihat dulu sebelum dipakai
- 🌫️ Efek tertentu menambah kabut warna di latar (Aurora, Galaksi, Lava, Mimpi, Petir)

### 🏠 Efek tembus ke Beranda dan seluruh halaman
- 🚀 Di Beranda, efek memancar dari foto profil di kanan atas lalu partikelnya berjalan melintasi seluruh layar sesuai gaya efek
- 📄 Di profil sendiri dan profil teman, efek memenuhi seluruh halaman (bukan hanya sampul) dan terus bergerak
- 🎇 Ledakan partikel saat profil dibuka, lalu mereda jadi hujan tipis
- 🖐️ Efek tidak menghalangi sentuhan, tombol dan daftar tetap bisa dipakai

### ⚙️ Pengaturan didesain ulang
- 👤 Kartu profil di bagian atas jadi hero card bergradien dengan efek profilmu bergerak di dalamnya, plus nama dengan efek nama
- 🔷 Ikon pengaturan bergradien dan bercahaya dengan bingkai tipis
- 🪟 Tiap grup pengaturan berbingkai kaca dengan gradasi halus
- 📌 Judul grup bergaya baru dengan penanda warna aksen
- 🌌 Cahaya latar yang bergerak pelan di belakang daftar
- 🎴 Kartu YouTube Music dan Spotify bergradien dengan bingkai warna masing-masing

### 🔔 Pembaruan aplikasi
- 📋 Dialog pembaruan menampilkan kotak "Yang baru di versi ini" berisi poin-poin rapi dari catatan rilis, sebelum kamu menekan Update
- 🧹 Bagian cara pasang dan tautan riwayat tidak ikut ditampilkan, hanya daftar perubahan

### 🛠️ Untuk admin
- 🔑 Server admin dan panel admin mendapat 11 kunci efek baru (pfx_stardust, pfx_firefly, pfx_hearts, pfx_bubbles, pfx_lightning, pfx_matrix, pfx_lava, pfx_comet, pfx_leaves, pfx_dream, pfx_notes)
- ⚠️ Server admin perlu di-deploy ulang agar efek baru bisa diberikan lewat panel admin

## 2.0.6
- Email pemulihan akun kini dikirim lewat relay Gmail dan panel admin diperbarui

## 2.0.3
- APK jauh lebih kecil: pustaka ML Kit bekas fitur Poster dibuang, dan hanya prosesor arm64 dan armv7 yang disertakan

## 2.0.2
- 🔑 Layar awal selalu punya tab Masuk dan Daftar (dulu HP baru hanya menampilkan Daftar, sehingga akun lama tidak bisa dipulihkan)
- 🔐 Rahasia sinkron kini diturunkan dari username + password: setelah instal ulang, Daftar dengan data yang sama langsung dikenali server (centang, tag, badge, efek kembali)
- 🏷️ Tag kustom di profil: DEVELOPER, OWNER, ADMIN, STAFF, atau nama bebas (maks 6, berwarna), diatur dari panel admin
- ✅ Centang biru bisa banyak (0-5) dan diatur dari panel admin
- 🛠️ Panel admin: kolom Tag, Jumlah centang, dan "Reset pemilik akun" untuk memulihkan akun lama yang terkunci. Server perlu di-deploy ulang
- 🐱 Foto latar layar masuk/daftar diganti
## 2.0.1
- 🗑️ Fitur Poster lagu dihapus (layar, potong latar, dan pustaka ML Kit-nya)
- ▶️ Recap: "Putar Recap" sekarang memutar lagu-lagu yang ada di recap; "Tonton Recap" tetap seperti semula
- 🔎 Cari username siapa pun lalu ketuk: seluruh isi profilnya (bio, sampul, badge, efek, lagu favorit, daftar teman) langsung terlihat tanpa harus berteman. Server panel admin perlu di-deploy ulang
- 🏷️ Logo VIBELYS dipakai di penutup Recap, disusul tulisan VIBELYS
- ✨ Efek profil kini memenuhi seluruh halaman profil dengan ledakan pembuka ala Discord, lalu mereda jadi hujan partikel tipis
- 👤 Profil teman dirombak: sampul, avatar bercincin efek, badge, lagu favorit, dan daftar teman tampil lengkap seperti profil sendiri
- 👥 Teman: centang biru asli, profil pengguna (badge, efek, daftar teman) bisa dilihat semua orang
- 📊 Recap ala Auralys: rentang waktu, Putar Recap (cerita layar penuh), gambar bagikan baru
- 🎨 Sesuaikan warna kartu lirik: Glass/Pekat/Buram/Gradien, Persegi/Story, font, warna latar
- 👤 Profil teman kini menampilkan bio, sampul, efek, dan lagu favorit (sinkron lewat server)
- 🔒 Layar kunci lirik bertema iPhone 16, tutup dengan geser ke atas
## 2.0.0
### 🎨 Tampilan
- 🏠 Beranda gaya baru: sapaan sesuai jam, chip mood (Santai, Semangat, Galau, Fokus, Romantis, Perjalanan, Tidur), dan kotak Pilihan cepat berisi 6 lagu
- 🔎 Pengaturan kini punya bar pencarian di bagian atas
- 🎧 Akun YouTube Music dan Spotify tampil sebagai dua kartu berdampingan
- 🖼️ Foto profilmu dipakai di baris akun, lengkap dengan cincin efek profil
- 🧹 Halaman Tentang dirapikan

### 👤 Profil dan komunitas
- 🏅 Badge bergaya medali baru: Mahkota, Berlian, Petir, Hati, Kucing, dan Dev
- ✨ Efek profil ala Discord di sampul dan cincin foto: Sakura, Aurora, Galaksi, Kilau emas, Bara api, Konfeti, Hujan neon, dan Salju
- 🔥 Api streak berganti warna tiap level, dari oranye sampai pelangi
- 🔔 Notifikasi dan pemberian badge, centang biru, dan efek dari admin langsung tampil di profil

### 🚀 Kabar baik
- 💜 Namanya kini VIBELYS. Pembaruan bisa dipasang langsung di atas ZANN MUSIC lama, data tetap aman
- 🔄 Periksa otomatis kini benar-benar bekerja: pembaruan diunduh sendiri begitu ada versi baru, lalu tinggal ketuk Pasang
- 🎨 Gaya ikon aplikasi: 16 pilihan warna, ikon di layar utama berganti langsung
- 🪟 Pengaturan Tampilan baru: efek kaca, blur, lensa kaca, refresh rate tinggi, jaga layar menyala, dan tab awal
- 🔥 Kartu streak di Beranda, bilah navigasi bisa tidak ikut menciut, animasi ala iOS bisa dimatikan, dan skala landscape
- 🎧 Pengaturan pemutar baru: cegah lagu ganda di antrean, jeda saat media dibisukan, lanjut saat Bluetooth tersambung
- 📝 Pengaturan lirik: posisi teks, buramkan baris lain, gulir otomatis, ketuk untuk pindah baris, sembunyikan bilah status
- 🔒 Lirik di layar kunci: layar menyala saat lagu diputar, lirik tampil besar dengan tombol putar, jeda, dan lanjut
- 🎮 Tetap putar saat bermain game, hentikan musik saat aplikasi ditutup, dan gaya latar pemutar

## 1.9.41
- Perbaikan teks profil yang tidak terbaca di mode malam
- Badge baru bergaya medali 3D, plus 12 badge baru dari admin
- 10 efek username baru serem dan lucu, lengkap dengan partikel melayang
- Efek dan badge dari admin langsung terpasang di profil
- Baris Sinkron admin dihapus; sinkron berjalan otomatis dan real-time saat app terbuka
- Notifikasi dari admin memakai suara ZANN
## 1.9.40
- Pengaturan > Akun VIBELYS: baris "Sinkron admin" menampilkan status sinkron ke panel admin (tersinkron, username sudah dimiliki perangkat lain, gagal tersambung beserta penyebabnya). Ketuk untuk sinkron sekarang
## 1.9.39
- Panel admin tersambung: akun VIBELYS kini tersinkron ke server (hanya username, rahasia acak, versi app, dan model HP; password tidak dikirim)
- Centang biru, label Akun resmi, badge, efek username, nomor pendengar, dan peringkat yang diberikan admin langsung muncul di profil
- Akun yang diblokir admin melihat layar blokir sampai dibuka kembali
- Notifikasi dari admin (satu akun, semua akun, staf, atau terverifikasi) muncul di HP, dicek tiap sekitar 15 menit dan saat app dibuka
## 1.9.38
- Profil baru seperti referensi: sampul, foto profil, bio, badge bulat, kartu statistik (waktu dengar, jumlah lagu, bulan ini), kartu streak, dan tiga lagu favorit. Buka lewat Pengaturan > Akun VIBELYS > Profil
- Edit profil: ganti foto profil dan sampul (atau pilih satu dari 8 latar bawaan), tulis bio sampai 160 huruf, pajang sampai 3 lagu favorit dari riwayat dengarmu, dan pilih sampai 3 badge untuk dipajang
- Badge terbuka otomatis dari statistik: Streak 7, 30, dan 100 hari, 10 jam dengar, dan 100 lagu
- Api streak berganti warna tiap level: oranye, biru (3 hari), ungu (7), emas (30), pelangi (100)
- Efek username (gradasi, bercahaya, berkilau, pelangi, api, neon), centang biru, label Akun resmi, dan badge Pendengar awal sudah siap, tapi hanya bisa diberikan admin lewat panel (menyusul). Di Edit profil efeknya tampil sebagai pratinjau terkunci
## 1.9.37
- Tampilan pemutar penuh dibuat seperti referensi: tulisan "Sedang diputar" dengan judul miring di atas, video musik selebar layar tanpa sudut membulat, tombol Audio | Video berbingkai tipis, ikon hati dan menu titik tiga, bar progres lebih tipis, serta tombol acak dan ulang di samping kontrol putar
- Baris bawah kini berisi Lirik, Antrean, Bagikan, dan Timer Tidur. Output audio dan kecepatan pindah ke menu titik tiga
- Latar pemutar memudar ke hitam di bagian bawah

## 1.9.36
- Layar daftar dan masuk akun sekarang memakai foto latar dengan lapisan gelap tipis

## 1.9.35
- Akun VIBELYS: daftar dan masuk dengan username + password (Pengaturan > Akun VIBELYS). Tiap akun punya library, playlist, riwayat, Streak, dan Top Listener sendiri. Akun pertama otomatis mewarisi data yang sudah ada di HP
- Pindah akun lewat Pengaturan > Akun VIBELYS (aplikasi mulai ulang sebentar). YouTube Music, Spotify, dan Discord tetap tertaut di semua akun
- Dynamic Island: saat lagu berganti hanya judulnya yang mengintip sebentar di kapsul, kartu besar tidak lagi terbuka sendiri. Island juga dipastikan sembunyi selama VIBELYS terbuka. Pengaturan lama "Kartu mengembang saat lagu berganti" diganti "Tampilkan judul lagu sebentar"
- Akun YouTube Music: profil (nama dan foto) diambil ulang tiap aplikasi dan halaman akun dibuka, tanpa cache. Tombol "Segarkan profil" kini memberi tahu kalau YouTube Music memang belum mengirim perubahan

## 1.9.34
- Dynamic Island tidak lagi mengembang sendiri dan menutupi layar tiap lagu berganti. Kalau mau seperti dulu, nyalakan "Kartu mengembang saat lagu berganti" di pengaturan Island
- Akun YouTube Music: tombol "Segarkan profil" untuk memperbarui nama dan foto, dan "Sinkronkan sekarang" juga ikut menyegarkan profil

## 1.9.33
- Playlist: lagu sekarang bisa dipindah urutannya. Buka menu ⋯ lalu pilih "Atur urutan lagu", tahan dan geser ikon ☰ di kanan lagu ke atas atau ke bawah, lalu tekan "Selesai"
- Urutan baru tersimpan, dan ikut disinkronkan ke playlist YouTube Music kalau akun terhubung

## 1.9.32
- Mini player dipindah ke jendela utama supaya videonya tidak hitam lagi
- Tulisan "Memuat video..." tampil sampai video siap

## 1.9.31
- Mini player sekarang memakai halaman tonton YouTube asli yang diperkecil, jadi tidak lagi hitam
- Video tidak lagi tertarik balik ke halaman video saat membuka Beranda, Langganan, Kamu, atau Pengaturan
- Mini player tetap berjalan sambil kamu menjelajah, iklan tetap diblokir di dalamnya

## 1.9.30
- Video ZannTube tetap putar di latar belakang (layar mati atau pindah aplikasi), lengkap dengan notifikasi media: judul, cover, progres, jeda/putar, mundur dan maju 10 detik
- Layar kecil (PiP) otomatis saat menekan Home ketika video sedang diputar (Android 12 ke atas)
- Pemblokir iklan ala ReVanced: data iklan dibuang dari pemutar dan permintaan jaringan iklan diblokir, jadi iklan video tidak ikut dimuat
- Geser video ke bawah jadi mini player tanpa memuat ulang halaman (tidak berkedip lagi), dengan video ikut turun mengikuti jari
- Tombol "Buka Apl" di atas dihapus
- Tiga saklar baru di Pengaturan ZannTube: Blokir iklan, Putar di latar belakang, dan Layar kecil

## 1.9.29
- Geser video ke bawah untuk mengecilkan jadi mini player
- Logo ZannTube, tombol "Buka Aplikasi" dihapus
- Menu pengaturan ZannTube: SponsorBlock, unduh video/audio, resolusi, kecepatan, sembunyikan Shorts

## 1.9.28
- Mini player: video bisa dikecilkan, digeser, dijeda, dibuka lagi
- Bilah bawah gaya baru + tombol Musik untuk kembali ke musik
- Tarik ke bawah untuk refresh (beranda dan pencarian)
- Pilihan resolusi video Shorts

## 1.9.27
- Obrolan langsung (chat live) lewat tombol Chat di bilah bawah
- Perbaikan bilah bawah ganda di beranda

## 1.9.26
- Discord: nama aktivitas dan judul lagu tampil sekali saja (tanpa teks ganda); status langsung dihapus lalu sesi ditutup saat pemutaran berhenti; lirik sinkron tampil di status Discord (bisa dimatikan di Pengaturan, Discord)
- Beranda: tombol refresh di pojok dan tarik untuk menyegarkan
- Lagu dari Search diputar sendiri, lagu berikutnya adalah rekomendasi (radio lagu itu), bukan hasil pencarian lain, tanpa membuka stasiun
- Streak: api hidup (bergoyang, percikan naik) yang bisa padam dengan asap dan menyala lagi
- Now Playing: tombol Video musik, video diputar sinkron dengan audio
- ZannTube: YouTube tanpa iklan di Pengaturan, Integrasi: beranda dengan chip kategori, cari, Shorts, langganan lokal, riwayat, kualitas sampai 1080p/1440p/4K, layar penuh

## 1.9.25
- Logo baru VIBELYS (huruf Z dengan gelombang suara) untuk ikon aplikasi dan layar pembuka (splash), warnanya disesuaikan
- Halaman Tentang didesain ulang: kartu aplikasi, tombol Periksa pembaruan (update langsung dari aplikasi), foto pengembang, dan media sosial Telegram serta TikTok

## 1.9.24
- Dynamic Island dirapikan: tampilan baru (kapsul dan kartu hitam dengan glow lembut dari warna cover, tombol putar bulat, progress bisa digeser), animasi buka/tutup mulus tanpa lag, lirik 2 baris yang berganti halus dan tampil juga di kapsul, serta penciutan otomatis default 12 detik (bisa diatur sampai tidak pernah)
- Fitur baru Dynamic Island: pemutar mengambang di atas aplikasi lain, lengkap dengan pengaturan tampilan
- Fitur baru Gaya suara: Sped up, Slowed + reverb, Nightcore, Lo-fi, 8D, dan Konser dari tombol kecepatan di Now Playing

## 1.9.22
- Fitur baru Streak dan Top Listener (data lokal, tanpa server)

## 1.9.22
- Fitur baru Streak: api harian, target menit, minggu ini, dan heatmap 5 minggu
- Fitur baru Top Listener: waktu mendengarkan, artis teratas, dan lagu terbanyak (7 hari, 30 hari, semua)
- Data statistik disimpan lokal di HP, tanpa server

## 1.9.21
- Pembaruan dari aplikasi aktif lagi: Pengaturan, Pembaruan membaca rilis terbaru di GitHub Fannn08/VIBELYS
- Latar beranda kustom: pilih gambar atau video (diputar berulang tanpa suara, maks 100 MB) sendiri di Pengaturan, Tampilan, Latar beranda. Bisa dihidupkan/dimatikan, diganti, dihapus, dan tingkat gelapnya diatur
- Pengaturan baru "Putar di latar belakang" (Pengaturan, Pemutaran): matikan agar musik otomatis dijeda saat aplikasi ditutup atau layar dikunci
- Terjemahan lirik: tombol terjemah di layar lirik dan pengaturan di Pengaturan, Lirik, Terjemahan (13 bahasa, termasuk Indonesia). Terjemahan tampil di bawah tiap baris lirik
- Artwork bergerak di layar Sedang Diputar: lagu yang punya cover animasi Apple Music diputar tanpa suara di bagian atas layar dan menyatu dengan latar, dan Spotify Canvas (saat masuk ke Spotify) mengisi seluruh layar. Loop disimpan di cache, versi yang lebih ringan dipakai di data seluler, dan bisa diatur di Pengaturan, Artwork bergerak (Selalu, Wi-Fi, Mati)
- Mini player bisa ditutup dengan swipe ke bawah: musik berhenti dan antrean dikosongkan, dengan getaran saat melewati batas
- Bar kategori hasil Search (Hasil Teratas, Lagu, Artis, Album, dan lainnya) kini bergulir sampai ke tepi layar dengan pudar halus, tidak lagi terpotong tegak di pinggir
- Teks kartu lirik dirapikan: ketebalan semibold, jarak baris lebih rapat dalam satu lirik dan lebih lega antar lirik, serta pemenggalan baris yang seimbang
- Library kembali ke tata letak Apple Music
- Home tidak lagi force close saat dua station memakai lagu yang sama (misalnya lagu kolaborasi yang muncul di shelf dua artis); tiap station kini punya lagu awal sendiri
- Semua daftar (Home, Search, Library, playlist, album, artis, server musik, Recap, musik lokal, feed Spotify) kini memakai key unik, jadi lagu atau video yang muncul dua kali tidak lagi membuat aplikasi crash
- Shelf artis, mix, dan album di Home dibersihkan dari duplikat
- Kartu lirik didesain ulang menjadi lempeng liquid glass tebal: tepinya membiaskan background dengan fringe warna halus, rim berkilau dari kiri atas, bayangan lembut, header artwork, judul, dan artis, ikon waveform, serta footer V Y O R A dengan progress dan waktu lagu
- Background kartu lirik bisa diganti: artwork, foto sendiri dari galeri, warna, atau gelap; refraksi kaca dan tingkat redupnya menyesuaikan otomatis dengan background yang dipilih
- Home kini menampilkan feed Spotify (Trending songs, Popular artists, albums, radio, charts); saat login Spotify, ada grid akses cepat Liked Songs dan playlist kamu; lagu diputar lewat YouTube Music, album dan playlist dibuka langsung
- Album Spotify kini bisa dibuka dan diputar seperti playlist
- Query Spotify memperbarui hash-nya sendiri dari web player saat Spotify mengubahnya, sehingga playlist dan Liked Songs tetap bisa dimuat
- Library ditata ulang seperti Spotify: filter Playlists, Artists, Albums, Downloaded; urutan Recents atau abjad; tampilan list atau grid; Liked Songs, Downloads, dan Recently Played berupa tile gradien yang di-pin; playlist memakai cover mozaik 2x2, artis berbentuk lingkaran, dan artwork memiliki bayangan serta kilap halus
- Tombol buat playlist baru langsung dari header Library
- Full player tidak lagi force close di mode landscape; landscape kini memakai tata letak dua kolom (artwork, lirik, atau antrean di kiri, kontrol di kanan) dan player tetap terbuka saat layar diputar
- Navigasi tab diperbaiki: Search selalu bisa dibuka lagi setelah kembali ke Home, tap tab yang sedang aktif kembali ke halaman awalnya, dan back di full player memakai gestur predictive back
- Transisi mini player ke full player kini zoom seperti Apple Music iOS 26: seluruh player membesar dari mini player dan mengecil kembali ke sana
- Artwork full player bergerak pelan berulang seperti motion artwork Apple Music, dan berhenti perlahan saat lagu dijeda
- Tanpa Liquid Glass, bar bawah memakai navigasi Material 3 yang solid dengan mini player menempel di atasnya seperti Apple Music Android; tidak ada lagi puck slider, dan permukaan lain jadi tonal datar tanpa kilap kaca
- Home dilengkapi Made for You (Favorites Mix, Discovery Mix, Rediscover Mix), Stations for You, Albums for You, Music Videos, dan Replay: lagu teratas tahun ini
- File AIFF dan AIFF-C (8 sampai 32-bit, float) kini bisa diputar dengan resolusi penuh; DSD (DSF dan DFF, DSD64 sampai DSD512) diputar sebagai PCM 88,2 atau 176,4 kHz, termasuk dari music server
- Badge kualitas menampilkan AIFF dan DSD (misalnya DSD64) beserta resolusi aslinya
- Teks pengaturan lirik kini lengkap dalam bahasa Melayu, Jepang, dan Spanyol
- Mini-card kualitas audio dan sleep timer kini transparan dengan outline tipis saja, tanpa warna fill gelap atau efek Liquid Glass; komentar penjelas terkait kartu dihapus

## 1.9.20
- Permukaan kartu kualitas audio dan sleep timer diganti menjadi kartu datar sederhana dengan fill gelap transparan dan outline tipis, tanpa efek Liquid Glass

## 1.9.19
- Timestamp lagu dikembalikan ke teks biasa di kiri/kanan seperti Apple Music; mini-card kotak kecil hanya untuk kualitas audio dan sleep timer saat aktif, dengan lebar otomatis mengikuti panjang teks

## 1.9.18
- Timestamp dan badge kualitas audio di bawah seekbar disusun ulang mengikuti referensi: timer kiri/kanan dan codec di tengah, masing-masing mini-card kotak 26dp bersudut lembut, bukan capsule/panel lebar

## 1.9.17
- Kartu timer dan kualitas audio di full player kini membungkus isi dan berukuran ringkas, bukan melebar memenuhi baris; chip codec diberi ikon audio dengan Liquid Glass yang lebih halus

## 1.9.16
- Timer berjalan/sisa dipasangkan dalam kartu Liquid Glass dengan pemisah halus; kualitas Lossless/Opus dibuat kartu yang bisa diketuk untuk detail format
- Sleep timer aktif memakai kartu ringkas seukuran, dengan batas lebar dan ellipsis aman untuk layar kecil

## 1.9.15
- Strip lirik full player dikembalikan ke baris tunggal stabil ala BitChord: tanpa panel ekstra, tanpa perubahan tinggi antarbaris, dengan chevron ikon yang lebih ringan

## 1.9.14
- Strip lirik full player dirapikan dengan permukaan rounded yang halus, ikon/teks sejajar, dan padding konsisten; chevron teks yang janggal dihapus

## 1.9.13
- Strip lirik full player kini membungkus teks panjang ke beberapa baris tanpa ellipsis; sapuan karaoke tetap mengikuti baris visual
- Pengaturan Lirik diringkas menjadi pilihan provider yang mudah dipindai dan satu keterangan fallback singkat

## 1.9.12
- Tambah halaman Pengaturan > Lirik untuk memilih sumber prioritas; provider lain tetap menjadi fallback otomatis, dan hasil tersinkron kata dapat mengungguli hasil per baris
- Tambah sakelar pratinjau lirik di bawah judul/artis full player, dengan transisi expand/fade yang ringan dan tetap mempertahankan akses ke layar lirik penuh
- Pilihan provider dipisahkan pada cache agar mengganti sumber tidak menampilkan hasil lama dari preferensi lain

## 1.9.11
- Rantai sumber lirik mengikuti prioritas BitChord: lrc.red langsung berbasis ISRC, BiniLyrics, BetterLyrics/Portato, LyricsPlus, Unison, KuGou, lalu LRCLIB
- Provider dijalankan paralel namun hasil dipilih menurut prioritas; timing kata/suku kata dipertahankan dan jawaban line-sync menjadi fallback
- Cache lirik dinaikkan versinya agar hasil lama yang disimpan tidak menghalangi provider baru

## 1.9.10
- Port lyric clock dan renderer draw-phase BitChord: sampel playback bertimestamp, koreksi drift, seek-aware, serta sweep kata/suku kata yang stabil
- Parser TTML/QRC/YRC kini mempertahankan timing suku kata dan menggabungkannya menjadi kata; BetterLyrics Portato ditambahkan sebagai fallback karaoke
- Cache lirik lawas tanpa versi diperbarui, hasil polos diberi masa simpan terbatas, dan strip player tidak lagi menampilkan teks polos seolah karaoke tersinkron
- Atribusi dan lisensi BitChord dicatat di `THIRD_PARTY_NOTICES.md`

## 1.9.9
- Optimasi sapuan karaoke: layout teks tetap statis, hanya mask highlight yang bergerak saat digambar agar animasi lebih stabil

## 1.9.8
- Menghaluskan clock dan tepi sapuan karaoke supaya highlight vokal tidak bergetar atau berkedip

## 1.9.7
- Sapuan highlight karaoke kini bergerak lebih halus karakter demi karakter mengikuti waktu vokal, sementara teks yang belum dinyanyikan tetap redup

## 1.9.6
- **Karaoke per kata di lyric strip:** kata yang sedang dinyanyikan menyala mengikuti timing vokal dari BetterLyrics atau enhanced LRC
- Bila sumber lirik tidak menyediakan timestamp kata, strip tetap mengikuti lirik per baris seperti biasa

## 1.9.5
- Port sistem lirik BitChord: timing kata/suku kata presisi, rantai provider termasuk lrc.red, pilihan provider, dan opsi strip lirik yang membungkus baris panjang
- Player dirapikan: timer lagu tetap teks biasa; kualitas audio dan sleep timer aktif berupa outline transparan yang mengikuti isi
- **Lyric strip ala BitChord:** satu baris lirik aktif tampil sederhana di bawah judul dan artis; ketuk untuk membuka panel lirik penuh
- Lirik panjang di strip membungkus ke beberapa baris, sementara pergantian lirik memakai transisi fade dan slide yang ringan
- Kartu lirik berbagi mendapat tampilan Liquid Glass baru
- Transisi player dan perpindahan mode Artwork/Lirik/Antrean terasa lebih halus

## 1.9.0
- **Login Discord baru (port dari YumaPlayer):** tidak ada lagi login WebView atau token akun. Tombol "Masuk dengan Discord" membuka halaman persetujuan resmi Discord (OAuth2 + PKCE) di Chrome / aplikasi Discord, lalu otomatis kembali ke VYORA. Token disimpan terenkripsi dan diperbarui otomatis
- **Rich Presence seperti Yuma:** judul lagu, artis, sampul album, sisa waktu, ikon jeda saat lagu dihentikan, tombol "Listen on YouTube Music" dan "Get VYORA". Bisa pilih tipe aktivitas (Listening/Playing), status (Online/Idle/Jangan ganggu), tampil saat dijeda, dan tombol. Ada pratinjau kartu profil Discord
- **Login Spotify (port dari YumaPlayer):** masuk lewat halaman login Spotify (atau tempel cookie sp_dc), lalu lihat Lagu yang Disukai dan semua playlist Spotify. Putar langsung (dicocokkan ke YouTube Music, mulai dalam beberapa detik) atau simpan sebagai playlist VYORA
- **Kecepatan & nada dipindah ke Now Playing:** tombol "1×" di baris bawah pemutar membuka pengaturan kecepatan (preset 0,5×–2×) dan nada. Tidak ada lagi di Pengaturan
- **Rapikan UI ala Apple Music:** tombol bawah Now Playing kini ikon polos dan hanya terisi saat aktif, halaman Discord/Spotify dengan kartu akun bergaya Apple, baris Spotify di Library dan Pengaturan
- Tes baru untuk PKCE, TOTP Spotify, parser GraphQL, dan payload presence

## 1.8.0
- **Server musik (lossless):** sambungkan server Subsonic milikmu sendiri (Navidrome, Gonic, Airsonic, Ampache…) lalu putar file FLAC/ALAC aslinya tanpa dikompres ulang, lengkap dengan pencarian, album, dan acak koleksi
- **Deteksi output lossless** (port dari BitChord): detail format di Now Playing kini menunjukkan output yang dipakai (kabel, USB DAC, HDMI, Bluetooth, speaker) dan apakah output itu benar-benar membawa audio lossless
- **Lirik per kata (karaoke):** sumber BetterLyrics (TTML) dan LRC enhanced, dengan LRCLIB sebagai cadangan. Lirik disimpan di database sehingga langsung muncul dan tetap ada setelah aplikasi ditutup
- **Android Auto** dan penjelajahan media: Favorit, Baru diputar, Playlist, dan Unduhan bisa dibuka dari mobil, plus pencarian suara ("putar … di VYORA")
- **Widget layar utama** Now Playing dengan sampul dan tombol kontrol
- **Scrobbling** ke Last.fm dan ListenBrainz, dengan antrean offline
- **Kecepatan dan nada pemutaran** (0,5×–2×), waktu lirik ikut menyesuaikan
- **Kualitas terpisah untuk Wi-Fi dan data seluler**
- **Impor playlist/album Spotify** publik tanpa akun Spotify
- **Cadangkan & pulihkan** pengaturan, favorit, playlist, dan riwayat Rekap ke satu file
- **Mode hemat daya** untuk Liquid Glass
- Halaman **Lisensi open source** di dalam aplikasi (teks GPL-3.0 lengkap dan daftar pihak ketiga)
- **Hubungi pembuat lewat Telegram** dari Pengaturan > Tentang
- Optimasi: satu koneksi HTTP bersama untuk seluruh aplikasi, baseline profile agar pembukaan pertama lebih cepat, video artwork berhenti saat aplikasi di latar belakang atau layar mati
- Ikon output di Now Playing kini ikon Cast, bukan ikon AirPlay
- Database versi 3 (migrasi otomatis, data lama tetap aman)

## 1.7.0
- **Lossless:** halaman baru di Library untuk memutar file FLAC, ALAC, WAV, dan AIFF dari perangkat dengan kualitas penuh, lengkap dengan filter Lossless dan Hi-Res
- Lencana kualitas di Now Playing: Lossless, Hi-Res Lossless, atau codec stream (Opus/AAC). Ketuk untuk melihat codec, bit depth, sample rate, dan bitrate
- **Rekap:** statistik mendengarkan 7 hari, 30 hari, dan sepanjang waktu, berisi total menit, lagu dan artis teratas, serta grafik harian
- Splash screen beranimasi dan transisi pembukaan aplikasi yang halus, plus perpindahan tab yang lebih rapi
- File lokal bisa di-Cast ke Chromecast
- Keamanan: cookie login tidak lagi tertinggal di WebView dan tidak ikut backup; pembaruan hanya dipasang jika tanda tangan dan checksum cocok dengan rilis resmi
- Peringatan risiko akun di pengaturan Discord
- Mesin build diperbarui (AGP 9.4, Gradle 9.8, Media3 1.11) dan database disiapkan untuk migrasi otomatis
- Perbaikan dan perapian kode

## 1.6.0
- Kartu lirik: pilih sampai 6 baris lirik, lalu jadikan gambar dengan latar artwork, warna lagu, atau gelap. Bisa disimpan ke galeri atau langsung dibagikan
- Unduh lagu untuk diputar offline, satu per satu atau semua lagu di Favorit dan playlist, dengan opsi hanya lewat Wi-Fi
- Halaman Diunduh baru di Library, lengkap dengan progres unduhan
- Putar ke Chromecast dan speaker Google Cast dari tombol output di Now Playing
- Discord Rich Presence: tampilkan lagu yang sedang diputar di profil Discord
- VYORA kini meminta izin notifikasi di Android 13 ke atas agar info pembaruan dan unduhan bisa muncul
- Perbaikan dan perapian kode

## 1.5.0
- Pembaruan otomatis di dalam aplikasi: VYORA memeriksa versi baru di GitHub saat dibuka dan dua kali sehari
- Notifikasi saat ada versi baru, ketuk untuk langsung mengunduh dan memasang
- Menu baru Pengaturan > Pembaruan untuk memeriksa manual dan mengatur pemeriksaan otomatis
- Unduhan dicek dulu sebelum dipasang, jadi hanya versi VYORA yang lebih baru dengan tanda tangan yang sama yang bisa dipasang

## 1.4.1
- Latar ambient kini tampil lebih jelas mengikuti warna lagu
- Latar Now Playing bergerak lebih halus dan terasa hidup
- Ukuran cache langsung mengikuti pengaturan
- Pengaturan tersimpan lebih andal

## 1.4.0
- Library pindah ke database baru yang lebih cepat dan rapi
- Masuk dengan akun YouTube Music dan sinkron favorit, playlist, serta album

## 1.3.0
- Kualitas suara lebih jernih, tidak lagi tiba-tiba teredam
- Video musik tampil sebagai artwork
- Tampilan dirapikan, termasuk saat Liquid Glass dimatikan
