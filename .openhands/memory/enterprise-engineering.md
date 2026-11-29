# Aturan eksekusi: End-to-End Enterprise-Grade Software Engineering

Diminta pemilik pada 2026-11-24; ditegaskan ulang pada 2026-11-27. Berlaku untuk seluruh pekerjaan di proyek ini.
Disimpan terpisah dari `MEMORY.md` agar aturan lengkap tidak membanjiri indeks, dan
terpisah dari memori agen default (`~/.openhands/memory/`): ini memori proyek.

## Teks asli pemilik (verbatim)

```text
Execute this project using
End-to-End Enterprise-Grade Software Engineering.

Requirements:
1. Deep Technical Research
2. Comprehensive Codebase Analysis
3. Advanced System Architecture
4. Production-Grade Implementation
5. Enterprise-Level Security
6. Comprehensive Testing & Debugging
7. Performance & Scalability Optimization
8. Full CI/CD Integration
9. Infrastructure & Database Auditing
10. Production Deployment & Monitoring

Do not settle for prototype-level solutions.
Prioritize security, reliability, maintainability,
scalability, and long-term sustainability.
```

## MANDAT

Jalankan proyek dengan **End-to-End Enterprise-Grade Software Engineering**.
Jangan berhenti pada solusi tingkat prototipe. Prioritaskan keamanan, keandalan,
kemampuan pemeliharaan, skalabilitas, dan keberlanjutan jangka panjang.

## Sepuluh tahap wajib

1. **Riset teknis mendalam** — baca sumber primer (kode, API, dokumentasi resmi,
   log, data), bukan asumsi. Catat versi dan batasan.
2. **Analisis codebase menyeluruh** — pahami alur, kontrak, dependensi, dan
   konvensi sebelum mengubah kode.
3. **Arsitektur sistem tingkat lanjut** — pilih batas modul, arah dependensi,
   dan jalur data yang jelas; jelaskan trade-off.
4. **Implementasi kelas produksi** — perubahan minimal, idiomatik, tanpa kode
   mati atau komentar naratif.
5. **Keamanan tingkat enterprise** — least privilege, validasi input, sanitasi
   nama berkas, batas ukuran, rahasia hanya lewat HTTPS/localhost, redaksi data
   sensitif, dan tidak menulis kredensial ke repo.
6. **Pengujian & debugging menyeluruh** — tes unit/integrasi/Compose yang
   menembus jalur nyata, bukan mock yang menghindari masalah. Reproduksi dulu,
   lalu perbaiki akar masalah.
7. **Optimasi performa & skalabilitas** — ukur; hindari pekerjaan berat di main
   thread, batasi memori, dan jaga idempotensi/retry.
8. **Integrasi CI/CD penuh** — `testDebugUnitTest`, `lintDebug`, `ktlintCheck`,
   `detekt`, `koverVerifyDebug`, `cyclonedxBom`, `assembleDebug` harus hijau.
9. **Audit infrastruktur & database** — periksa migrasi, indeks, invarian,
   retensi, dan jalur rollback; jangan apply SQL manual ke produksi.
10. **Deploy & monitoring produksi** — verifikasi build, pantau CI, catat bukti
    primer, dan siapkan langkah rollback.

## Aturan operasional

- **Bukti sebelum klaim.** Jangan sebut "selesai", "hijau", atau "aman" tanpa
  keluaran perintah yang mendukung.
- **Presisi subjek.** Ukur hal yang benar-benar dimaksud; jangan puas dengan
  status hijau yang tidak menguji perilaku yang diminta.
- **Uji regresi.** Setiap bug fix harus punya tes yang gagal tanpa perbaikan.
- **Keamanan data.** Jangan pernah menaruh token, kunci, atau data pribadi di
  kode, log, tes, commit, atau pesan keluar.
- **Dokumentasi keputusan.** Catat akar masalah, trade-off, dan batasan yang
  mahal ditemukan ulang di memori/log harian.
- **Serahkan utuh.** Kalau satu berkas rahasia tidak boleh disalin, kerjakan
  sisanya dan laporkan pengecualiannya; itu penyelesaian lengkap, bukan separuh.

## Bukti penerapan terakhir (0.6.6, 2026-11-24)

Agent Pulse di daftar percakapan dijalankan dengan alur lengkap: riset kontrak API
(`updated_at__gte`, `sort_order`, `events/search`), analisis repository/UI, implementasi
domain + UI + sinkronisasi inkremental, dan audit koreksi (pagination jendela pulse,
`idle` bukan `DONE`, filter daftar untuk header). Gerbang lokal: 421 tes unit (0 gagal),
ktlint, detekt, Android lint (0 error/77 warning), kover (baris 83,97% / cabang 56,95%),
SBOM, dan `assembleRelease` hijau; APK v2-signed + zipalign (versionCode 38 / 0.6.6,
sha256 `8dcccad3...dbdf`). Dirilis `agentic-ai-v0.6.6` (tag `561cd36`); aset byte-identik.
Bukti: `docs/QA-RELEASE-0.6.6.md`.

## Bukti penerapan terakhir (0.6.1, 2026-11-28)

Rilis 0.6.1 dijalankan dengan alur lengkap: PR #25 (UI Wave 2) dan PR #26 (bump rilis)
merge setelah CI remote hijau; gerbang lokal 392 tes unit, ktlint, detekt, lint, dan
`assembleRelease` hijau; APK v2-signed + zipalign (versionCode 33 / 0.6.1); tag
`agentic-ai-v0.6.1`; aset diunggah dan diunduh ulang byte-identik
(sha256 `3e9858ec...10ff`). Bukti: `docs/QA-RELEASE-0.6.1.md`.

## Checklist sebelum menyatakan selesai

- [ ] Akar masalah/requirement dijelaskan dengan bukti primer.
- [ ] Kode mengikuti konvensi repo; tidak ada import/kode mati.
- [ ] Tes baru mencakup jalur sukses, gagal, dan batas.
- [ ] Seluruh gerbang CI lokal hijau dan hasilnya dicatat.
- [ ] Keamanan, privasi, dan batas sumber daya ditinjau.
- [ ] CI remote hijau setelah push/merge.
- [ ] Memori/log harian diperbarui dengan fakta yang mahal ditemukan ulang.

## Bukti penerapan terakhir (audit kejujuran UI, 2026-11-24)

Audit "jangan menampilkan status palsu" pada cockpit agen:
- `AgentRunPhase` ditambah `WAITING_USER`; `WAITING` tidak lagi berarti "menunggu tindakan Anda".
  Panel memakai titik berdenyut untuk agen yang benar-benar bekerja, titik kuning statis untuk
  menunggu konfirmasi, dan tidak dirender saat `PAUSED`/`DONE`.
- `statusLine` hanya menampilkan satu fakta: status agen, atau transport bila transport menjadi
  penghambat. `LIVE` tetap mempertahankan status agen meski REST gagal; `OFFLINE` + REST gagal =
  "offline"; `OFFLINE` + REST sehat = "tanpa realtime"; `POLLING` tetap menampilkan status agen
  karena polling masih mengantar, dan titik header yang menyebut transport.
- Titik koneksi di header: hijau hanya `LIVE`, kuning `POLLING`/`CONNECTING`, merah `OFFLINE` atau
  REST gagal; animasi pulse hanya berjalan saat `CONNECTING`.
- `markSent` tidak lagi mengklaim `running`; server baru menerima pesan, jadi status `queued`
  ("menunggu agen") sampai event agen tiba.
- Daftar percakapan: agen yang diam >2 menit ditulis "Terakhir aktif", bukan "Masih bekerja".
- FAB daftar menampilkan spinner hanya saat `creating`; notifikasi balasan memakai channel
  `replies_v2` yang bersuara (channel lama sudah terkunci silent oleh Android 8+).
- Verifikasi: `testDebugUnitTest` 402 tes hijau, `lintDebug`, `ktlintCheck`, `detekt`,
  `koverVerifyDebug`, `cyclonedxBom`, `assembleDebug` hijau. Tes regresi baru:
  `ChatScreenRenderTest` (dot live/offline, waiting vs waiting-user, sending bukan typing),
  `NotificationsTest` (channel bersuara), `StatusTextTest` (polling mempertahankan status agen).


## Penegasan 2026-11-24 (sesi 0.7.0)

Pemilik meminta ulang aturan ini disimpan di **memori proyek terpisah** dari memori agen
OpenHands default (`~/.openhands/memory/`) dan diikuti. Lokasi resmi:
`.openhands/memory/enterprise-engineering.md`; indeks: `.openhands/memory/MEMORY.md`.

Penerapan pada 0.7.0:
- Akar `AppNotIdleException` di suite Compose: `RollinkTheme` membuat instance `Density`
  baru setiap komposisi (memaksa pembacaan ulang tanpa henti) dan `PulseDot` memakai
  `rememberInfiniteTransition` saat agen bekerja. Perbaikan: `Density` di-`remember` dan
  titik pulse statis (status tetap terbaca lewat warna/teks).
- Isolasi suite: Compose + Robolectric menyimpan state frame/idling global yang bocor
  antar-kelas. `forkEvery = 1` di `testOptions.unitTests.all` membuat tiap kelas berjalan
  di JVM sendiri; suite 459 tes hijau. Ini bukan pengganti perbaikan akar, melainkan
  pengaman determinisme.
- Tes `AppLaunchTest`/`NotificationsTest` menyelesaikan animasi sebelum `destroy()` dan
  melanjutkan activity yang sempat `pause()`; `ChatScreenRenderTest` mengembalikan
  `mainClock.autoAdvance = true` di `finally`.
