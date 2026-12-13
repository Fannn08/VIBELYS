<div align="center">

<img src="docs/banner.png" alt="VIBELYS" width="100%">

<br>

**Musik, lirik, teman, dan tontonan bersama dalam satu aplikasi Android.**

[![Download APK](https://img.shields.io/badge/Download_APK-zannhendrik.my.id-d8ad4c?style=for-the-badge&logo=android&logoColor=white&labelColor=100f0b)](https://zannhendrik.my.id)
![Versi](https://img.shields.io/badge/Versi-3.0.1-d8ad4c?style=for-the-badge&labelColor=100f0b)
![Lisensi](https://img.shields.io/badge/Lisensi-GPL_v3-d8ad4c?style=for-the-badge&labelColor=100f0b)

</div>

---

## ✦ Tentang VIBELYS

> Ada lagu yang cukup didengar sendiri, dan ada lagu yang rasanya ingin dibagi.

VIBELYS dibuat untuk keduanya: tempat tenang saat kamu ingin tenggelam dalam musik, sekaligus ruang hangat saat kamu ingin ditemani. Semuanya dibalut warna hitam dan emas.

## ✦ Fitur

| | Fitur | Yang bisa kamu nikmati |
| :-: | --- | --- |
| 🎧 | **Musik** | Lagu, album, dan artis dari YouTube Music, bisa diunduh |
| 📝 | **Lirik** | Tersinkron baris demi baris |
| 🎙️ | **Live Room** | Room publik atau privat dengan voice chat |
| 🍿 | **Nobar** | Nonton YouTube bareng sambil chat |
| 💬 | **Teman** | Chat dan streak pertemanan |
| ✨ | **Profil** | Sampul foto atau video, aura, bingkai, efek nama |
| 🖼️ | **Latar** | Foto atau video pilihanmu sendiri |
| 📥 | **Impor** | Playlist dari Spotify dan Apple Music |
| 🎮 | **Discord** | Tampilkan lagu yang sedang diputar |

## ✦ Cara pasang

1. Buka **[zannhendrik.my.id](https://zannhendrik.my.id)**
2. Tekan **Download APK**
3. Buka file yang terunduh, lalu tekan **Pasang**

---

<details>
<summary><b>🛠️ Untuk pengembang: build dari source</b></summary>

<br>

Lewat GitHub Actions: workflow `Debug APK` (`.github/workflows/debug.yml`) atau `Release` (tag `vX.Y.Z`).

| Properti / secret | Guna |
| --- | --- |
| `ANALYTICS_URL` (gradle.properties) | alamat server VIBELYS |
| `INGEST_KEY` | kunci aplikasi untuk server |
| `VYORA_KEYSTORE_BASE64`, `VYORA_KEYSTORE_PASSWORD`, `VYORA_KEY_ALIAS`, `VYORA_KEY_PASSWORD` | tanda tangan rilis |
| `vibelysSealSalt` (gradle.properties) | salt string tersegel |

Server ada di `admin-server/`.

</details>

## ✦ Lisensi

Dirilis di bawah GNU GPL versi 3. Lihat [`LICENSE`](LICENSE) dan [`NOTICE.md`](NOTICE.md).

<div align="center">
<br>
<sub>Dibuat dengan ♪ oleh <b>ZANN</b></sub>
</div>
