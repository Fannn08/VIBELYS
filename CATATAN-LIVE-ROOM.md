# Live Room tahap 1: Buat Room + hak akses Host (app belum dikompilasi; server sudah dites, lihat "Cek saat build")

## Isi tahap ini
- Dialog **Buat Room**: nama bebas (maks 40 karakter, spasi dirapikan) + satu toggle:
  mati = Public (tanpa password), nyala = Private (kolom password muncul, 4-32 karakter).
- Pembuat room otomatis menjadi **Host**.
- Hak Host di `LiveRoomScreen` (menu titik tiga di setiap peserta lain):
  - **Keluarkan** (kick), dengan konfirmasi.
  - **Bisukan / Izinkan mic** (host mute): peserta yang dibisukan tidak bisa menyalakan mic sendiri.
  - **Pindahkan kontrol**: peran Host berpindah ke peserta itu, dengan konfirmasi. Host lama jadi peserta biasa.
- Peserta biasa: hanya daftar peserta dan tombol mic miliknya.

Layar **Gabung Room**: daftar room aktif (Public dan Private bergembok), pencarian nama room / host, muat ulang otomatis tiap 10 detik saat layar terlihat. Ketuk Public = langsung masuk; ketuk Private = dialog password (salah = pesan di dalam dialog); room penuh ditandai "Penuh"; room yang sudah kamu ikuti ditandai "Masuk lagi" (tanpa password).

Belum ada: audio/suara sungguhan (flag mic baru sebatas status), sinkron lagu.

## Berkas
Baru:
- `data/room/RoomModels.kt`, `RoomRules.kt`, `RoomApi.kt` (+ interface `RoomRepository`)
- `ui/screens/room/CreateRoomViewModel.kt`, `CreateRoomDialog.kt`, `JoinRoomViewModel.kt`, `JoinRoomScreen.kt`, `LiveRoomViewModel.kt`, `LiveRoomScreen.kt`
- `test/.../RoomRulesTest.kt`

Server: `admin-server/src/room.js` (baru) + `index-routes.patch` (9 baris di `index.js`).
Tidak ada berkas lama di app yang diubah. Hanya perlu satu pintu masuk (lihat "Pasang di navigasi").

## Server (admin-server/src/room.js)
Semua `POST /v1/room/<path>`, body berisi `u`, `s` (seperti chat) + header `x-zann-key`.
Balasan sukses `{"room": {...}}` kecuali dicatat lain. Gagal: HTTP 4xx + `{"error": "<kode>"}`.

| Path | Body tambahan | Catatan |
|---|---|---|
| `create` | `name`, `visibility` (public/private), `password` (private) | pembuat = host |
| `join` | `room`, `password` | `wrong_password` kalau salah |
| `list` | (kosong) | `{"rooms": [{id, name, visibility, host, count, max, joined}]}`; hanya room yang masih punya anggota aktif; room tempat kamu di-kick disembunyikan; maks 50, paling ramai dulu |
| `leave` | `room` | balasan `{}` |
| `state` | `room`, `rev` | `{"unchanged": true}` kalau rev sama; `kicked` kalau sudah dikeluarkan |
| `kick` | `room`, `target` | hanya host |
| `mute` | `room`, `target`, `muted` | hanya host |
| `transfer` | `room`, `target` | hanya host |
| `mic` | `room`, `muted` | ditolak (`forbidden`) kalau `muted_by_host` |

Bentuk room: `{id, name, visibility, host, rev, members: [{username, role: "host"|"member", mic_muted, muted_by_host, av}]}`.
Kode error yang dikenali klien: `invalid_name`, `invalid_password`, `wrong_password`, `not_host`/`forbidden`, `not_found`, `kicked`, `rate_limited`, `room_limit`.

## Perilaku server yang perlu diketahui
- Hak Host **ditegakkan di server**: `kick`, `mute`, `transfer` menolak (`not_host`, 403) kalau pemanggil bukan Host, dan menolak target = diri sendiri.
- Password disimpan sebagai PBKDF2-SHA256 (100.000 putaran, salt acak 16 byte), tidak pernah dikirim balik. Salah password >= 10x / 10 menit = `rate_limited`.
- Yang di-kick tidak bisa masuk lagi ke room itu (tabel `live_room_kicked`).
- **Host mute**: mic dimatikan paksa dan peserta tidak bisa menyalakannya. Saat dilepas, kunci terbuka tetapi mic tetap mati sampai peserta menyalakannya sendiri (tidak ada mic yang tiba-tiba hidup).
- **Host keluar**: anggota tertua otomatis jadi Host. Room kosong otomatis tertutup.
- Satu pengguna hanya bisa berada di satu room aktif; maks 20 peserta per room; maks 5 room dibuat per jam per pengguna.
- Peserta yang tidak polling selama 60 detik dianggap pergi dan dikeluarkan otomatis (mis. app ditutup / HP mati). Akibatnya app yang dibiarkan di latar belakang lebih dari semenit akan terlempar dari room.
- Kuota tulis D1: "terlihat terakhir" hanya ditulis tiap >= 15 detik per peserta, jadi polling 2,5 detik tidak menulis tiap kali. Tetap perhatikan batas tulis harian paket gratis kalau room ramai.

## Deploy server
1. Salin `admin-server/src/room.js` ke repo, lalu terapkan `admin-server/index-routes.patch` (`git apply`; hanya menambah 1 import + 9 rute di `src/index.js`). Tabel dibuat otomatis, sama seperti `chat.js`.
2. Jalankan ulang workflow "Deploy panel admin".
3. Tes lokal tanpa Cloudflare (Node 22+): `node --no-warnings admin-server/test/room.test.mjs`.

## Pasang di navigasi
```kotlin
var showCreate by remember { mutableStateOf(false) }
var showJoin by remember { mutableStateOf(false) }
var openRoomId by remember { mutableStateOf<String?>(null) }

// dua tombol di layar Teman / Beranda:
Button(onClick = { showCreate = true }) { Text("Buat Room") }
Button(onClick = { showJoin = true }) { Text("Gabung Room") }

if (showCreate) CreateRoomDialog(
    onDismiss = { showCreate = false },
    onCreated = { room -> showCreate = false; openRoomId = room.id },
)
if (showJoin) JoinRoomScreen(
    onBack = { showJoin = false },
    onCreate = { showJoin = false; showCreate = true },
    onJoined = { room -> showJoin = false; openRoomId = room.id },
)
openRoomId?.let { id -> LiveRoomScreen(roomId = id, onExit = { openRoomId = null }) }
```
Sesuaikan dengan cara `VyoraAppRoot` membuka layar penuh (`JoinRoomScreen` dan `LiveRoomScreen` adalah layar penuh).

## Cek saat build
- Server: 21 tes alur lulus (D1 ditiru dengan node:sqlite), tetapi belum dicoba di Cloudflare Workers sungguhan.
- App: saya tidak bisa mengompilasi di sini (tidak ada Android SDK): jalankan `./gradlew :app:compileDebugKotlin` lalu `:app:testDebugUnitTest --tests "*RoomRulesTest"`.
- Dipakai dari kode yang sudah ada: `AccountSync.credentials()`, `ProfileStore.active`, `VyoraTextField`, `IosSwitch`, `UserAvatar`, token warna `Vyora*`.
- ViewModel memakai parameter default (tanpa Factory), sama seperti `viewModel()` lain di proyek.
- Teks UI masih ditulis langsung dalam bahasa Indonesia (seperti `ContactDialogs.kt`); pindahkan ke `strings.xml` kalau mau dilokalisasi.
