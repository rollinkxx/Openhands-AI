# QA Rilis 0.6.2

- **Tanggal:** 2026-11-28
- **Branch:** `release/0.6.2`
- **APK:** `app/build/outputs/apk/release/app-release.apk`
- **Ukuran:** 1.953.341 byte (1,86 MiB)
- **SHA-256:** `6a9da9940cc0699a8c33347c02940b6d884a4576af7e27dad2832ff8dccc83e0`

## Verdict: **GO** (lokal)

Gerbang lokal hijau dan APK rilis ter-sign v2, zipalign, serta memuat metadata versi yang
benar. CI remote diverifikasi lewat PR rilis sebelum merge dan tag.

## 1) APK

| Pemeriksaan | Hasil |
|---|---|
| `apksigner verify` | **lulus** |
| Sertifikat | `CN=Rollink Chat, O=Personal, C=ID` |
| Sertifikat SHA-256 | `ccd5397b7e6e8cfb283ee433c15446729b80161a5c2e27f6c8fc063e1c7cad4a` |
| `zipalign -c -v 4` | `Verification succesful` |
| `aapt dump badging` package | `rollink.agenticai` |
| versionCode / versionName | **34 / 0.6.2** |
| minSdk / targetSdk / compileSdk | **26 / 35 / 35** |
| Baseline profile | `assets/dexopt/baseline.prof` ada |
| R8 / resource shrink | aktif (`assembleRelease` sukses) |

## 2) Gerbang kualitas

| Gerbang | Hasil |
|---|---|
| `testDebugUnitTest` | **395 tes, 0 gagal, 0 error, 0 skipped** |
| `ktlintCheck` | lulus |
| `detekt` | lulus |
| `lintDebug` | lulus (0 error, 68 warning) |
| `assembleRelease` | lulus, APK ter-sign |

## 3) Cakupan perubahan 0.6.2

- `ObservationEvent` hanya memetakan image part eksplisit; teks tool tidak masuk transkrip.
- Markdown/HTML image di dalam log terminal diabaikan.
- Swipe pin/arsip dihapus; tekan lama membuka action sheet.
- Haptic feedback dan custom action TalkBack untuk pin/arsip.
- Tes regresi: 3 kasus `EventMapper`, 1 kasus UI daftar.

## 4) Batasan

- Belum diuji di perangkat fisik; emulator API 34 berisi APK rilis 0.5.6 dengan tanda tangan
  berbeda, sehingga APK debug tidak bisa dipasang tanpa menghapus data.
- APK rilis memakai keystore lokal; jangan commit `keystore.properties` atau berkas JKS.
