# VIBELYS untuk iPhone, tahap 3

Ini kerangka versi iPhone: Kotlin Multiplatform + Compose Multiplatform, dibuat terpisah dari aplikasi Android (folder ini tidak
menyentuh build Android di akar repo). Target: **iPhone 14 (iOS 16 ke atas)**.

Isi tahap 3: **pencarian dan lagu sungguhan**. Mesin YouTube Music dari app Android (pencarian, pembacaan hasil, pengambilan audio dari klien
Apple YouTube) dipindah ke sini (folder `com/zann/engine`), jalan di Ktor (NSURLSession) sebagai ganti OkHttp. Tiga tab:

- **Cari**: cari lagu, ketuk untuk memutar (hasil pencarian jadi antrean), tombol ＋ menambahkan ke daftar putar.
- **Daftar putar**: buat, putar semua, hapus lagu, hapus daftar. Disimpan di HP (UserDefaults).
- **Memutar**: enam gaya lirik dengan lirik berwaktu dari LRCLIB, penggeser, lagu sebelumnya/berikutnya. Lagu berikutnya otomatis jalan.

Belum ada: gambar sampul, akun YouTube, chat, profil, layar kunci, unduhan.

Catatan: audio YouTube diputar AVPlayer dalam format AAC (Opus tidak didukung iOS). Kalau satu lagu ditolak server, tab Memutar menampilkan pesannya.

## Membangun (dari Termux, lewat GitHub)

```
cd ~/vibelys
unzip -o ~/storage/downloads/vibelys-ios-tahap3.zip -d ~/vibelys
git add -A
git commit -m "VIBELYS iPhone tahap 3"
git push
gh workflow run "iOS IPA"
gh run watch
```

Setelah selesai (sekitar 15 sampai 30 menit untuk build pertama), unduh IPA-nya:

```
gh run download -n vibelys-ios -D ~/storage/downloads/vibelys-ios
```

Hasilnya `VIBELYS.ipa`. Itu IPA **tanpa tanda tangan**: iPhone menolak memasangnya begitu saja.

## Memasang ke iPhone

Kamu butuh komputer (Windows atau Mac) sekali untuk memasang, atau akun Apple Developer berbayar.

1. Di iPhone: Pengaturan > Privasi & Keamanan > **Mode Pengembang** > nyalakan, lalu restart.
2. Di komputer, pasang **Sideloadly** (sideloadly.io) atau **AltStore** (altstore.io), sambungkan iPhone dengan kabel.
3. Pilih `VIBELYS.ipa`, masukkan Apple ID-mu; alat itu menandatangani dan memasangnya.
4. Di iPhone: Pengaturan > Umum > VPN & Manajemen Perangkat > percayai Apple ID-mu.

Dengan Apple ID gratis aplikasi kedaluwarsa tiap **7 hari** (pasang ulang). Akun Apple Developer berbayar (sekitar 99 dolar per tahun)
menghilangkan batas itu.

## Kalau build gagal

Ambil lognya: `gh run view NOMOR_RUN --log-failed | tail -n 60`. Dua hal yang paling mungkin:

- Versi Kotlin dan Compose Multiplatform di `build.gradle.kts` tidak cocok atau sudah usang: ganti pasangan angkanya.
- Versi Xcode di mesin GitHub (`runs-on: macos-15`) tidak cocok dengan Kotlin: ganti ke versi runner yang lain.
