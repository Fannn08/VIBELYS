# Fase 1: 10 efek nama baru (belum dikompilasi - cek saat build)

Efek nama baru (5 aesthetic + 5 lucu), hanya bisa dipakai kalau owner/admin memberikannya (sama seperti efek lama):
- Aesthetic: Aurora Malam (aurora), Sakura Lembut (sakuraname), Galaksi Ungu (galaxy), Senja Pastel (sunset), Hologram Pelangi (hologram)
- Lucu: Boba Gemas (bubbletea), Kucing Goyang (kitty), Oleng Pastel (wobble), Popcorn Loncat (popcorn), Pixel 8-bit (pixel)

File yang berubah:
- app/.../data/profile/ProfileExtras.kt  -> enum NameEffect (+ parameter label)
- app/.../ui/screens/profile/ProfileVisuals.kt -> tampilan, gerak, warna cincin, partikel, label
- admin-server/src/accounts.js -> daftar efek yang boleh diberikan
- admin-server/src/admin.js -> chip efek + preview di panel owner

Deploy: jalankan ulang workflow "Deploy panel admin", lalu build APK.
Cara beri: panel owner -> pilih akun -> "Efek nama" -> centang efek.
Cek saat build: ./gradlew :app:compileDebugKotlin
