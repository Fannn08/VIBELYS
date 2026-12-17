<div align="center">

<img src="docs/images/banner.png" alt="VIBELYS" width="100%">

<br>

**Aplikasi musik Android dengan lirik yang bergerak mengikuti lagu, Dynamic Island, pengatur suara, dan ruang dengar bersama teman.**

<br>

![Versi](https://img.shields.io/badge/versi-3.0.2-e2b84e?style=for-the-badge&labelColor=1a1120)
![Android](https://img.shields.io/badge/Android-8.0%2B-a97b1c?style=for-the-badge&labelColor=1a1120)
![Lisensi](https://img.shields.io/badge/lisensi-GPL--3.0-7a2447?style=for-the-badge&labelColor=1a1120)

<br>

[**Unduh APK**](https://github.com/Fannn08/VIBELYS/releases/latest) &nbsp;·&nbsp; [Fitur](#-fitur) &nbsp;·&nbsp; [Cara pasang](#-cara-pasang) &nbsp;·&nbsp; [Pengembang](#-pengembang)

</div>

<br>

## ✦ Tentang VIBELYS

VIBELYS dibuat untuk orang yang suka lagu *dan* suasananya. Putar dari YouTube Music, baca liriknya yang menyala tepat saat dinyanyikan, atur suaranya sesuai selera, lalu ajak teman mendengar bersama.

<div align="center">
<img src="docs/images/pemutar.png" alt="Pemutar VIBELYS" width="280">
</div>

> Gambar di README ini adalah ilustrasi tampilan, dengan lagu contoh "Senja di Layar Ponsel".

<br>

## ✦ Fitur

### 🎤 Lirik tersinkron
Baris lirik menyala tepat saat dinyanyikan. Ada terjemahan, romanisasi, lirik di layar kunci, dan kartu lirik yang bisa dibagikan.

<img src="docs/images/lirik.png" alt="Lirik tersinkron" width="100%">

### 🎚️ Suara sesukamu
Atur equalizer dan efek suara supaya lagu terdengar sesuai selera dan earphone-mu.

<img src="docs/images/suara.png" alt="Equalizer" width="100%">

### 🏝️ Dynamic Island
Lagu yang sedang diputar muncul sebagai pulau kecil di atas layar, lalu melebar saat ganti lagu.

<img src="docs/images/island.png" alt="Dynamic Island" width="100%">

### 💬 Dengar bersama
Tambah teman, ngobrol, buka **Live Room** dengan voice chat, atau nonton YouTube bareng lewat **Nobar**.

<img src="docs/images/live-room.png" alt="Live Room" width="100%">

<br>

### Dan masih banyak lagi

| | |
| --- | --- |
| 🎵 **YouTube Music** cari dan putar langsung di aplikasi | 🖼️ **Sampul bergerak** Canvas Spotify dan sampul layar penuh |
| 📥 **Unduhan offline** putar tanpa internet | 🔎 **Kenali lagu** dengar lagu di sekitarmu |
| 🔗 **Impor playlist** dari tautan | 🎸 **Chord & podcast** di tempat yang sama |
| 🌌 **Latar sendiri** foto atau video, bisa diredupkan | 👤 **Profil & Discord** bingkai, aura, badge, status dengar |
| ⚡ **Mode performa** Otomatis, Hemat, Seimbang, Maksimal | 🧩 **Ambient & widget** layar suasana dan widget |
| ☁️ **Cadangan & pindah HP** lewat kode atau QR | 🔑 **Pemulihan akun** kode 6 digit ke email |

<br>

## ✦ Cara pasang

1. **Unduh** berkas APK dari halaman [Releases](https://github.com/Fannn08/VIBELYS/releases/latest).
2. **Izinkan pemasangan** dari sumber ini saat Android menanyakannya, lalu ketuk **Pasang**.
3. **Buka VIBELYS**, lalu daftar atau masuk dengan username dan password.

Butuh Android 8.0 (API 26) ke atas. Pakai Wi-Fi bila bisa, ukuran APK sekitar 77 MB.

**Pindah dari VIBELYS 2.1.x?** Lagu, lagu disukai, playlist, riwayat putar, dan riwayat cari dipindahkan otomatis. Login YouTube, pengaturan, antrean, dan unduhan tidak ikut, jadi atur lagi setelah update.

<br>

## ✦ Pengembang

<div align="center">

### ZANN
**Owner & developer VIBELYS**

[GitHub](https://github.com/Fannn08) &nbsp;·&nbsp; [Telegram](https://t.me/zannhdr) &nbsp;·&nbsp; [TikTok](https://www.tiktok.com/@hydrococoz)

</div>

<br>

## ✦ Untuk pengembang: kelola lewat Termux

APK dibangun di GitHub Actions, bukan di HP. Termux dipakai untuk mengelola kode dan memicu build.

<details>
<summary><b>Hubungkan Termux ke GitHub (sekali saja)</b></summary>

```bash
pkg update -y && pkg upgrade -y
pkg install -y git gh
gh auth login          # pilih GitHub.com > HTTPS > Yes > Login with a web browser
git config --global user.name "Fannn08"
git config --global user.email "EMAIL_GITHUB_KAMU"
gh repo clone Fannn08/VIBELYS && cd VIBELYS
```

Login lewat browser memakai kode, jadi tidak perlu mengetik password atau token.
</details>

<details>
<summary><b>Bangun APK debug</b></summary>

```bash
gh workflow run "Debug APK"
gh run watch "$(gh run list --workflow='Debug APK' --limit 1 --json databaseId -q '.[0].databaseId')"
RUN=$(gh run list --workflow="Debug APK" --limit 1 --json databaseId -q '.[0].databaseId')
gh run download "$RUN" -n vibelys-debug -D ~/storage/downloads/vibelys-debug
```

Jalankan `termux-setup-storage` dulu bila folder `~/storage` belum ada.
</details>

<details>
<summary><b>Rilis versi baru</b></summary>

Naikkan `versionCode` dan `versionName` di `app/build.gradle.kts`, tambahkan catatan di `CHANGELOG.md`, lalu beri tag yang **sama persis** dengan `versionName`:

```bash
git add -A && git commit -m "VIBELYS 3.0.2" && git push
git tag v3.0.2 && git push origin v3.0.2
gh release download v3.0.2 -p "*.apk" -D ~/storage/downloads
```

Secret yang dibutuhkan workflow Release: `INGEST_KEY`, `VYORA_KEYSTORE_BASE64`, `VYORA_KEYSTORE_PASSWORD`, `VYORA_KEY_ALIAS`, `VYORA_KEY_PASSWORD`, `UPDATE_URL`, `UPDATE_ADMIN_TOKEN`. Isi dengan `gh secret set NAMA`.
</details>

Server (akun, teman, chat, Live Room, update dalam aplikasi) ada di folder `admin-server/` dan dipasang lewat workflow **Deploy panel admin**.

<br>

## ✦ Lisensi

VIBELYS dirilis di bawah **GNU GPL versi 3**. Teks lisensi ada di [`LICENSE`](LICENSE). Asal kode, atribusi, dan lisensi pustaka yang dipakai tercantum di [`NOTICE.md`](NOTICE.md) dan folder `app/licenses`. Siapa pun yang menerima APK berhak memperoleh kode sumbernya.

<div align="center">
<br>
<img src="docs/images/logo.png" alt="" width="64">
<br>
<sub>Dibuat oleh ZANN</sub>
</div>
