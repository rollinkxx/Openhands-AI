# ADR-001 — Compose foundation-only, satu modul, anggaran ukuran ketat

Status: diterima (F0, 2026-11-24)

## Konteks

Aplikasi chat pribadi Android yang memakai agen OpenHands. Dua batasan dari
pengguna mendominasi keputusan teknis: **ukuran APK minimal** dan **tampilan
harus terasa seperti WhatsApp**.

## Keputusan

1. **Jetpack Compose, tetapi tanpa `material3`/`material`.** Hanya
   `runtime`, `ui`, `ui-graphics`, `foundation`. Seluruh kontrol (app bar,
   bubble, chip tanggal, composer, tombol) dibangun sendiri di
   `ui/components` di atas primitif foundation.
2. **Satu modul `:app`** dengan paket berlapis (`ui`, `data`, `domain`).
   Alasan: aplikasi ini < 15 ribu baris; modul terpisah menambah waktu build
   dan konfigurasi tanpa manfaat nyata.
3. **Tanpa Hilt/Koin, tanpa AppCompat, tanpa font atau wallpaper kustom.**
   DI manual lewat `Application`-level container.
4. **Tema platform** (`android:Theme.Material.*.NoActionBar`) + palet Compose.
   Tidak ada resource tema AndroidX.
5. **R8 full mode + shrinkResources** untuk build release, dengan
   `resourceConfigurations` dibatasi `en`/`in`.

## Konsekuensi

- Ukuran release terukur: **0,88 MB** (F0, hanya UI statis) vs 6,4 MB debug.
  Pada 0.5.0, penambahan Coil untuk gambar inline menaikkan APK release menjadi **1,65 MB**,
  masih di bawah anggaran 4 MB.
  Anggaran ≤ 4 MB masih menyisakan ruang untuk OkHttp, Room, DataStore,
  WorkManager, dan kode fitur.
- Semua kontrol harus dibuat manual: risiko aksesibilitas lebih tinggi, jadi
  setiap elemen interaktif wajib punya `contentDescription`, `Role`, dan
  target sentuh ≥ 48 dp.
- Menambah dependency wajib lewat peninjauan ukuran: tidak ada
  `material-icons-extended`, tidak ada Coil kecuali benar-benar perlu gambar.
- Bila UI kelak butuh komponen kompleks (date picker, dialog), kita bangun
  minimal sendiri atau terima kenaikan ukuran secara sadar.

## Alternatif yang ditolak

| Alternatif | Alasan ditolak |
|---|---|
| Compose + Material 3 | +1–2 MB tarball, token warna Material tidak cocok dengan target WhatsApp |
| Views + RecyclerView | Ukuran sedikit lebih kecil, tetapi streaming teks & animasi jauh lebih mahal untuk ditulis dan diuji |
| Flutter | Ukuran minimum ~10 MB, di luar anggaran |
| WebView shell | Bukan PWA, performa dan kontrol keamanan buruk |

## Bukti

- `./gradlew assembleRelease` → `app-release-unsigned.apk` 918 809 byte.
- `./gradlew testDebugUnitTest` → 4 tes, 0 gagal.
