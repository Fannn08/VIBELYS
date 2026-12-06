# Live Room tahap 2: Voice chat (LiveKit)

Status: server sudah dites (21 tes tahap 1 + 8 tes suara, LiveKit ditiru). Logika `LiveRoomViewModel` dikompilasi dan
diuji dengan tiruan. **APK belum pernah dikompilasi** (tanpa Android SDK) dan suara belum dicoba di HP sungguhan.

## Yang baru
- Voice chat nyata. Masuk room = pendengar; mic menyala hanya setelah ditekan (izin mikrofon diminta saat itu).
- Peredam bising dan echo: AEC + NoiseSuppressor perangkat keras (kalau HP mendukung) + pemrosesan WebRTC;
  AutomaticGainControl Android dipasang tambahan lewat `PlatformAgc`.
- Cincin hijau di sekitar avatar peserta yang sedang bicara.
- Menu peserta (ketuk baris): slider volume 0-100% dan "Bisukan untuk saya". Hanya di HP ini, diingat antar sesi.
- Host mute / kick ditegakkan di LiveKit, bukan hanya di tampilan.
- Pintu masuk: layar **Teman** > "Buat Room" / "Gabung Room".

## Aktifkan (sekali saja)
1. Buat project di https://cloud.livekit.io , salin URL (`wss://....livekit.cloud`), API Key, API Secret.
2. Di folder repo (Termux):

       gh secret set LIVEKIT_URL
       gh secret set LIVEKIT_API_KEY
       gh secret set LIVEKIT_API_SECRET

3. Commit + push, lalu pastikan workflow "Deploy panel admin" jalan (`gh workflow run deploy-admin.yml --ref <branch>`).
4. Build APK: `gh workflow run debug.yml --ref <branch>`.

API Secret hanya disimpan di GitHub/Cloudflare. Jangan ditaruh di `gradle.properties` atau kode app.

## Berkas
Baru: `admin-server/src/livekit.js`, `admin-server/test/voice.test.mjs`,
`data/room/voice/{VoiceEngine,LiveKitVoiceEngine,PlatformAgc,PeerAudio,PrefsPeerAudioStore}.kt`, `test/.../PeerAudioTest.kt`.

Diubah: `room.js`, `index.js` (rute `/v1/room/voice`), `deploy-admin.yml`, `RoomApi.kt`, `RoomModels.kt`,
`LiveRoomViewModel.kt`, `LiveRoomScreen.kt`, `FriendsScreen.kt`, `AndroidManifest.xml`, `app/build.gradle`, `proguard-rules.pro`.

## Batasan
- Suara hanya jalan selama layar room terlihat. Pindah app / layar mati = suara putus; saat kembali tersambung lagi
  dengan mic mati. Lewat 60 detik, server mengeluarkan peserta dari room (perilaku tahap 1).
  Suara di latar belakang butuh foreground service (tahap berikutnya).
- Selama di room, HP memakai mode panggilan: musik yang sedang diputar bisa berhenti. Perlu ditangani saat Watch Party.
- Host mute bisa hilang kalau peserta keluar lalu masuk lagi (data anggota dibuat baru). Pakai kick kalau mengganggu.
- Pencabutan token saat kick (`revoke_token_ts`) hanya berlaku di LiveKit Cloud.
- Paket gratis LiveKit (Build): 5.000 menit peserta dan 50 GB data keluar per bulan; kalau habis, sambungan baru gagal.
- APK bertambah besar karena pustaka native WebRTC.
- `versionName` / `versionCode` tidak diubah (2.1.17 / 92).

## Cek di HP (minimal 2 HP, 2 akun)
1. Build lolos. Titik rawan: NewPipe menarik protobuf-javalite 4.x sedangkan LiveKit dibuat dengan 3.x.
2. Dua arah terdengar; cincin menyala pada yang bicara.
3. Speaker keras tanpa headset: tidak ada gema/feedback. Coba juga headset kabel dan Bluetooth.
4. Slider volume dan local mute hanya memengaruhi HP sendiri.
5. Host mute: suara peserta berhenti; setelah diizinkan, ia bisa menyalakan mic lagi dan terdengar.
6. Kick: peserta langsung tidak mendengar dan tidak terdengar.
7. Tombol "ambil foto" di chat masih berfungsi.
8. Release (R8): ulangi 2 pada APK release.
