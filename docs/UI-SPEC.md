# UI Spec — Rollink Chat (WhatsApp fidelity)

Acuan visual: WhatsApp Android. Tujuannya bukan meniru logo/merek, tetapi
*perilaku & proporsi* yang membuat chat terasa familiar dan cepat.

## Token warna

| Token | Light | Dark |
|---|---|---|
| `brand` (app bar, tombol kirim) | `#008069` | `#1F2C34` |
| `textOnBrand` | `#FFFFFF` | `#E9EDEF` |
| `background` (kanvas chat) | `#EFEAE2` | `#0B141A` |
| `bubbleIn` | `#FFFFFF` | `#202C33` |
| `bubbleOut` | `#D9FDD3` | `#005C4B` |
| `textPrimary` | `#111B21` | `#E9EDEF` |
| `textSecondary` (jam, status) | `#667781` | `#8696A0` |
| `composer` | `#FFFFFF` | `#1F2C34` |
| `icon` | `#54656F` | `#8696A0` |
| `dateChip` | `#FFFFFF` | `#182229` |
| `divider` | `#CFC7B9` | `#2A3942` |
| `danger` | `#C62828` | `#FF8A80` |
| `tick` | `#53BDEB` | `#53BDEB` |
| `scrim` | `#66000000` | `#99000000` |
| `link` | `#00695C` | `#53BDEB` |

## Geometri

| Elemen | Nilai |
|---|---|
| Tinggi app bar | 56 dp + status bar |
| Avatar header | 36 dp, lingkaran, inisial 14 sp |
| Judul header | 17 sp, SemiBold, 1 baris |
| Subjudul header | 12 sp, alpha 0.85 |
| Sudut bubble | 8 dp; sudut "ekor" 2 dp pada sisi pengirim |
| Padding bubble | start/end 10 dp, atas 6 dp, bawah 5 dp |
| Teks pesan | 15 sp, line-height 20 sp |
| Jam di bubble | 11 sp, rata kanan bawah |
| Lebar maks bubble | 320 dp (≈78% layar 410 dp) |
| Jarak antar bubble | 2 dp (grup), 6 dp antar pengirim berbeda |
| Date chip | pill 8 dp, teks 11 sp |
| Composer | pill 24 dp, tinggi min 48 dp, teks 16 sp |
| Tombol kirim | 48 dp lingkaran penuh, ikon 22 dp |
| Target sentuh minimum | 48×48 dp |
| Badge context | 64×48 dp, teks 12 sp + 9 sp |
| Avatar daftar | 46 dp, inisial 16 sp |
| Gambar inline | lebar penuh bubble, tinggi 96–260 dp, sudut 6 dp |

## Perilaku (yang membuat terasa WhatsApp)

1. **Bubble menempel ke sisi pengirim**, bukan di tengah. Pesan sendiri hijau.
2. **Jam di dalam bubble**, rata kanan bawah, warna `textSecondary`.
3. **Pemisah tanggal** di tengah ("HARI INI", "KEMARIN", "24 November 2025").
4. **Composer**: satu tombol lampiran (paperclip, `cd_attach`) di kiri membuka menu kecil berisi dua pilihan: **Gambar** (`PickMultipleVisualMedia`, fallback `GetMultipleContents` dengan `image/*`) dan **Berkas** (`OpenMultipleDocuments`, `*/*`). Tidak ada ikon mikrofon; tombol kirim hijau selalu tampil dan meredup saat composer kosong. `ImeAction.Default`: Enter menambah baris baru, hanya tombol kirim yang mengirim.
5. **Auto-scroll** ke pesan terakhir saat ada pesan baru.
6. **Status bar berwarna sama dengan app bar**, navigasi bawah mengikuti latar.
7. **Typing/streaming**: titik-titik animasi di header saat agen mulai, lalu teks mengalir di baris streaming (bukan bubble baru per token) tanpa kursor/pointer di ujung teks. Streaming tidak memaksa gulir bila pengguna sedang membaca riwayat, dan hanya menggulir saat baris terbaru benar-benar melewati lipatan layar.
8. **Tool call agen** dirender sebagai chip ringkas `N aktivitas · ringkasan`; ketuk untuk delapan aktivitas terakhir. Bukan blok JSON mentah.
9. **Long-press bubble** → panel aksi: **Salin semua** (teks juga bisa diseleksi), **Kutip** (menambahkan teks sebagai `> …` ke draf), dan **Bagikan** (chooser sistem). Tautan & blok kode tetap dapat dibaca.
10. **Kirim ulang** dengan menekan ikon peringatan; status: jam → centang → centang ganda biru.
11. **Gambar inline**: gambar dari agen tampil di bubble, ketuk untuk layar penuh; URL teks menjadi tautan yang bisa diketuk.
12. **Kontrol agen**: tombol jeda/lanjutkan di header memanggil endpoint interrupt/run agen; status "paused" menang atas indikator streaming.
13. **Context window**: badge `ctx`/persentase di header membuka dialog pemakaian context; data berasal dari event `stats`/`full_state`.
14. **Daftar percakapan**: avatar berwarna stabil per id, ring status Agent Pulse (bekerja/menunggu/perlu Anda/dijeda/bermasalah), badge **Perlu Anda**/**Ada masalah**/**Dijeda**, header ringkasan pulse di atas daftar, bagian **Perlu Anda** dipisah di atas, dan chip `N aktivitas · ringkasan` untuk aktivitas terakhir. Baris yang punya balasan baru menampilkan titik belum dibaca; membuka percakapan menghapus titik itu.
15. **Penalaran agen**: hanya satu chip ringkas (`Penalaran agen` / `Penalaran · N langkah`) di transkrip. Ketuk chip membuka bottom sheet berisi teks penalaran lengkap (redaksi `Redact.text`, cap 4.000 karakter, dapat digulir) dengan tombol Salin dan Tutup. Sheet tidak pernah terbuka sendiri saat streaming.
16. **Markdown**: tebal, kode inline, tautan, dan blok kode berpagar dengan label bahasa + tombol **Salin kode**; teks streaming yang belum tertutup tetap tampil.
17. **Pencarian**: daftar percakapan punya kolom cari judul/preview; header chat membuka dialog cari pesan dan melompat ke posisi hasil.
18. **FAB pesan baru**: muncul saat pembaca menggulir ke atas, dengan badge jumlah pesan baru; tidak muncul saat sudah di dasar.

## Larangan (agar tidak menyimpang dari target "minimal")

- Tanpa Material 3/appcompat; hanya `foundation` + komponen kustom.
- Tanpa font kustom (pakai Roboto sistem).
- Tanpa wallpaper doodle (menambah aset; latar solid + warna sesuai token).
- Tanpa library ikon besar; semua ikon vector XML yang dibuat sendiri (13 ikon: 12 UI + `ic_notification`).

## Anggaran ukuran

| Komponen | Anggaran |
|---|---|
| APK release total | ≤ 4 MB (terukur 0.6.6: **1,89 MiB / 1.984.261 byte**; 0.5.0: 1,65 MB dengan Coil; F0 0,88 MB) |
| Aset gambar | ≤ 50 KB |
| Font | 0 |
| Native lib | hanya yang dibawa AndroidX (~37 KB) |
