# Audit performa & skalabilitas — 2026-11-24

Ruang lingkup: klien Android. Tidak ada perangkat/emulator pada sesi ini, jadi angka
runtime (startup, jank, memori) **belum** diukur. Audit ini memakai bukti statis dan
pengukuran build yang bisa diulang.

## 1) Baseline terukur

| Metrik | Nilai | Cara |
|---|---|---|
| Ukuran APK rilis 0.6.2 | 1.953.341 byte (1,86 MiB) | `stat -c%s app/build/outputs/apk/release/app-release.apk` |
| Suite unit test | 402 tes | XML `app/build/test-results/testDebugUnitTest/*.xml` |
| Waktu suite penuh | ±3–4 menit di sandbox ini | `./gradlew testDebugUnitTest` |
| Batas transkrip lokal | 4.000 baris; tampilan awal 1.500 | `EventStore.MAX_STORED`, `HISTORY_PAGE_SIZE` |
| Halaman riwayat server | 20 × 100 event | `MAX_HISTORY_PAGES` |
| Buffer socket | 256 frame | `INBOUND_CAPACITY` |
| Backoff outbox | 1 s → 60 s | `MAX_OUTBOX_BACKOFF_MS` |

## 2) Temuan dan tindakan

| ID | Temuan | Dampak | Status |
|---|---|---|---|
| PERF-01 | `EchoRules.staleLocalCopies` memindai seluruh transkrip untuk setiap baris lokal → O(n²) pada layar 1.500 pesan | recomposition chat bisa boros CPU saat banyak pesan lokal | **fixed**: indeks `text → server rows` sekali, lalu cek per baris lokal |
| PERF-02 | `EventStore.load()` mengurutkan seluruh isi (maks 4.000) setiap panggilan | biaya O(n log n) per load; masih wajar untuk 4.000 | diterima: batas keras 4.000 menjaga biaya |
| PERF-03 | `ConversationListScreen` membekukan `nowMs` saat daftar berubah | label "Terakhir aktif" tidak bertambah saat layar diam | terbuka: perlu ticker 30 s; bukan regresi performa |
| PERF-04 | Tidak ada Macrobenchmark/startup profile di CI | regresi startup tidak tertangkap otomatis | terbuka: rekomendasi `androidx.benchmark.macro` |
| PERF-05 | Gambar memakai Coil default memory/disk cache | ukuran cache tidak dibatasi eksplisit | diterima: Coil membatasi cache berdasarkan memori perangkat |

## 3) Perubahan yang diterapkan

`EchoRules.staleLocalCopies` sekarang membangun indeks server berdasarkan teks yang sudah
di-trim, lalu hanya memeriksa kandidat dengan teks yang sama. Semantik tetap: hanya baris
`local-*` berstatus `SENT`, teks tidak kosong, dan selisih waktu dalam jendela user/agen.
Tes `EchoRulesTest` tetap hijau.

## 4) Rekomendasi berikutnya

1. Tambah Macrobenchmark untuk startup dan scroll transkrip 1.500 pesan.
2. Tambah ticker 30 detik untuk label waktu relatif di daftar.
3. Ukur memori gambar dengan 20 gambar besar di satu percakapan.
4. Pertimbangkan `LazyColumn` `contentType`/key yang sudah ada dipertahankan saat menambah
   fitur baru.

## 5) Batasan

- Klaim performa runtime tidak dibuat tanpa pengukuran perangkat.
- Angka ukuran APK berasal dari build 0.6.2; build 0.6.3 akan dicatat di QA rilis.
