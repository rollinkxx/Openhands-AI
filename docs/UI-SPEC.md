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

## Perilaku (yang membuat terasa WhatsApp)

1. **Bubble menempel ke sisi pengirim**, bukan di tengah. Pesan sendiri hijau.
2. **Jam di dalam bubble**, rata kanan bawah, warna `textSecondary`.
3. **Pemisah tanggal** di tengah ("HARI INI", "KEMARIN", "12/11/2026").
4. **Composer**: ikon mikrofon saat kosong, berubah jadi tombol kirim hijau saat ada teks. `ImeAction.Send` mengirim tanpa menutup keyboard.
5. **Auto-scroll** ke pesan terakhir saat ada pesan baru.
6. **Status bar berwarna sama dengan app bar**, navigasi bawah mengikuti latar.
7. **Typing/streaming**: titik-titik animasi di bubble masuk saat agen mulai, lalu teks mengalir ke bubble yang sama (bukan bubble baru per token).
8. **Tool call agen** dirender sebagai kartu kecil abu-abu di dalam bubble ("terminal · 0.4 s"), dapat diperluas. Bukan blok JSON mentah.
9. **Long-press bubble** → salin teks; tautan & blok kode tetap dapat dibaca.
10. **Kirim ulang** dengan menekan ikon peringatan; status: jam → centang → centang ganda biru.

## Larangan (agar tidak menyimpang dari target "minimal")

- Tanpa Material 3/appcompat; hanya `foundation` + komponen kustom.
- Tanpa font kustom (pakai Roboto sistem).
- Tanpa wallpaper doodle (menambah aset; latar solid + warna sesuai token).
- Tanpa library ikon besar; semua ikon vector XML yang dibuat sendiri (5 buah saat ini).

## Anggaran ukuran

| Komponen | Anggaran |
|---|---|
| APK release total | ≤ 4 MB (terukur F0: **0,88 MB** tanpa jaringan/DB) |
| Aset gambar | ≤ 50 KB |
| Font | 0 |
| Native lib | hanya yang dibawa AndroidX (~37 KB) |
