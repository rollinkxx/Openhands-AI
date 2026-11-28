# QA Rilis 0.6.1

- **Tanggal:** 2026-11-28
- **Branch:** `release/0.6.1`
- **APK:** `app/build/outputs/apk/release/app-release.apk`
- **Ukuran:** 1.970.317 byte (1,88 MiB)
- **SHA-256:** `3e9858ecee0a0d2ebb8ea4dd9732a9eef5409d612b515c934f1f4adc545210ff`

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
| versionCode / versionName | **33 / 0.6.1** |
| minSdk / targetSdk / compileSdk | **26 / 35 / 35** |
| Baseline profile | `assets/dexopt/baseline.prof` ada |
| R8 / resource shrink | aktif (`assembleRelease` sukses) |

## 2) Gerbang kualitas

| Gerbang | Hasil |
|---|---|
| `testDebugUnitTest` | **392 tes, 0 gagal, 0 error, 0 skipped** |
| `ktlintCheck` | lulus |
| `detekt` | lulus |
| `lintDebug` | lulus (tanpa error) |
| `assembleRelease` | lulus, APK ter-sign |

## 3) Cakupan perubahan 0.6.1

- Setelan privasi, tema, skala teks, endpoint, dan cache.
- Tata letak dua panel untuk tablet/foldable.
- Pin/arsip dengan geser dan filter.
- Panel progres agen, unggahan, kuota, dan outbox.
- Hapus pesan lokal yang belum terkirim.
- Label aksesibilitas dan tanggal terlokalisasi.

## 4) Batasan

- Belum diuji di perangkat fisik; emulator API 34 tersedia tetapi tidak dijalankan pada
  putaran ini.
- APK rilis memakai keystore lokal; jangan commit `keystore.properties` atau berkas JKS.
