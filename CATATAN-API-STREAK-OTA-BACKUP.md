# API Streak dari owner, Update OTA lewat server sendiri, Backup streak

## 1. API Streak (hanya owner)
- Server: `admin-server/src/flame.js` (tabel `account_flame` + log audit dibuat otomatis). Owner = `OWNER_USERNAME` (ZANN) atau akun yang diangkat owner.
- Di aplikasi: buka profil pengguna lain > "Beri/Ubah API Streak (owner)" > isi nilai, label lencana, warna api > Simpan / Cabut.
- Dari panel admin / curl:
  ```
  curl -X POST $URL/admin/api/flame -H "Authorization: Bearer $ADMIN_TOKEN" \
    -d '{"username":"nayy","value":100,"style":"gold","label":"LEGEND"}'
  # tambah/kurang:  {"username":"nayy","delta":5}      cabut: {"username":"nayy","clear":true}
  ```
- Nilai 0..99999. Gaya: auto, orange, blue, purple, gold, rainbow. Label maks 16 huruf.
- Target menerima lewat sinkron berikutnya (langsung bila push FCM aktif). Profil sendiri dan profil teman menampilkan kartu "API Streak" dengan api hidup.
- Aplikasi tidak pernah mengirim nilai flame ke server, jadi tidak bisa dipalsukan.

## 2. Update OTA tanpa GitHub
- Server: `admin-server/src/update.js`. APK di R2 (binding `APK`), metadata di D1 (`app_releases`).
- Sekali saja:
  ```
  cd admin-server
  npx wrangler r2 bucket create vibelys-updates
  npx wrangler deploy
  ```
- Tiap rilis: `UPDATE_URL=... UPDATE_ADMIN_TOKEN=... ./scripts/publish-update.sh APK VERSI VERSIONCODE catatan.md`
  (otomatis dari `release.yml` kalau secret `UPDATE_URL` dan `UPDATE_ADMIN_TOKEN` diisi di GitHub).
- Aplikasi: cek ke `/v1/update/latest`, unduh dari `/v1/update/apk/<versi>` dengan progress bar, verifikasi sha256 + tanda tangan, lalu buka penginstal Android.
- Android selalu menampilkan layar konfirmasi "Pasang" dari sistem; instal 100% senyap tidak diizinkan tanpa root/device owner.
- Batas ukuran unggah lewat Worker = 100 MB (paket Free/Pro).

## 3. Backup / Restore streak
- Format backup naik ke 2 (file lama format 1 tetap bisa dipulihkan).
- Isi baru: `streak.history` (riwayat dengar harian = dasar streak & streak terbaik), `streak.flame` (API Streak), `streak.status` (ringkasan).
- Restore: riwayat digabung dengan nilai TERBESAR per hari (tidak pernah menurunkan data), API Streak tampil lagi; sinkron server berikutnya tetap jadi sumber kebenaran.

## Tes
- Worker: `node --no-warnings admin-server/test/flame.test.mjs` dan `update.test.mjs` (lulus 14 + 16).
- Android: `UpdateTest`, `StreakBackupTest` (jalankan `./gradlew testDebugUnitTest`).
