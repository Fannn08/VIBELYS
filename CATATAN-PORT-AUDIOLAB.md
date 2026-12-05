# Port Audio Lab (dari VIBELYS src-final ke 2.1.13) - rencana bertahap

Sumber: `VIBELYS-src-final` (package com.zann.zlys, Hilt, ~17rb baris Kotlin + ~83rb baris C++).
Tujuan: `VIBELYS-2.1.13 login-chat` (package com.zann.music, tanpa Hilt, Media3).

Aturan penting: file Kotlin yang dipindah TETAP memakai package aslinya (`com.zann.zlys.eq...`).
Nama fungsi JNI di C++ memuat nama package (mis. `Java_com_zann_zlys_eq_mixer_MixerNative_*`), jadi
dengan package asli tidak ada C++ yang perlu diubah. Package source boleh beda dari applicationId.

## Tahap 1 - Mesin native  [SELESAI, belum dites di perangkat]
- `app/src/main/cpp/` : `fx` (mixer, efek, loudness, liveprog), `stage` (ruang 3D), `third_party/jamesdsp_eel2`, `CMakeLists.txt`.
- `app/build.gradle` : blok `externalNativeBuild` ke CMake.
- `eq/mixer/MixerNative.kt` dan `eq/stage/StageNative.kt` (jembatan JNI, tanpa dependensi lain).
- Cek di sini: 9 dari 11 file C++ lolos pemeriksaan sintaks g++. `fx_jni.cpp` dan `stage_jni.cpp` belum bisa
  dicek (tidak ada jni.h di sandbox), tapi tidak diubah dari aslinya.

## Tahap 2 - Lapisan DSP Kotlin  [SELESAI, belum dikompilasi]
`eq/audio/*` (prosesor Media3), `eq/mixer/*`, `eq/stage/*`, `eq/data/*`, `EqSettings`, `AudioLabStore`.
Disambung ke `VyoraRenderersFactory.buildAudioSink`: rantai sekarang loudness, spatial, style, lalu rantai Audio Lab.
Yang dikerjakan:
- Seluruh paket `com.zann.zlys.eq` (35 file) + `AudioOutputs` disalin; paket asli dipertahankan (syarat JNI).
- Hilt dilepas (`@Inject`/`@Singleton`); diganti `AudioLabGraph` (objek tunggal) dan `AudioLabPipeline` (satu per ExoPlayer).
- Timber diganti shim kecil `utils/Timber.kt`; `AppProxy` dibuang dari AutoEq (pakai OkHttp biasa).
- `AudioFxChainProcessor` versi ringkas (tanpa silence/haptic/crossmix, itu Tahap 5).
- Gradle: plugin + library kotlinx.serialization (dipakai MixerStore/AudioLabStore untuk simpan JSON).
- 165 string Audio Lab ke `values/strings_audiolab.xml` (hanya Inggris; src-final memang belum punya terjemahan Indonesia untuk string ini).
- `PlaybackService.onDestroy` + pergantian ekor crossfade melepas pipeline.
Belum: ReplayGain tag (TrackLevel belum diisi dari tag file), dan belum ada layar yang mengubah pengaturannya (Tahap 3-4).
Efek samping yang perlu dicek: equalizer lama (`AudioEffects.kt`) masih aktif; setelah Tahap 4 dua-duanya jangan menyala bersamaan.

## Tahap 3 - State / DI  [SELESAI, belum dikompilasi]
Ganti `hiltViewModel()` + `@Inject` (AudioLabViewModel dll.) dengan ViewModel factory biasa.
Ganti `rememberPreference` / `constants.*Key` dengan pengaturan 2.1.13 (`SettingsRepository`).
Yang dikerjakan:
- `AudioLabViewModel` dan `MixerViewModel` tanpa Hilt; dibuat lewat `audioLabViewModel()` / `mixerViewModel()` (dari `AudioLabGraph`). Di Tahap 4, semua `hiltViewModel()` di layar diganti dua fungsi ini.
- `AudioLabViewModel` tidak lagi memegang `sources` (SourceModules milik src-final, tidak ada di 2.1.13); kartu "Audio Quality" di hub akan membaca pengaturan 2.1.13 (Tahap 4/5).
- `utils/AudioLabPrefs.kt`: `rememberPreference` / `rememberEnumPreference` dengan DataStore sendiri ("audiolab_prefs").
- `constants/AudioLabKeys.kt`: kunci + enum yang dipakai layar (AudioQuality, AudioPassMode, CrossmixMode, dll.).
- `AudioLabPlayerLink.kt`: `LocalPlayerConnection` versi kecil (isPlaying, playerVolume, audioOutputs); diisi dari PlaybackService di Tahap 4.
Perlu diingat: pengaturan yang memengaruhi pemutaran (kualitas, USB, transisi) masih tersimpan terpisah dari `SettingsRepository`;
disatukan di Tahap 5 dan 6 supaya tidak ada dua sumber kebenaran.
- Belum dibawa: `ModulesViewModel` (daftar sumber lagu src-final), dipakai layar Audio Quality (Tahap 5).

## Tahap 4 - UI  [SELESAI, belum dikompilasi]
- Layar Audio Lab (hub), Equalizer, Audio FX, 3D Stage, Mixer disalin dari src-final ke `com/zann/zlys/ui`.
- Rute di `VyoraAppRoot` (`audioLabScreen`). Menu Equalizer lama (`settings/equalizer`) membuka hub Audio Lab.
- Equalizer lama dihapus: `AudioEffects.kt` dan `ui/screens/settings/EqualizerScreen.kt`. Data `EqualizerSettings` dibiarkan (tidak dipakai efek).
- Komponen yang di src-final terikat sistem skin/pemutar dibuat versi ringkas: PopupSheet, SubSettingsScaffold,
  TextFieldDialog, slider. Tampilannya sedikit beda dari src-final.
- Speed/pitch Audio Lab dan jenis keluaran untuk 3D Stage disambung di `PlaybackService`.
- Dihilangkan karena tidak tersambung ke apa pun di 2.1.13: Dolby Atmos, kurva volume, ReplayGain, room reverb di 8D.
- Audio Quality, Transition, Audio Pass tampil redup "Segera hadir".
- Keep rule ProGuard untuk kelas JNI.
- Perlu dicek: string Audio Lab hanya bahasa Inggris; pemuatan mixer tersimpan saat aplikasi baru dibuka.

## Tahap 5 - Audio Quality + Transition  [SELESAI versi ringkas, belum dikompilasi]
Versi src-final bergantung pada sistem modul sumber lagu (JioSaavn, Apple Music, Monochrome) dan mesin Crossmix
(analisis beat, planner, CrossmixTransitionAudioProcessor, tabel PlaylistTransition) yang tidak ada di 2.1.15.
Karena itu halaman ditulis ulang bergaya Audio Lab dan tersambung ke pengaturan 2.1.15 yang sudah berfungsi:
- `AudioQualityPage`: kualitas Wi-Fi, data seluler, unduhan (`audioQuality`, `mobileQuality`, `downloadQuality`).
- `AudioTransitionPage`: crossfade hidup/mati dan durasi 1-12 detik (`crossfade`, `crossfadeSeconds`).
- File: `ui/screens/audiolab/AudioLabSystemScreens.kt`; rute `audio_quality`, `audio_transition`, `audio_pass`.
Belum dibawa: Crossmix penuh (gaya transisi, penyelarasan beat, urutan sumber lagu).

## Tahap 6 - Audio Pass  [SELESAI versi ringkas, belum dikompilasi]
`AudioPassPage` tersambung ke `outputPcmMode` dan `preferUsbDac` serta menampilkan status keluaran aktif.
Belum dibawa: jalur USB langsung/eksklusif (`usb_pass.cpp`, `exclusive_pass.cpp`, `store_guard.cpp`, libusb,
`playback/audio/pass/*`). Ini bagian paling berisiko dan butuh pengujian dengan DAC fisik.

## Catatan
Tidak ada compiler Kotlin/Gradle di sandbox, jadi hasil Kotlin baru terbukti saat build di GitHub Actions kamu.

## Tahap 7 - Crossmix penuh  [SELESAI, belum dikompilasi]
Dibawa dari src-final (package `com.zann.zlys` dipertahankan): `crossmix/*` (analisis, planner, gaya, bar, TransportMoves, repositori analisis),
`playback/CrossmixDirector`, `playback/audio/CrossmixTransitionAudioProcessor`, `StreamPcmDecoder`, `mixit/MixItEngine` + `MixItModels` (hanya untuk MixItSpec/skrip).
Penyesuaian di 2.1.15:
- `VyoraRenderersFactory`: prosesor Crossmix paling depan di rantai tiap pemutar, dibungkus `CrossmixClockSink` (cap waktu). AudioTrack kini menerima speed/pitch langsung (`setEnableAudioTrackPlaybackParams(true)`), supaya perubahan tempo tidak mengosongkan rantai di tengah transisi. PERLU DICEK: speed/pitch Audio Lab dan Sound Style.
- `PlaybackService`: pemutar bisa ditukar (`player` diganti saat promote), `CrossmixHost` membuat pemutar sisi masuk, memindahkan listener, sesi media, ListeningTracker; `Crossfader` membaca pemutar lewat provider.
- Mode transisi: `CrossmixModeKey` di DataStore Audio Lab. Belum pernah memilih: saklar crossfade lama (hidup = Manual, mati = Off). Crossmix tidak menyala sendiri.
- Lirik: `lyrics/LyricsUtils` versi kecil (baca LRC saja); `LyricsRepository` 2.1.15 diubah ke bentuk LRC di host.
- `PlaylistTransition` jadi kelas biasa tanpa Room (Mix It buatan sendiri belum dibawa; host selalu mengembalikan null).
- UI: `AudioTransitionPage` ditulis ulang; kartu hub dan menu Settings lama disinkronkan; string di `strings_crossmix.xml` (en + id).
Batas: hanya PCM 16-bit mono/stereo; lagu float/hi-res diputar biasa. Diblokir saat repeat satu, casting, sleep timer akhir lagu, skip silence.
Belum dibawa: fade jeda/lewati (TransportTransitions), skip-blend, Mix It editor, jalur USB Audio Pass.
