# QA rilis 0.7.0 (versionCode 40)

Status: **dirilis** — verifikasi lokal lulus 2026-11-24; tag `agentic-ai-v0.7.0`
(commit `bd9a7ed`) dan aset GitHub tersedia.

## Perubahan

- Onboarding sebelum login: penjelasan produk dan batas privasi sebelum token diminta.
- Agent Pulse fokus: filter status di daftar, header bermerek, dan lembar ringkasan
  yang bisa ditindaklanjuti.
- Aksesibilitas: skala font sistem dihormati, kontrol pulse berlabel, titik status
  tidak beranimasi tanpa henti.
- Perbaikan balapan navigasi: pemuatan riwayat yang terlambat tidak membuka ulang layar
  chat setelah pengguna menekan kembali.
- Stabilisasi suite Compose/Robolectric: `Density` di-`remember`, animasi pulse statis,
  dan `forkEvery = 1` untuk mengisolasi state frame global antar-kelas.

## Gerbang verifikasi lokal

Perintah: `./gradlew ktlintCheck detekt lintDebug koverXmlReportDebug koverVerifyDebug cyclonedxBom assembleDebug assembleRelease`
(log `/tmp/gates-070e.log`), 2026-11-24.

- Tes unit + Robolectric: **459 tes, 0 gagal, 0 error, 0 dilewati** (51 berkas hasil).
- ktlint + detekt (baseline): **hijau**.
- Android lint debug: **0 error, 82 warning** (fatal on error).
- Kover debug: **baris 6.633/7.918 = 83,77%**; cabang 3.118/5.439 = 57,33%;
  `koverVerifyDebug` hijau (ambang baris 75%).
- SBOM CycloneDX: **hijau**.
- Build debug + release: **hijau**; R8 release hijau.
- APK release: `app/build/outputs/apk/release/app-release.apk`, **2.038.137 byte (1,94 MiB)**.
- SHA-256 APK: `bef1eb36ff4d4fd2b5fb146bfb694f0c33a95fe390d71ce79034f55131aeecd9`.
- `apksigner verify`: **Verifies**, v2 = true (v1/v3/v3.1/v4 false).
- `zipalign -c 4`: **exit 0**.

## Bukti regresi

Tes `ConversationRepositoryTest > opening a conversation keeps it read after returning to the list`
gagal (timeout `list visible`, state tetap `CHAT`) sebelum pagar `screenRequest`; lulus setelah
perbaikan. Uji yang sama juga menegaskan status baca tetap tersimpan.

## Setelah unggahan

- Commit build: `4b15b47`; tag `agentic-ai-v0.7.0` menunjuk commit dokumentasi `bd9a7ed`.
- Ukuran + SHA-256 aset: 2.038.137 byte,
  `bef1eb36ff4d4fd2b5fb146bfb694f0c33a95fe390d71ce79034f55131aeecd9`.
- Verifikasi unduhan byte-identik (`cmp`): **identik**.
- URL aset: `https://github.com/rollinkxx/Openhands-AI/releases/download/agentic-ai-v0.7.0/agentic-ai-0.7.0.apk`
