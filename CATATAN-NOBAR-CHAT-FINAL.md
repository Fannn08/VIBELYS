# VIBELYS 2.1.17: Nobar tahap 3 + Chat Room (gabungan final)

Dokumen ini jujur soal apa yang SUDAH diverifikasi dan apa yang BELUM. Versi aplikasi tidak diubah (2.1.17 / versionCode 92).

## Ringkasan
Proyek gabungan sudah memuat Live Room (buat/gabung/keluar, Host kick/mute/transfer), voice chat LiveKit, nobar (ExoWatchPlayer + HLS),
chat teks (server + Android), dan kini jeda musik otomatis saat nobar. Tidak ada fitur lama yang dihapus atau didesain ulang.

## Perubahan yang dibuat di sesi ini
| Berkas | Perubahan |
|---|---|
| `app/src/main/kotlin/com/zann/music/ui/VyoraAppRoot.kt` | Memasang `RoomSession.pauseMusic = { PlayerManager.pause() }` lewat `DisposableEffect(Unit)`; dikembalikan ke `{}` saat root keluar dari komposisi. |
| `admin-server/test/contract.test.mjs` (baru) | Tes kontrak Android <-> server: tiap path di `RoomApi.kt` harus punya rute POST di `index.js`; fungsi impor ada di `room.js`; kode error penting dipetakan; field balasan ada. |
| `app/src/test/kotlin/com/zann/music/ChatLogTest.kt` (baru) | Tes JUnit logika daftar chat (kirim optimis, konfirmasi, tanpa ganda, urutan, gagal/coba lagi/hapus, batas 200) + pembacaan JSON `parseChat`. |
| `CATATAN-LIVE-ROOM-TAHAP-3.md` | Bagian "Wajib dipasang sendiri" diganti menjadi "SUDAH dipasang". |
| `CATATAN-NOBAR-CHAT-FINAL.md` (baru) | Dokumen ini. |

### A. Jeda musik (`pauseMusic`)
- `PlayerManager.pause()` hanya bertindak kalau musik memang sedang diputar dan controller sudah ada, jadi aman dipanggil berulang atau sebelum pemutar siap (tidak crash, tidak ada efek ganda).
- Dipanggil dari `ExoWatchPlayer.load()` (thread utama) tepat saat nobar dimuat, bukan tiap polling/sinkron.
- Musik hanya DIJEDA, tidak dihentikan atau dikosongkan. Setelah keluar dari nobar/room, pemutar musik normal dan bisa diputar lagi dari mini-player. Musik tidak otomatis lanjut sendiri.
- Hook dilepas saat `VyoraAppRoot` dibuang, jadi tidak ada referensi tersisa.

## Hasil audit (yang diperiksa dan statusnya)
Tidak ada kesalahan lain yang saya temukan lewat pemeriksaan statis selain `pauseMusic` yang belum terpasang. Saya tidak mengarang temuan.
- Endpoint: 13 path yang dipanggil `RoomApi.kt` semuanya punya rute di `index.js` (tidak ada risiko 404 dari sisi path). Dijaga oleh `contract.test.mjs`.
- Berkas Kotlin Chat/Nobar (`ChatLog.kt`, `RoomModels.kt`, `WatchModels.kt`, `RoomApi.kt`, `LiveRoomViewModel.kt`, `LiveRoomScreen.kt`, `WatchSection.kt`, `ExoWatchPlayer.kt`, dst.) dibaca penuh: lengkap, tidak terpotong, `import com.zann.music.*` semuanya menunjuk ke deklarasi yang ada (kecuali `R` yang digenerate), tidak ada deklarasi ganda, paket sesuai folder.
- Anggota yang dipakai UI (`vm.player`, `retryWatch`, `hostSeekTo`, `sendChat`, `retryChat`, `discardChat`, dst.) ada dan tanda tangannya cocok.
- Gradle: semua `libs.*` di `app/build.gradle` ada di `libs.versions.toml`; `media3-exoplayer-hls` terpasang; repositori jitpack ada di `settings.gradle.kts`; aturan ProGuard LiveKit ada.
- Pelepasan sumber daya: `ExoWatchPlayer.release()` dipanggil saat sesi berakhir dan saat berpindah room (aman dua kali); `SurfaceView` dilepas lewat `DisposableEffect`; suara diputus di `runSession().finally`.
- `error-build.txt` (log CI 4 Des) melaporkan `Unresolved reference 'log10'` di `AudioFxScreen.kt`; di ZIP ini sudah beres (import `kotlin.math.log10` ada, tipe Float cocok). Berkas log dibiarkan.

## Pengujian
### Berhasil dijalankan di sini
| Tes | Hasil |
|---|---|
| `node --no-warnings admin-server/test/room.test.mjs` | 21/21 lulus |
| `.../voice.test.mjs` | 8/8 lulus |
| `.../watch.test.mjs` | lulus |
| `.../chat.test.mjs` | 13/13 lulus |
| `.../contract.test.mjs` (baru) | 5/5 lulus; diuji juga gagal dengan benar saat rute sengaja dirusak |
| Pemeriksaan statis (kurung/blok, impor, duplikat, katalog versi) | tanpa temuan |

Server diuji dengan D1 tiruan (`node:sqlite`), bukan Cloudflare Workers sungguhan.

### BELUM bisa dijalankan di sini (tidak ada Android SDK, Gradle/Maven, dan jaringan di lingkungan ini)
- `./gradlew :app:compileDebugKotlin` dan `:app:testDebugUnitTest` (termasuk `ChatLogTest` baru, `WatchSyncTest`, `RoomRulesTest`, `PeerAudioTest`). Hasil tes Kotlin saya telusuri manual terhadap logikanya, tetapi itu BUKAN eksekusi.
- Build APK debug dan release (R8), `lintDebug`.
- Pemeriksaan dependency sungguhan (resolusi Maven).
- Uji di HP: video, HLS, sinkron antar-HP, suara, chat, jeda musik.

Jadi: JANGAN anggap APK sudah terbukti terkompilasi. Jalankan langkah di bawah dulu.

## Yang perlu dicek saat build / di HP
1. `protobuf-javalite`: NewPipe menarik 4.x, LiveKit dibangun dengan 3.x. Kalau build/jalan gagal dengan error protobuf, cek `./gradlew :app:dependencies --configuration debugRuntimeClasspath | grep protobuf` (belum bisa saya verifikasi).
2. `StreamResolver.resolveMuxed`: pastikan `info.videoStreams` dari NewPipe memang berisi stream gabungan (itag 18/22). Kalau kosong, penonton melihat "Video tidak bisa dimuat". Tautan langsung (.mp4/.webm/.m3u8) tidak terpengaruh.
3. Jeda musik: putar lagu, mulai nobar sebagai Host; lagu harus berhenti, lalu keluar room dan putar lagu lagi.
4. Dua HP: Host load video, penonton ikut < 3 dtk; pause/seek terikut; keluar-masuk room beberapa kali tanpa crash.
5. Chat: kirim/terima antar 2 akun, matikan jaringan lalu kirim ("Gagal terkirim" -> "Coba lagi" tidak ganda), 6 pesan cepat (rate limit).
6. `lintDebug`: ada baseline `app/lint-baseline.xml`; kode baru belum pernah dilint.

## Deployment server (tindakan manual)
Saya TIDAK men-deploy apa pun dan tidak memakai kredensial apa pun. Server baru berjalan setelah kamu melakukan ini:
1. Commit + push `admin-server/` (perubahan di `admin-server/**` otomatis memicu workflow "Deploy panel admin"), atau jalankan manual:
   `gh workflow run deploy-admin.yml --ref <branch>`.
2. Secret yang harus ada di GitHub (workflow yang memasangnya ke Cloudflare): `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`, `ADMIN_TOKEN`, `INGEST_KEY`.
   Voice chat butuh juga `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET` (`gh secret set <NAMA>`). Tanpa itu voice menampilkan "belum diaktifkan di server", tetapi chat dan nobar tetap jalan.
3. Tabel room/chat/nobar dibuat otomatis saat permintaan pertama; tidak ada migrasi manual.
4. Setelah deploy, cek cepat: buat room dari app, kirim satu pesan chat, mulai nobar.
5. Perubahan server kompatibel mundur: app lama mengabaikan field `chat` dan `watch`.

## Menjalankan tes sendiri
    # Server (Node 22+)
    for t in room voice watch chat contract; do node --no-warnings admin-server/test/$t.test.mjs; done
    # Android
    ./gradlew :app:compileDebugKotlin
    ./gradlew :app:testDebugUnitTest --tests "*ChatLogTest" --tests "*WatchSyncTest" --tests "*RoomRulesTest" --tests "*PeerAudioTest"
    ./gradlew assembleDebug
