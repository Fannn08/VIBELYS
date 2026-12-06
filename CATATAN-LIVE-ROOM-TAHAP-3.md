# Live Room tahap 3: Nobar (Watch Party) di Android

Status: **belum dikompilasi** (tanpa Android SDK) dan belum dicoba di HP. Logika sinkron murni
(`WatchSync`, `WatchSources`) punya tes JUnit; sisanya perlu `./gradlew :app:compileDebugKotlin`.

## Cara kerja
- Server tetap sumber kebenaran. Tiap polling `state` (2,5 dtk) membawa `watch`; penonton menyamakan pemutarnya
  lewat `WatchSync.reconcile`: muat sumber baru, ikuti play/pause, lompat kalau selisih > 1,5 dtk (dijeda 4 dtk
  antar lompatan, tidak melompat saat buffering; perintah Host selalu dituruti).
- Host mengontrol: `load` (server dulu, baru pemutar lokal), `play`/`pause`/`seek` (pemutar lokal dulu, server mengikuti),
  `sync` tiap 5 dtk (posisi asli), `clear`. Selama perintah Host "terbang" (4 dtk), hasil polling lama diabaikan.
- Pemutar (`ExoWatchPlayer`) dimiliki `RoomSession`, jadi mini-bar tidak memutus video. Layar hanya menempelkan SurfaceView.
- YouTube: hanya stream progresif gabungan video+audio (`StreamResolver.resolveMuxed`, maks 720p, biasanya 360p).
  Tautan langsung: .mp4/.webm/.m3u8 (HLS) dst.

## Berkas
Baru: `data/room/watch/{WatchModels,WatchSync,WatchPlayer,ExoWatchPlayer}.kt`, `ui/screens/room/WatchSection.kt`,
`test/.../WatchSyncTest.kt`.
Diubah: `RoomModels.kt` (RoomError +2), `RoomApi.kt` (`poll`, `watch`, `parseWatch`), `LiveRoomViewModel.kt`,
`RoomSession.kt`, `LiveRoomScreen.kt` (1 baris `WatchSection` + 2 pesan), `StreamResolver.kt` (`muxed`, `resolveMuxed`),
`gradle/libs.versions.toml` + `app/build.gradle` (`media3-exoplayer-hls`).
`RoomRepository` mendapat `poll` dan `watch` dengan implementasi bawaan, jadi tiruan lama di tes tetap kompatibel.

## Jeda musik saat nobar (SUDAH dipasang)
Sudah dipasang di `VyoraAppRoot.kt` lewat `DisposableEffect` (lihat `CATATAN-NOBAR-CHAT-FINAL.md`):

    RoomSession.pauseMusic = { PlayerManager.pause() }

## Cek saat build / di HP
1. `NewPipeExtractor`: pastikan `info.videoStreams` memang berisi stream gabungan (itag 18/22). Kalau kosong,
   `resolveMuxed` melempar IOException dan penonton melihat "Video tidak bisa dimuat".
2. Suara: voice chat memakai mode panggilan; cek suara video tetap keras lewat speaker saat mic dipakai
   (kalau pelan / ke earpiece, perlu atur `AudioManager` di `LiveKitVoiceEngine`).
3. Dua HP: Host load YouTube, penonton ikut mulai < 3 dtk; pause/seek Host terikut; tarik seek Host, penonton lompat.
4. Host keluar/transfer: Host baru melanjutkan tanpa video mengulang.
5. Pindah menu (mini-bar): suara video tetap jalan; buka lagi, video tampil di posisi yang benar.
6. Latensi jaringan tidak dikompensasi (posisi bisa telat ~100-300 ms), masih di bawah toleransi.
