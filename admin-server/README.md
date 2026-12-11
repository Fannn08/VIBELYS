# Panel Admin VIBELYS

Server kecil di Cloudflare Workers + D1 (gratis) yang menerima ping anonim dari APK dan menampilkan
statistiknya di `https://NAMA-WORKER.NAMA-AKUN.workers.dev/admin`.

Yang terlihat di panel: total pengguna, aktif harian/mingguan/bulanan, pengguna baru, grafik 30 hari,
sebaran versi app / Android / HP / negara / bahasa, fitur yang dipakai (lagu diputar, VIBELYS Tube, Discord, dst),
dan daftar crash lengkap dengan stack trace.

Yang dikirim APK: ID acak per instalasi, versi app, versi Android, model HP, bahasa, jumlah pemakaian fitur,
stack trace crash. Negara diambil Cloudflare dari koneksi (IP tidak disimpan). Tidak ada judul lagu, akun, atau lokasi.
Pengguna bisa mematikannya di Pengaturan ("Kirim data penggunaan anonim").

## Cara pasang (cukup dari HP, tanpa komputer)

1. **Akun Cloudflare** gratis di dash.cloudflare.com. Catat **Account ID** (halaman Workers & Pages, kolom kanan).
2. **API Token**: My Profile → API Tokens → Create Token → template **Edit Cloudflare Workers**, lalu tambahkan
   izin **Account → D1 → Edit**. Salin tokennya.
3. Di GitHub repo (Settings → Secrets and variables → Actions) buat 4 secret:
   - `CLOUDFLARE_API_TOKEN` = token langkah 2
   - `CLOUDFLARE_ACCOUNT_ID` = Account ID langkah 1
   - `ADMIN_TOKEN` = kata sandi panel admin (acak dan panjang, mis. 32 karakter)
   - `INGEST_KEY` = kunci acak lain, untuk APK
   - `OWNER_USERNAME` = username VIBELYS kamu (pemilik tertinggi panel; otomatis dapat tag DEVELOPER + OWNER)
   - (email pemulihan, cara termudah tanpa domain/verifikasi telepon) `MAIL_RELAY_URL` + `MAIL_RELAY_KEY` dari Google Apps Script, lihat `admin-server/gmail-relay.gs`
   - (atau email pemulihan lewat Brevo/Resend) `MAIL_FROM` = alamat pengirim yang sudah diverifikasi di Brevo/Resend, dan salah satu dari `BREVO_API_KEY` atau `RESEND_API_KEY`
4. Tab **Actions → Deploy panel admin → Run workflow**. Setelah hijau, buka log langkah "Deploy Worker":
   di sana ada alamat `https://vibelys-admin.….workers.dev`.
5. Isi `gradle.properties` di root proyek:
   ```
   ANALYTICS_URL=https://vibelys-admin.….workers.dev
   ANALYTICS_KEY=<isi INGEST_KEY yang sama>
   ```
   lalu build APK seperti biasa. Selama `ANALYTICS_URL` kosong, fitur statistik mati total.
6. Buka `…/admin`, masuk dengan **username owner** kamu (tanpa kunci admin). Di tab **Akses** kamu bisa menambah admin/staf, mengatur izin tiap orang, dan memasang PIN. `ADMIN_TOKEN` hanya kunci darurat milik owner, tidak perlu dibagikan.
7. Email pemulihan tidak masuk? Tab **Akses → Tes pengiriman email** menampilkan alasan gagalnya (pengirim belum diverifikasi, API key salah, dll).

Data muncul setelah ada yang membuka APK versi baru. Ping dikirim paling sering sekali per 6 jam.

## Fitur panel (tab bawah)

- **Beranda**: total akun, staf, terverifikasi, online (30 menit), perangkat, aktif hari ini, diblokir, akun terbaru.
- **Pengguna**: cari `@username`, filter (online, staf, terverifikasi, punya efek, diblokir). Ketuk akun untuk memberi centang biru,
  label Akun resmi, staf, efek nama, badge, nomor pendengar, peringkat, catatan, memblokir/membuka blokir, atau menghapus data akun.
- **Efek**: pratinjau semua efek nama dan pemberian cepat ke satu akun.
- **Statistik**: statistik pemakaian anonim dan crash (isi panel lama).
- **Siaran**: notifikasi HP ke satu akun, semua akun, staf, atau terverifikasi, lengkap dengan riwayat.

Akun muncul di panel setelah pemiliknya membuka app 1.9.39 atau lebih baru. Siapa yang mendaftarkan username lebih dulu
memilikinya di server (dikunci rahasia acak yang dibuat app). Panel ini tidak butuh secret baru; `schema.sql` otomatis menambah tabel `accounts` dan `notifications`.

## Catatan
- `ANALYTICS_KEY` ada di dalam APK, jadi hanya menahan spam iseng, bukan rahasia. `ADMIN_TOKEN` jangan dibagikan.
- Batas gratis Cloudflare (100 ribu request/hari, D1 5 GB) jauh di atas kebutuhan ribuan pengguna.
- Mengganti token: ubah secret di GitHub lalu jalankan workflow lagi.

## Masuk dengan Google (satu-satunya cara masuk, mulai VIBELYS 3.0.0)

Kode: `src/google.js`, tes: `test/google.test.mjs`. Tidak ada username/password lagi; username dipilih sekali setelah masuk pertama.

**Sekali saja, di Google Cloud Console** (https://console.cloud.google.com):
1. Buat proyek, lalu *APIs & Services > OAuth consent screen* (External, isi nama app VIBELYS dan email kamu; status "Testing" boleh, tambahkan email penguji, atau "In production" supaya semua orang bisa masuk).
2. *Credentials > Create credentials > OAuth client ID > Web application*.
3. *Authorized redirect URIs*: `https://<alamat-worker-kamu>/v1/auth/google/callback` (persis, tanpa garis miring di akhir). Alamat bawaan: `https://zann-music-admin.hariantoirfan694.workers.dev/v1/auth/google/callback`. Kalau Worker memakai domain sendiri, pakai itu dan isi `PUBLIC_URL`.
4. Salin **Client ID** dan **Client secret**.

**Rahasia Worker** (di folder admin-server):
```
npx wrangler secret put GOOGLE_CLIENT_ID
npx wrangler secret put GOOGLE_CLIENT_SECRET
npx wrangler secret put AUTH_PEPPER      # string acak panjang (min. 24), JANGAN diganti setelah dipakai
```
Buat AUTH_PEPPER: `openssl rand -hex 32`. Lalu deploy ulang Worker (workflow Deploy admin atau `npx wrangler deploy`).

**Rahasia GitHub** (supaya tombol "Masuk dengan Google" muncul di APK): `GOOGLE_CLIENT_ID` = Client ID yang sama (ini publik, bukan rahasia Google, tapi tanpa ini tombolnya disembunyikan).

Akun lama (username + password) yang emailnya sudah terverifikasi di VIBELYS ditautkan otomatis ke akun Google dengan email yang sama.
Cadangan awan memakai bucket R2 yang sama dengan update (`APK`), awalan `backup/`.
