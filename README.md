# VIBELYS

Aplikasi musik Android (package `com.zann.music`): YouTube Music, lirik tersinkron, unduhan, teman, chat, Live Room, dan Nobar.

## Asal kode dan lisensi

VIBELYS 3.0.0 adalah modifikasi dari Auvalys 5.0.0 karya DAPZ.DEV, dirilis di bawah GNU GPL versi 3 (lihat `LICENSE`
dan `NOTICE.md`). Siapa pun yang menerima APK berhak memperoleh kode sumbernya. Lisensi pustaka pihak ketiga ada di
`app/licenses`.

## Build

Lewat GitHub Actions: workflow `Debug APK` (`.github/workflows/debug.yml`) atau `Release` (tag `vX.Y.Z`).

| Properti / secret | Guna |
| --- | --- |
| `ANALYTICS_URL` (gradle.properties) | alamat server VIBELYS |
| `INGEST_KEY` | kunci aplikasi untuk server |
| `VYORA_KEYSTORE_BASE64`, `VYORA_KEYSTORE_PASSWORD`, `VYORA_KEY_ALIAS`, `VYORA_KEY_PASSWORD` | tanda tangan rilis |
| `vibelysSealSalt` (gradle.properties) | salt string tersegel |

Server ada di `admin-server/`.
