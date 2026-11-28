# QA Rilis 0.6.5 — nada notifikasi sama dengan versi web

Tanggal: 2026-11-24
Versi: 0.6.5 / versionCode 37
Tag: `agentic-ai-v0.6.5`

## Tujuan

Notifikasi balasan memakai nada yang sama dengan klien web OpenHands, bukan nada
default perangkat.

## Sumber nada

- Berkas web: `src/assets/notification.mp3` di
  https://github.com/OpenHands/OpenHands
- Disalin ke: `app/src/main/res/raw/web_notification.mp3`
- Ukuran: 11.663 byte
- SHA-256: `c6d83b3e857d0ab2f6e5aafa2c4c3a6deb6295fe59035a8a975cd0e745e6869a`
- Lisensi: MIT, atribusi di `NOTICE`

## Perubahan

- Kanal balasan baru `replies_v3` dengan `setSound(android.resource://…/web_notification)`
  dan `AudioAttributes` usage `NOTIFICATION`.
- Kanal lama `replies` dan `replies_v2` dihapus saat `ensureChannels()` agar Setelan
  hanya menampilkan satu kanal balasan.
- Getar diaktifkan pada kanal balasan.
- Tes `NotificationsTest` menegaskan URI nada kanal dan kanal lama sudah tidak ada.

## Verifikasi

- `./scripts/verify.sh`: 411 tes, 0 gagal, 0 error.
- ktlint, detekt, Android lint (0 error / 65 warning), kover, SBOM, R8 release hijau.
- APK release: 1.966.381 byte
- SHA-256: `edbd538647cac4693601a7cb0b585342cb84bf126e966d65f016836dece09093`
- Package: `rollink.agenticai`, versionCode 37, versionName 0.6.5
- Tanda tangan: APK Signature Scheme v2 = true
- minSdk 26, targetSdk 35
- Aset nada di APK: `res/sr.mp3`, 11.663 byte, SHA-256 identik dengan sumber.
- Aset rilis diunduh ulang dari GitHub API: 1.966.381 byte, SHA-256 identik
  `edbd538647cac4693601a7cb0b585342cb84bf126e966d65f016836dece09093`.
- Release GitHub: `461688193`, aset `805188251`.
- CI remote `46164659786`: sukses.

## Batasan

- Belum diuji dengar di perangkat fisik. Emulator tidak tersedia di sesi ini.
- Volume nada mengikuti volume notifikasi sistem; klien web memakai volume 0,5.
- Jika pengguna menyetel kanal `replies_v3` ke Senyap atau mengaktifkan mode
  senyap/Do Not Disturb, Android tetap tidak memutar nada. Itu keputusan pengguna/sistem,
  bukan bug aplikasi.
