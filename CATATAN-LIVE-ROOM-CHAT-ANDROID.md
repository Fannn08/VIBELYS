# Live Room: chat teks di Android (digabung dengan nobar tahap 3 + server chat)

Status: **belum dikompilasi** (tanpa Android SDK). Jalankan `./gradlew :app:compileDebugKotlin`.

Baru: `data/room/ChatLog.kt` (logika daftar pesan, murni).
Diubah: `RoomModels.kt` (ChatMessage, ChatStatus, ChatPage, RoomError.INVALID_MESSAGE), `watch/WatchModels.kt` (RoomPoll.chat),
`RoomApi.kt` (chatSend, chatList, `chat` di poll), `LiveRoomViewModel.kt` (kirim optimis + cid, ambil pesan saat `chat` naik, lencana belum terbaca),
`LiveRoomScreen.kt` (tab "Peserta | Chat", daftar pesan, kolom ketik).

Cek di HP: kirim/terima antar 2 akun, matikan jaringan lalu kirim (Gagal terkirim -> Coba lagi tidak ganda),
spam 6 pesan cepat (rate limit), keyboard terbuka di tab Chat (video disembunyikan sementara), lencana di tab Chat.
Server: timpa `room.js` + `index.js` dan jalankan ulang workflow "Deploy panel admin".
