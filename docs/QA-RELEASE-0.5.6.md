# QA Rilis 0.5.6 — Verifikasi Independen (T4)

- **Tanggal:** 2026-11-27
- **Branch:** `team/T4/qa-056` (worktree bersih, `main` = `e4cb2d9`)
- **APK final:** `/workspace/project/rollink-chat/app-release.apk` (1.861.929 byte)
- **SHA-256 APK:** `e0ca49cd8e5c68831b894663ba03a7cd372436c36bf1596f5679be8802e2117a`
- **Sifat:** hanya baca/verifikasi — tidak ada perubahan kode.

## Verdict: **GO**

Semua kriteria rilis wajib terpenuhi: APK ter-sign v2 & zipalign dengan sertifikat yang cocok
keystore, `badging` benar (versionCode 30 / 0.5.6 / minSdk 26 / targetSdk 35), baseline profile
ada, tidak ada artefak debug/test di APK, manifest minimal & aman, tidak ada rahasia terlacak,
dan **294 unit test lulus (0 gagal)** pada eksekusi independen. Temuan minor (di bawah) tidak
menghalangi rilis.

---

## 1) APK

| Pemeriksaan | Hasil |
|---|---|
| SHA-256 | `e0ca49cd…e2117a` — **cocok** dengan nilai yang diminta |
| Ukuran | 1.861.929 byte |
| `apksigner` v1 (JAR) | false (wajar; minSdk 26, tidak wajib) |
| `apksigner` v2 | **true** ✅ |
| `apksigner` v3 / v3.1 / v4 | false / false / false |
| Jumlah signer | 1 |
| Sertifikat DN | `CN=Rollink Chat, O=Personal, C=ID` |
| Sertifikat SHA-256 | `ccd5397b7e6e8cfb283ee433c15446729b80161a5c2e27f6c8fc063e1c7cad4a` |
| Kunci | RSA 4096-bit; valid 2026-11-25 → 2054-04-12 |
| Cocok keystore | **Ya** — `keystore/rollink-release.jks`, alias `rollink`, SHA-256 `CC:D5:39:7B:…:AD:4A` identik |
| `zipalign -c -v 4` | `Verification succesful` ✅ |
| `aapt2 badging` package | `rollink.agenticai` ✅ |
| versionCode | **30** ✅ |
| versionName | **0.5.6** ✅ |
| minSdk / targetSdk / compileSdk | **26 / 35 / 35** ✅ |
| `assets/dexopt/baseline.prof` | **ada** (+ `baseline.profm`) ✅ |
| `debuggable` / `testOnly` | tidak ada (default rilis) ✅ |
| `extractNativeLibs` | `false` |
| Artefak debug/test di APK | **tidak ada** (tidak ada `*.kt`/`*.java`/`mapping`/`test`/`mock`/`sample`) ✅ |
| DEX / native | 1× `classes.dex`; native hanya `libandroidx.graphics.path.so` (4 ABI) |

## 2) Manifest (gabungan, dari APK)

**Permission (final, ter-merge):**
`INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`,
`FOREGROUND_SERVICE_SPECIAL_USE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`,
`rollink.agenticai.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (otomatis dari AndroidX).

- Manifest sumber hanya mendeklarasikan: INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS,
  FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE.
- `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, dan `RECEIVE_BOOT_COMPLETED` **diinjeksi
  `androidx.work:2.10.0`** (WorkManager `SyncWorker` untuk sinkronisasi latar) — sah dan
  sesuai fitur. Tidak ada permission berbahaya di luar kebutuhan.

**Atribut keamanan:**

| Atribut | Nilai |
|---|---|
| `allowBackup` | **false** ✅ |
| `fullBackupContent` | `false` |
| `dataExtractionRules` | mengecualikan `sharedpref` (`.`) dan `files/chat` dari cloud-backup & device-transfer ✅ |
| `usesCleartextTraffic` | **false** ✅ |
| `networkSecurityConfig` | **tidak ada file NSC khusus** — cleartext diblokir global via `usesCleartextTraffic=false` (lihat temuan minor #1) |

**Komponen exported:**

| Komponen | exported | Catatan |
|---|---|---|
| `dev.rollink.chat.MainActivity` | **true** | Launcher (MAIN/LAUNCHER) + `SEND text/plain` — memang perlu ✅ |
| `dev.rollink.chat.service.ChatService` | **false** | `foregroundServiceType=specialUse` + properti subtype ✅ |
| `androidx.work...SystemJobService` | true | dilindungi `BIND_JOB_SERVICE` (signature) — dari library ✅ |
| `androidx.work...DiagnosticsReceiver` | true | dilindungi `android.permission.DUMP` — dari library ✅ |
| `androidx.profileinstaller.ProfileInstallReceiver` | true | dilindungi `android.permission.DUMP` — dari library ✅ |
| Sisa service/receiver/provider AndroidX | false | InitializationProvider, Room, WorkManager lain — semuanya `exported=false` ✅ |

Tidak ada komponen aplikasi yang diekspor tanpa alasan; ekspor dari library dilindungi izin
signature/`DUMP`.

## 3) Keamanan

| Pemeriksaan | Hasil |
|---|---|
| `git ls-files` untuk `keystore`/`.jks`/`.keystore`/`secret`/`.env`/`token` | tidak ada berkas rahasia terlacak ✅ (hanya kode `TokenStore.kt`, `TokenFormat.kt`, tesnya) |
| `keystore.properties` / `keystore/` terlacak? | **Tidak** ✅ — dikecualikan `.gitignore` (`keystore/`, `keystore.properties`) |
| Pernah masuk riwayat git? | **Tidak** (`git log --diff-filter=A` kosong) ✅ |
| `.gitignore` | mencakup `keystore/`, `keystore.properties`, `dist/*.apk`, `local.properties` ✅ |
| URL di `app/src/main` | hanya **HTTPS** (`https://app.all-hands.dev/`) ✅ |
| URL non-HTTPS | hanya di tes (`LinkifierTest`, host `b.test`) — bukan kode produksi ✅ |
| Log kredensial | tidak ada; `Logx` hanya aktif `if (BuildConfig.DEBUG)`; tidak ada `Log.*` berisi token/secret ✅ |
| Secret hardcoded | tidak ditemukan ✅ |
| `SECURITY.md` | mendokumentasikan kontrol (AES-GCM 256 + Android Keystore, tanpa cleartext, `agentPost` menolak non-HTTPS) ✅ |

## 4) Tes

- `@Test` di `app/src/test` = **294** (persis sesuai target) ✅
- `@Test` di `app/src/androidTest` = 11 (total 305 di seluruh repo)
- **Eksekusi independen** `./gradlew :app:testDebugUnitTest --offline` di worktree ini:
  **32 suite, 294 tes, 0 gagal, 0 error, 0 skipped** (hasil XML segar 11:57). Exit 0. ✅
- Hasil gate sebelumnya (main project, 11:43, tepat sebelum commit `e4cb2d9`): identik
  294/0/0/0.
- Klaim gate di README/BACKLOG (lint 0 error / 56 warning, kover baris 82,56% / cabang 52,35%,
  ktlint+detekt+kover hijau) **tidak dijalankan ulang** dalam audit ini; dicatat sebagai klaim
  terdokumentasi.

## 5) Konsistensi README / BACKLOG dengan kode

| Klaim | Verifikasi |
|---|---|
| versi 0.5.6 / versionCode 30 | `app/build.gradle.kts` = 30 / "0.5.6" ✅ |
| SHA-256 0.5.6 | cocok dengan APK ✅ |
| 294 tes unit | cocok ✅ |
| B-4 buffer soket 256 frame | `ConversationRepository.INBOUND_CAPACITY = 256` ✅ |
| B-9 429 `Retry-After` + ETag `If-None-Match` | ada di `ApiClient.kt` ✅ |
| OPEN-11 validasi id intent | `ConversationAccess.resolve(...)` dipakai `MainActivity` ✅ |
| OPEN-01/03 seal kursor + backoff 1 dtk | ada (diklaim T3; tidak diuji ulang di sini) |
| Pemisah tanggal satu per hari | `dayLabel()` + `ChatEntry.Day` di `ChatScreen.kt` ✅ |
| Batasan (OPEN-08/OPEN-10, `SyncWorker` belum ber-tes, belum uji perangkat fisik) | konsisten dengan `docs/BACKLOG.md` ✅ |

`docs/BACKLOG.md` ("Selesai di 0.5.6": OPEN-01/03/04/09/11; sisa OPEN-08/OPEN-10) konsisten
dengan README dan kode.

---

## Temuan minor (non-blocking)

1. **Tidak ada `network_security_config.xml` eksplisit.** Cleartext sudah diblokir global lewat
   `usesCleartextTraffic=false`, jadi tujuannya tercapai. Saran (bukan syarat rilis): tambahkan
   NSC eksplisit (`cleartextTrafficPermitted=false` + pin opsional) untuk pertahanan berlapis.
2. **Klaim README "semua teks UI ada di strings.xml" sedikit berlebih.** Label hari
   `"HARI INI"`/`"KEMARIN"` dihasilkan dari `dayLabel()` di `ChatScreen.kt` (bukan resource);
   `HardcodedStringTest` tidak menangkapnya karena hanya memindai literal
   `text/label/title/contentDescription = "..."`. Murni catatan dokumentasi, bukan bug
   fungsional/keamanan.

## Catatan

- APK ditandatangani **v2 saja**; ini benar untuk `minSdk 26` (v1 tidak diperlukan).
- Sertifikat berlaku hingga 2054-04-12; RSA 4096.
- Tidak ada push/merge/tag yang dilakukan; hanya dokumen ini yang di-commit.
