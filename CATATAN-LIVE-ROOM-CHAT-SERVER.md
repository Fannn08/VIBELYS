# Live Room: chat teks, sisi server (`room.js`)

Status: **tes lokal lulus** (21 tes room, nobar, 8 tes suara, 13 tes chat baru; D1 ditiru dengan node:sqlite).
Belum dicoba di Cloudflare Workers sungguhan. Tabel dibuat otomatis, tidak perlu migrasi manual.

## Endpoint (POST, body berisi `u`, `s` + header `x-zann-key`, seperti endpoint room lain)
| Path | Body tambahan | Balasan |
|---|---|---|
| `/v1/room/chat/send` | `room`, `text`, `cid?` | `{msg: {id, user, text, ts}}` |
| `/v1/room/chat/list` | `room`, `after?` | `{messages: [{id, user, text, ts}], last}` |

`/v1/room/state` sekarang juga membalas `chat` (id pesan terbaru di room, 0 = kosong), di balasan `unchanged` maupun penuh.
Klien TIDAK perlu polling chat sendiri: panggil `chat/list` hanya kalau `chat` > id terakhir yang sudah dilihat.

Kode error baru: `invalid_message` (400: kosong / karakter tidak sah / `cid` jelek). Lainnya memakai yang sudah ada:
`forbidden`, `kicked` (403), `not_found` (404), `rate_limited` (429).

## Aturan
- Hanya anggota room. Yang di-kick mendapat `kicked`.
- Teks: karakter kontrol dan karakter pengacak arah (RTL override) dibuang, baris kosong berlebih dirapikan, dipotong 400 karakter.
- Anti-spam: maks 5 pesan per 5 detik per pengguna per room.
- `cid` (8-36 karakter huruf/angka/_/-) dibuat klien per pesan. Kirim ulang dengan `cid` sama (jaringan putus) mengembalikan
  pesan yang sama, tidak membuat ganda.
- Peserta hanya melihat pesan sejak ia bergabung (privasi room Private). Ingat: peserta yang terlempar karena tidak polling
  60 detik lalu masuk lagi dihitung bergabung baru.
- `list` dengan `after` = 0: 50 pesan terbaru (urut lama ke baru). `after` > 0: pesan sesudah id itu, maks 50.
  Gunakan `last` sebagai `after` berikutnya (kalau halaman penuh, `last` = id pesan terakhir yang dikirim, jadi tidak ada yang terlewat).
- Riwayat dipangkas ke 200 pesan per room (dicek tiap kelipatan 25 pesan) dan dihapus saat room tertutup.
- Biaya: 1 query baca tambahan (`MAX(id)`) per polling `state`; kirim pesan = 3 baca + 1 tulis (+1 tulis `seen` tiap >= 15 dtk).

## Berkas
Baru: `admin-server/test/chat.test.mjs`. Diubah: `admin-server/src/room.js` (tabel `live_room_chat`, `roomChatSend`,
`roomChatList`, `chat` di `roomState`, hapus chat di `afterDeparture`), `admin-server/src/index.js` (import + 2 rute).

## Deploy
1. Timpa `room.js` dan `index.js`, jalankan ulang workflow "Deploy panel admin".
2. Tes lokal (Node 22+): `node --no-warnings admin-server/test/chat.test.mjs`.
3. Perubahan kompatibel: app lama mengabaikan field `chat` di `state`.
