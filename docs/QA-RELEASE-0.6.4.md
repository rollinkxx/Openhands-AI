# QA rilis 0.6.4 (versionCode 36)

Tanggal: 2026-11-24
Verdict: **GO untuk pengujian perangkat** — semua gerbang lokal hijau; belum ada bukti
dari perangkat fisik.

## Masalah yang dilaporkan

Pesan final agen sudah masuk ke percakapan, tetapi tidak ada notifikasi saat aplikasi
ditinggalkan.

## Akar masalah

1. `ChatService` (pemegang WebSocket latar) hanya dimulai dari `onActivityStopped`.
   Android 12+ menolak `startForegroundService` dari keadaan background, sehingga
   layanan tidak pernah hidup dan `agentReplies` tidak punya kolektor.
2. `isForeground` dihitung dari `onActivityStarted`/`onActivityStopped`. Layar mati
   atau aktivitas yang tertutup bisa berhenti di `onPause` tanpa `onStop`, sehingga
   aplikasi masih dianggap foreground dan notifikasi balasan dibatalkan.

## Perbaikan

- Layanan dimulai dari `onPause` (masih foreground), bukan `onStop`.
- `isForeground` dihitung dari `onResume`/`onPause`.
- Bila start dari `onPause` tetap ditolak, layanan dipertahankan dari `onResume`
  sebagai fallback dan pengguna diberi banner.
- Penolakan izin `POST_NOTIFICATIONS` menampilkan banner; status izin dan kanal
  balasan terlihat di Pengaturan → Tentang.

## Bukti lokal

| Gerbang | Perintah | Hasil |
|---|---|---|
| Unit + Robolectric | `./gradlew testDebugUnitTest` | **411 tes, 0 gagal, 0 error, 0 skipped** |
| Gaya | `./gradlew ktlintCheck` | lulus |
| Analisis statis | `./gradlew detekt` | lulus |
| Android lint | `./gradlew lintDebug` | lulus |
| R8 release | `./gradlew assembleRelease` | lulus |
| Debug build | `./gradlew assembleDebug` | lulus |

Tes regresi yang menutup bug:

- `AppLaunchTest > a paused activity is not foreground even before it stops`
- `BackgroundServiceTest > pausing the app starts the socket service while still foreground`
- `BackgroundServiceTest > pausing does not start the service when background is disabled`
- `BackgroundServiceTest > nothing is started in the background while signed out`

## Artefak

- APK: `dist/agentic-ai-0.6.4.apk`
- Ukuran: 1.954.449 byte
- SHA-256: `9fa30a00d0aabc9f67b21a34e92a07a369c89b7af677219833aa5bc52ceb1e9f`
- Package: `rollink.agenticai`, versionCode 36, versionName 0.6.4
- Tanda tangan: APK Signature Scheme v2 = true
- minSdk 26, targetSdk 35
- Aset rilis diunduh ulang dari GitHub API: 1.954.449 byte, SHA-256 identik
  `9fa30a00d0aabc9f67b21a34e92a07a369c89b7af677219833aa5bc52ceb1e9f`

## Batasan

- Belum diuji di perangkat fisik. Perilaku `startForegroundService` dari `onPause`
  berbeda antar pabrikan; fallback `onResume` menutup kasus penolakan, tetapi
  memunculkan notifikasi layanan tetap selama aplikasi terbuka.
- Bila izin notifikasi ditolak, tidak ada notifikasi sampai pengguna mengaktifkannya
  di Setelan.
