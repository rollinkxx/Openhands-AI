# QA Rilis 0.6.3

- **Tanggal:** 2026-11-24
- **Branch:** `main`
- **APK:** `app/build/outputs/apk/release/app-release.apk`
- **Ukuran:** 1.954.113 byte (1,86 MiB)
- **SHA-256:** `0bceb3acb377ba717e21abf50926bf067e9647c30fb09a90d0f35dbcdf309391`

## Verdict: **GO** (lokal)

Gerbang lokal hijau, APK rilis ter-sign v2, zipalign, dan metadata versi benar. CI remote
`46155036749` sukses pada commit rilis `71a812a`; tag `agentic-ai-v0.6.3` dan release
`https://github.com/rollinkxx/Openhands-AI/releases/tag/agentic-ai-v0.6.3` dibuat setelahnya.
Aset diunduh ulang dan byte-identik dengan APK lokal.

## 1) APK

| Pemeriksaan | Hasil |
|---|---|
| `apksigner verify` | **lulus** (v2) |
| `zipalign -c 4` | **lulus** |
| `aapt dump badging` package | `rollink.agenticai` |
| versionCode / versionName | **35 / 0.6.3** |
| minSdk / targetSdk / compileSdk | **26 / 35 / 35** |
| R8 / resource shrink | aktif (`assembleRelease` sukses) |

## 2) Gerbang kualitas

| Gerbang | Hasil |
|---|---|
| `testDebugUnitTest` | **408 tes, 0 gagal, 0 error, 0 skipped** |
| `ktlintCheck` | lulus |
| `detekt` | lulus |
| `lintDebug` | lulus (0 error, 65 warning) |
| `koverVerifyDebug` | lulus; baris 5.568/6.673 (83,4%), cabang 2.564/4.553 (56,3%) |
| `cyclonedxBom` | lulus |
| `assembleDebug` / `assembleRelease` | lulus |
| `scripts/check-secrets.sh` | `secret gate: clean` |

## 3) Cakupan perubahan 0.6.3

- **Status header jujur.** `AgentRun.statusForPhase` menulis status yang cocok setiap kali
  fase berubah; event tool setelah `execution_status=error` tidak lagi meninggalkan header
  "ada masalah". Tes regresi mereplay `error → tool` dan gagal tanpa patch.
- **Riwayat tidak macet.** `EventStore.count()` mengabaikan salinan optimistis yang sudah
  di-echo; `loadOlderMessages` berhenti bila tidak ada pesan baru.
- **Sinkronisasi.** `SyncWorker` memakai `syncResult` yang bisa diuji; kegagalan sementara
  menjadi `Result.retry()`. Resume berhenti polling setelah pindah percakapan.
- **Keamanan.** `PendingIntent` notifikasi memakai data URI unik per percakapan; gerbang
  rahasia deterministik masuk CI.
- **Performa.** `EchoRules.staleLocalCopies` memakai indeks teks, bukan pemindaian kuadratik.
- **CI.** `assembleRelease` ikut dijalankan agar kegagalan R8 tidak lolos ke tag.

## 4) Batasan

- Belum diuji di perangkat fisik; semua bukti berasal dari unit/Robolectric dan build lokal.
- APK rilis memakai keystore lokal; `keystore.properties` dan JKS tidak boleh di-commit.
- Tidak ada scanner CVE berbasis database di CI; hanya SBOM dan gerbang rahasia.
- Macrobenchmark startup/scroll belum ada; angka performa runtime belum diukur.
