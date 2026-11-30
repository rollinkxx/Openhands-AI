# Project memory (rollink-chat)

## MANDAT (permanen)
- **Aturan eksekusi enterprise** (permintaan pemilik 2026-11-24, ditegaskan ulang): jalankan
  proyek dengan *End-to-End Enterprise-Grade Software Engineering* (riset, analisis, arsitektur,
  implementasi produksi, keamanan, tes, performa, CI/CD, audit infra/DB, deploy+monitoring).
  Jangan berhenti di prototipe. Teks asli verbatim + checklist:
  `.openhands/memory/enterprise-engineering.md` — memori proyek, terpisah dari memori agen
  default (`~/.openhands/memory/`).
- **Aturan tim subagent** (permintaan pemilik 2026-11-27): agen utama = kepala tim.
  Roster tetap T1–T7 berdasarkan tugas, worktree/branch terisolasi, subagent tidak merge.
  Teks lengkap: `subagent-team.md`.
- **Tautan download hanya GitHub Releases** (keputusan pemilik 2026-11-26). Jangan pakai
  mirror `work-1`/`work-2` untuk APK. Repo privat, jadi tautan meminta login.
- **2026-11-26: hardening 6 butir selesai** (`chore/production-hardening`, PR #1, CI hijau,
  161 unit test + 11 tes instrumentasi di emulator API 34). Rincian dan jebakan teknis
  (format baseline-prof, aapt memangkas spasi, stringResource di lambda, emulator TCG)
  ada di `2026-11-26.md`.
## Status terkini (2026-11-24)
- **0.6.7 / versionCode 39: audit Agent Pulse F1–F11, dirilis `agentic-ai-v0.6.7` (tag `922bf30`,
  PR #31 merge `72d472e`).** F10 ditunda ke 0.6.8. APK 2.001.309 B, sha256
  `28268f44...7fdbbe`; aset diunduh ulang byte-identik. Gate: 437 tes, lint 0 error/76 warning,
  kover baris 84,31%/cabang 56,50%. Bukti `docs/QA-RELEASE-0.6.7.md`.
- **Bug pulse ditemukan saat stabilisasi tes:** wake foreground bisa hilang bila `listMutex`
  sedang dipegang sync daftar; dulu `if (!synced) delay(100)` lalu tetap menunggu interval 30 dtk.
  Perbaikan: `continue` setelah delay agar retry sampai lock bebas. Jangan kembalikan ke
  `withTimeoutOrNull` tanpa `continue`.
- **0.6.6 / versionCode 38: Agent Pulse, dirilis sebagai `agentic-ai-v0.6.6` (tag `561cd36`).**
  Daftar percakapan menampilkan ring status (bekerja/menunggu/perlu Anda/jeda/galat),
  badge, header ringkasan, bagian **Perlu Anda**, dan titik belum dibaca. Sandbox `paused`
  menang atas status eksekusi lama; `idle` bukan `DONE`. Sinkronisasi inkremental memakai
  `updated_at__gte` + `UPDATED_AT_DESC`, membaca semua halaman (maks 20), lalu hanya
  meminta pesan terbaru untuk baris yang `updated_at`-nya bergerak (maks 12 paralel).
  Gate: 421 tes, 0 gagal; ktlint/detekt/lint (0 error/77 warning)/kover (baris 83,97%,
  cabang 56,95%)/SBOM/R8 hijau. APK 1.984.261 B, sha256
  `8dcccad3fdfaea81e5b0d14b4fa7c22b971b07d725ab9b48bf887b79dd26dbdf`, v2-signed +
  zipalign. Bukti: `docs/QA-RELEASE-0.6.6.md`.
- **0.6.5 / versionCode 37 dirilis**: tag `agentic-ai-v0.6.5` di `d639ab8`, release
  `https://github.com/rollinkxx/Openhands-AI/releases/tag/agentic-ai-v0.6.5`.
  APK 1.966.381 B, sha256 `edbd538647cac4693601a7cb0b585342cb84bf126e966d65f016836dece09093`,
  v2-signed + zipalign; aset diunduh ulang byte-identik. Isi: nada notifikasi balasan
  sama dengan klien web OpenHands. `notification.mp3` (11.663 B, sha256 `c6d83b3e…`)
  dari `OpenHands/OpenHands:src/assets/notification.mp3` dibundel sebagai
  `res/raw/web_notification.mp3`; kanal `replies_v3` memakai URI
  `android.resource://…/web_notification` + `AudioAttributes` notifikasi; kanal lama
  `replies`/`replies_v2` dihapus. Atribusi MIT di `NOTICE`. 411 tes hijau.
  Bukti: `docs/QA-RELEASE-0.6.5.md`.
- **0.6.4 / versionCode 36 dirilis**: tag `agentic-ai-v0.6.4` di `14cbaf3`, release
  `https://github.com/rollinkxx/Openhands-AI/releases/tag/agentic-ai-v0.6.4`.
  APK 1.954.449 B, sha256 `9fa30a00d0aabc9f67b21a34e92a07a369c89b7af677219833aa5bc52ceb1e9f`,
  v2-signed; aset byte-identik. CI remote `46159831857` sukses. Gate 411 tes,
  ktlint/detekt/lint/R8 hijau. Isi: notifikasi balasan saat aplikasi di latar.
  **Akar**: `ChatService` hanya start dari `onStop` (ditolak Android 12+), dan
  `isForeground` memakai `onStart`/`onStop` sehingga `onPause` (layar mati) masih
  dianggap foreground. **Fix**: start dari `onPause`, foreground dari
  `onResume`/`onPause`, fallback `keepServiceRunning` bila start ditolak, banner izin
  notifikasi. Bukti: `docs/QA-RELEASE-0.6.4.md`.
- **0.6.3 / versionCode 35 dirilis**: tag `agentic-ai-v0.6.3` di `71a812a`, release
  `https://github.com/rollinkxx/Openhands-AI/releases/tag/agentic-ai-v0.6.3`.
  APK 1.954.113 B, sha256 `0bceb3acb377ba717e21abf50926bf067e9647c30fb09a90d0f35dbcdf309391`,
  v2 + zipalign; aset diunduh ulang byte-identik. CI remote `46155036749` sukses.
  Gate 408 tes, ktlint/detekt/lint/kover/SBOM/R8 hijau; kover baris 83,4% / cabang 56,3%.
  Isi: OPEN-08/10/12, header "ada masalah" (status lama dibersihkan event tool),
  PendingIntent unik, secret gate, echo O(n), `assembleRelease` di CI.
  Bukti: `docs/QA-RELEASE-0.6.3.md`. `scripts/verify.sh` kini 6 gerbang (tes, style,
  lint, kover+SBOM, build, artefak).
- **Akar "ada masalah"**: `updateAgentProgress` hanya menulis `executionStatus` untuk
  `RUNNING`; status `error` lama bertahan saat event tool berikutnya. Perbaikan: setiap
  fase menulis `AgentRun.statusForPhase(phase)`. Tes regresi mereplay `error → tool` dan
  gagal tanpa baris itu.
- **0.6.2 / versionCode 34 dirilis**: tag `agentic-ai-v0.6.2` di `2faf617`, release
  `https://github.com/rollinkxx/Openhands-AI/releases/tag/agentic-ai-v0.6.2`.
  APK 1.953.341 B, sha256 `6a9da9940cc0699a8c33347c02940b6d884a4576af7e27dad2832ff8dccc83e0`,
  v2 + zipalign; aset diunduh ulang byte-identik. PR #28 (transkrip bersih + long-press)
  dan PR #29 (bump rilis). Gate 395 tes, ktlint/detekt/lint/R8 hijau.
- **PR #28 merged (`b6a7a52`)**: output tool tidak lagi jadi bubble chat. `ObservationEvent`
  hanya memetakan image part eksplisit (`type:image`); Markdown/HTML image di dalam log
  (mis. badge Dependabot di body `gh pr view`) diabaikan. Pin/arsip tidak lagi lewat swipe:
  tekan lama membuka action sheet, plus custom action TalkBack; haptic feedback. 395 tes,
  ktlint/detekt hijau, CI `Unit tests, lint, debug APK` sukses. Akar bug: `imageUrls()`
  mendeteksi badge di teks observation, sehingga seluruh log terminal dipetakan sebagai
  `Message`.
- **Quirk:** `gh` CLI bisa 401 (kredensial expired) walau `GITHUB_TOKEN` masih valid; pakai
  `curl -H "Authorization: Bearer $GITHUB_TOKEN"` ke REST API untuk cek PR/CI.
- **Quirk:** emulator `audit34` masih berisi APK rilis 0.5.6 bertanda tangan rilis; pasang
  APK debug gagal `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. Perlu `adb uninstall` (menghapus data)
  atau build release bertanda tangan yang sama.
- **0.6.1 / versionCode 33 dirilis**: tag `agentic-ai-v0.6.1` di `9f47d27`, release
  `https://github.com/rollinkxx/Openhands-AI/releases/tag/agentic-ai-v0.6.1`.
  APK 1.970.317 B, sha256 `3e9858ecee0a0d2ebb8ea4dd9732a9eef5409d612b515c934f1f4adc545210ff`,
  v2 + zipalign; aset diunduh ulang byte-identik. PR #25 (UI Wave 2) + PR #26 (bump rilis),
  CI remote hijau. Gate 392 tes, ktlint/detekt/lint/R8 hijau. Bukti: `docs/QA-RELEASE-0.6.1.md`.
  Fitur: setelan privasi/tema/skala teks/cache, layout dua panel >=840dp, pin/arsip geser,
  panel progres agen/unggah/kuota/outbox, hapus pesan lokal, label a11y + tanggal terlokalisasi.
- **0.6.0 / versionCode 32 dirilis**: tag `agentic-ai-v0.6.0` di `5bd71d4`, release
  `https://github.com/rollinkxx/Openhands-AI/releases/tag/agentic-ai-v0.6.0`.
  APK 1.914.649 B, sha256 `7251f83634969a6295d88cb0f18cf778bf5e43d834ca15da48ed0bb1ceacd276`,
  v2 + zipalign; aset diunduh ulang byte-identik. PR #17, CI `46051408053` hijau.
  Fitur: PATCH judul, Markdown + blok kode, pencarian daftar/pesan, FAB pesan baru,
  refresh senyap, kompresi gambar, kutip/bagikan, hapus semua, logo header, versi di setelan.
  Gate 326 tes, ktlint/detekt/lint/kover/R8 hijau. Kandidat 0.7.0-nya selesai di 0.6.1.
- **0.5.6 / versionCode 30 dirilis**: tag `agentic-ai-v0.5.6` di `f451f26`, release
  `https://github.com/rollinkxx/Openhands-AI/releases/tag/agentic-ai-v0.5.6`.
  APK 1.861.929 B, sha256 `ddc822a4e8e94aa3669a125b16376f6c347d3459f65d6f0d8e0be996b248d8f5`,
  v2 + zipalign + baseline.prof; aset diunduh ulang byte-identik. `main` terakhir `af5b033`.
- **0.5.7 / versionCode 31 dirilis**: tag `agentic-ai-v0.5.7` di `69fd2c1`, release
  `https://github.com/rollinkxx/Openhands-AI/releases/tag/agentic-ai-v0.5.7`.
  APK 1.862.685 B, sha256 `7e6b63ab83d5cf3808fa6b8e8ef3badcf3149823886d29a2798a33390b4b262d`,
  v2 + zipalign + baseline.prof; aset diunduh ulang byte-identik. `main` terakhir: lihat `git log`.
  Perbaikan: sanitasi HTML/XML + ekstraksi `<img>`; balasan agen dari string/root content;
  chip penalaran + bottom sheet; caret streaming dihapus; flicker scroll; tombol Gambar
  langsung ke photo picker. Gate 322 tes 0 gagal, kover 82,57/52,35, lint 0/56; CI
  `46024376686` sukses pada `7fecb6a`; CI final `46027311403` sukses pada `a77a549`. Dua workstream sementara (content, chat-ui) sudah
  selesai dan tidak menjadi roster baru.
- **Roster resmi tetap T1–T7** (lihat `subagent-team.md`). Tidak ada agen A–M dan tidak ada
  `DETAIL.md` di proyek ini; penyebutan lama berasal dari arsip proyek lain yang sudah dihapus.
- **Arsip basi dihapus** 2026-11-27: `/workspace/project/.archive` (termasuk memori
  `indodax-quant` dan tar.gz) tidak ada lagi. Jangan membuat ulang arsip memori lintas proyek.
- **Aturan enterprise** disimpan di `.openhands/memory/enterprise-engineering.md` (satu file;
  duplikat `ENTERPRISE-ENGINEERING.md` dihapus).

## Status 0.5.5 (2026-11-27, sejarah)
- **0.5.5 / versionCode 29 dirilis**: perbaikan force close `unexpected host` dari 0.5.4.
  Akar masalah: OkHttp async `Address` menolak host yang lolos `HttpUrl.Builder` lalu melempar
  ulang di dispatcher thread. Perbaikan: validasi URL gambar/WebSocket + placeholder +
  `HttpDispatchers.logging` di Coil & ApiClient. PR #16 merge (`acd6369`), tag
  `agentic-ai-v0.5.5`, release
  `https://github.com/rollinkxx/Openhands-AI/releases/tag/agentic-ai-v0.5.5`.
- **Gate**: 242 unit test (0 gagal), lint 0 error/56 warning, kover baris 82,57% / cabang 52,35%,
  ktlint/detekt/kover/SBOM/assembleDebug hijau. CI PR `45963766070`; CI main `45964698260`.
  APK 1.861.717 B, sha256 `7d36c1246f6c6436eb55766e11979babe87286042770172773846ed2ac716756`.
- **Tautan rilis privat**: URL `releases/download/...` mengembalikan 404 tanpa sesi GitHub;
  verifikasi aset lewat API `releases/assets/{id}` dengan header octet-stream.

## Gelombang tim 1 (2026-11-27, pasca-0.5.5)
- Tiga tim paralel dengan worktree/branch terpisah: T3 `c28e8bf` (OPEN-01/03 kursor+backoff),
  T5 `86afdad` (OPEN-11 validasi intent), T6 `11023a8`+`7875549` (dokumen 0.5.5).
- Merge lokal berurutan `6a9f4a4`, `2039c83`, `5b5c79c`; **belum di-push**. Konflik hanya di
  `ConversationRepositoryTest.kt`, diselesaikan kepala tim.
- Gerbang main: **252 unit test 0 gagal**, kover LINE 82,57% / BRANCH 52,35%, lint 0 error/56
  warning, ktlint+detekt+kover+SBOM hijau. Perbaikan ini **belum ada di APK 0.5.5**.
- Catatan tim: `.openhands/memory/teams/T3.md`, `T5.md`, `T6.md`.

## Status sebelumnya (2026-11-27, rilis 0.5.4)
- **0.5.4 / versionCode 28 dirilis**: PR #15 squash-merged (`ef53e3e`), tag
  `agentic-ai-v0.5.4`, release
  `https://github.com/rollinkxx/Openhands-AI/releases/tag/agentic-ai-v0.5.4`.
  Perubahan: kartu `task_tracker`, Thinking + jawaban dari event yang sama, daftar percakapan
  membaca semua halaman server dan hanya memangkas baris `serverSeen`, detail aktivitas kartu,
  gambar kecil intrinsik, bold/kode inline, pull-to-refresh + waktu sinkron.
- **Gate**: 236 unit test (0 gagal), lint 0 error/56 warning, kover baris 82,2% / cabang 52,1%,
  ktlint/detekt/kover/SBOM/assembleDebug hijau. CI `45943721524`.
  APK 1.861.721 B, sha256 `e24c5a0ce197353743ba2b25f31bb6d0949998f239c6ae8cd511f02f86894c68`,
  v2 + zipalign + baseline profile.
- **Verifikasi**: aset release diunduh ulang lewat `gh release download`; byte-identik.
- **Belum**: uji manual di perangkat fisik untuk 0.5.4.
- **0.5.3 / versionCode 27** (sebelumnya): B-007 data URI, B-008 Thinking, B-009 lampiran,
  B-010 cuplikan aktivitas; 224 tes, APK sha256 `ea8ba6c2…7d8a`.

## Status terbaru (2026-11-26, rilis 0.5.2)
- **0.5.2 / versionCode 26 dirilis** (PR #14 merged `6758167`, tag `agentic-ai-v0.5.2`).
  Perbaikan utama: percakapan baru mengirim `conversation_id: null` (id acak membuat server
  mencari percakapan lama → gagal), stream lama tetap hidup sampai percakapan baru siap,
  batch UI/UX (ikon pilih aksesibel, latar seleksi hanya saat mode pilih, cuplikan aktivitas,
  hapus banyak dengan aktif terakhir, dialog salin read-only).
- **Gate**: 210 unit test (0 gagal), ktlint/detekt bersih, lint 0 error/51 warning, kover baris
  82,6% / cabang 49,7%, debug+release+SBOM OK. APK 1.789.170 B, sha256
  `1aee3d5814c359c73e420196db5e9bd0e50e3f9de819d2e3b807432380d35f0e`, v2 + zipalign.
- **Quirk**: `cyclonedxBom` harus dipisah dari `build/reports` milik Kover; emulator TCG butuh
  `ANDROID_I_WANT_MY_TCG=yes` dan sesi ini macet offline > 12 menit (instrumented test di-skip CI).

## Status terbaru (2026-11-26, sesi data URI)
- **PR #12 merged 2026-11-26** (`155483d`): data URI images + ImageAuth + multi-select delete + compact settings. CI PR dan CI `main` hijau; 207 unit test. Versi masih 0.5.0/24.
- **Data URI + ImageAuth selesai**: `DataUriFetcher` Coil, `ImageAuth` menggantikan dua parameter
  URL/kunci di bubble & viewer, `MessageBubbleActions` file terpisah. 206 unit test (0 gagal),
  ktlint/detekt bersih, lint 0 error/51 warning, kover baris 82,6%, debug+release APK + SBOM OK.
  APK release 1.772.266 B, sha256 `f6a35f99…bd1a`, v2 + zipalign.
- **Tes flaky**: bubble optimistis muncul di coroutine; tes harus `await`, bukan assert langsung.
- **Detekt baseline**: escape `Set&lt;String&gt;`; entri `ConversationListScreen` diperbarui dan
  `CyclomaticComplexMethod` untuk `ConversationListScreen`/`deleteConversations` ditambahkan
  (utang lama).

## Status terbaru (2026-11-26)
- **0.5.0 / versionCode 24** (`feature/activity-chip`, commit `6c03e8d`): gambar agen inline +
  penampil layar penuh, header baru (avatar warna, typing dots, jeda/lanjutkan agen, badge
  context window), tautan diketuk, chip aktivitas di daftar, streaming tidak memaksa scroll.
  `agentPost` menolak URL non-HTTPS. 189 unit test (0 gagal), ktlint/detekt/kover/lint hijau
  (cakupan baris 81,7%, lint 0 error/50 warning). APK `dist/agentic-ai-0.5.0.apk` 1.726.574
  byte, sha256 `0ad2f9f16ffbab7c29ab560bc7118640c6aaa49161393ab7b511d8aed335fade`;
  ter-sign v2 + zipalign, baseline profile ada.
- **0.4.5 / versionCode 23** (`feature/activity-chip`, commit `12c0321`): penalaran tidak lagi
  tampil di transkrip; aktivitas alat berurutan menjadi satu chip 48dp `N aktivitas · ringkasan`,
  dialog menampilkan 8 aktivitas terakhir. 166 unit test (0 gagal), ktlint/detekt/kover/lint
  hijau. APK `dist/agentic-ai-0.4.5.apk` 1.605.151 byte, sha256
  `43823d0b9352b0b927a5303108d3ea9ce7ec4b2a79b0f7b241d5a87336529a62`; ter-sign v2 + zipalign.
  Dipasang dan dijalankan di emulator API 34 tanpa `FATAL` dari proses app (satu FATAL Gmail
  sistem tidak terkait). Mirror: `scripts/serve_apk.py` di port 12000 **dan** 12001, dijaga
  `dist/watch.sh`; jalankan dengan `setsid` karena `nohup ... &` mati saat perintah selesai.
- **Koreksi istilah**: "hapus ActivityChip" di catatan 0.4.0/2026-11-26 merujuk chip daftar
  percakapan; 0.4.5 mengembalikan chip aktivitas **di transkrip** sebagai pengganti penalaran.
## rollink-chat / Agentic AI (2026-11-25)
- Rilis **0.4.1 / versionCode 19** (sejarah), APK `dist/agentic-ai-0.4.1.apk` (1.582.355 byte,
  sha256 `714e60e36d648cb14f365e7b8422043776981a6875d81ae23060e088b5bb24d9`), 112 tes lulus,
  lint 0 error / 35 warning. Halaman `dist/index.html` ditulis ulang tiap rilis (versi + sha + ukuran).
- Enam perbaikan 0.4.0 (semua B-001..B-006 di `BACKLOG.md`): keyboard ditutup setelah kirim
  (`clearFocus` + `hide`), chip aktivitas di daftar dihapus dan penanda live hilang setelah agen
  membalas, titik tiga → Pengaturan langsung (status header = pintu dialog agen), scroll
  `scrollToItem` tanpa animasi, draf per percakapan (`ConversationMeta.draft`, debounce 500 ms),
  `"offline"` hanya bila `restHealthy == false` (REST gagal), bukan saat socket putus.
- **Bug draf (0.4.1)**: `syncConversationList` membangun ulang `ConversationMeta` dari server tanpa
  menyalin `draft` → setiap kembali ke daftar menghapus draf. Pelajaran umum: setiap merge dari
  server harus menyebutkan field lokal yang dipertahankan secara eksplisit, dan merge harus memakai
  profil terkini, bukan snapshot awal request. Status header: `refreshConversation` tiap 10 s saat
  socket mati (dulu tiap 3 tick = 30 s).
- Pelajaran uji: untuk memaku perilaku "langsung lompat", matikan `mainClock.autoAdvance` —
  dengan animasi tes gagal (sudah diverifikasi negatif). Tes Compose dengan composer state-driven
  harus memakai `MutableState` di test, bukan `by mutableStateOf` di dalam fungsi (delegasi gagal).
- `package` nyata di APK = `rollink.agenticai` (namespace kode `dev.rollink.chat`).
- **Server unduhan mati = tautan 502** (dua kali: 2026-11-25). Proses `python -m http.server` dan
  `dist/watch.sh` hidup di dalam sesi sandbox; reset sesi membunuhnya dan proxy mengembalikan 502.
  Pemulihan: jalankan ulang `nohup setsid python3 -m http.server 12000 --bind 0.0.0.0 --directory dist`
  (dan 12001) + `nohup setsid bash dist/watch.sh` (cek tiap 10 s). Tautan ini **tidak permanen**;
  untuk tautan stabil perlu hosting eksternal (Cloudflare R2 / GitHub release) — butuh izin user.
- **Rilis APK resmi ada di repo terhubung** `rollinkxx/Openhands-AI` (privat), aset
  `agentic-ai-latest.apk` + `agentic-ai-<ver>.apk` per tag `agentic-ai-v<ver>`. Repo privat →
  unduhan anonim 404; pengguna harus login GitHub. Kode app tetap di `/workspace/project/rollink-chat`
  (bukan repo git).
- **Quirk GitHub di sandbox ini**: `curl -X POST` ke `/repos/{r}/releases` mengembalikan **500**
  dengan body kosong, tetapi `gh api -X POST ... -f ...` berhasil. Untuk operasi tulis GitHub pakai
  `gh`/`gh api`, bukan curl. Token OAuth tidak boleh membuat repo baru (403); PAT juga 500.
- Alur rilis: `./gradlew lintDebug assembleRelease` (2m12s) → salin ke `dist/` → hitung sha →
  perbarui `dist/index.html`, `README.md`, `BACKLOG.md` → verifikasi URL publik 200 + sha unduhan.

# Rollink Chat — catatan proyek

Fakta mahal yang sudah diverifikasi (2026-11-24):

- Toolchain di sandbox (2026-11-26): `JAVA_HOME=/workspace/toolchain/jdk21`,
  `ANDROID_HOME=/workspace/toolchain/android-sdk` (platform 35, build-tools 35.0.0),
  Gradle 8.11.1 + AGP 8.7.3, Kotlin 2.0.x, Compose BOM 2024.12.01. Semua build `--no-daemon`.
- **Tidak ada `/dev/kvm`** → emulator hanya TCG (`-accel off`, boot ~4–6 menit). Bukti runtime
  utama tetap Robolectric (`@Config(sdk=[34])`, `robolectric.properties` di
  `src/test/resources`) yang benar-benar menjalankan `App` + `MainActivity` (Compose) dan
  repository terhadap MockWebServer; emulator API 34 dipakai untuk smoke test APK release.
- **Heredoc besar di terminal ini bisa terpotong diam-diam** (file lama tetap ada / separuh tulis).
  Untuk file > ~100 baris pakai tool editor (`create`), bukan `cat <<EOF`.
- `AndroidKeyStore` tidak ada di Robolectric → `SecretBox` interface + `Crypto` impl,
  tes memakai `MemorySecretBox`.
- Kontrak API yang dipakai (terverifikasi lewat tes + dump manifest):
  - `GET /api/v1/users/me`, `GET /api/v1/app-conversations?ids=`,
    `POST /api/v1/app-conversations` (task), `GET .../start-tasks?ids=`,
    `POST .../{id}/send-message` (409 = sandbox paused, 410 = conversation gone),
    `GET /api/v1/conversation/{id}/events/search?timestamp__gte=&sort_order=TIMESTAMP_ASC`,
    `POST /api/v1/sandboxes/{id}/resume`.
  - WS: `https://host/sockets/session/{conversation_id}?after_seq=` — prefix `/api` DILEPAS;
    auth lewat frame pertama `{"type":"auth","session_api_key":...}`.
- APK release: R8 + shrinkResources → 1,23 MB; signed v2; keystore di
  `~/rollink-keystore/rollink-release.jks` (kredensial `keystore.properties`, di luar VCS).
- `default_create_pr` membuat PR draft=true (kebiasaan lama) — tidak relevan di proyek ini
  karena belum ada git repo.

## Reset sandbox & toolchain (2026-11-25)

- Sandbox **ter-reset** di tengah kerja: JDK, Android SDK, dan `~/rollink-keystore` hilang;
  file proyek di `/workspace` selamat. Pelajaran: taruh toolchain & keystore di volume persisten.
- Toolchain sekarang di `/workspace/toolchain/jdk21` dan `/workspace/toolchain/android-sdk`
  (platform 35, build-tools 35.0.0). `scripts/verify.sh` sudah memakai path ini.
- Keystore baru: `keystore/rollink-release.jks` (di dalam proyek, gitignored).
  Sertifikat SHA-256 `ccd5397b...c7cad4a`. Karena kunci berubah, update APK 0.1.2
  **butuh uninstall** versi 0.1.0 di HP.

## Kontrak API produksi (diverifikasi 2026-11-25, bukan dari dokumentasi)

- `GET /api/v1/conversation/{id}/events/search`: `sort_order` hanya `TIMESTAMP` |
  `TIMESTAMP_DESC` (nilai lain → 422; ini yang membuat balasan agen tidak pernah masuk
  di 0.1.0). `timestamp` event **tanpa offset** dan berarti UTC.
- Frame WS `sync` = `{"type":"sync","through_seq":N}`; backlog TIDAK diputar ulang →
  wajib catch-up REST saat frame ini datang.
- `/api/v1/users/me` memakai field `id` (bukan `user_id`).
- Server bisa memberi id percakapan sendiri (32 hex); adopsi `app_conversation_id`
  dari start-task sebelum lookup.

## Rollink Chat 0.1.3 (2026-11-25) — pelajaran UI

- `subtitle` header jangan diisi mentah dari `execution_status` (nilai server:
  `idle`/`running`/`finished`); hitung label di `domain/statusLabel()`.
- Loop polling tidak boleh menulis `Connection.POLLING` saat WebSocket hidup — itu
  membuat header selalu "polling". Lacak `socketLive`.
- `ImeAction.Send` + `KeyboardActions(onSend)` membuat Enter mengirim; untuk multiline
  pakai `ImeAction.Default` dan kirim lewat tombol.
- Keyboard "muncul sendiri" kemungkinan besar fokus yang dipulihkan saat activity dibuat
  ulang (buka dari notifikasi). Obatnya: `keyboard.hide()` saat layar dibuka + tap untuk
  menutup; bukan `requestFocus` (tidak ada di kode).

## Rollink Chat 0.2.0 (2026-11-25) — multi-percakapan

- **Kuota OpenHands dihitung per PERCAKAPAN, bukan per sandbox.** Terukur: `usage-stats`
  3 → 4 setelah membuat satu percakapan di sandbox yang sama. Sandbox reuse (`sandbox_id`
  pada POST `/api/v1/app-conversations`) hanya mempercepat start, tidak menghemat kuota.
- API yang terbukti: `POST /api/v1/app-conversations` menerima `sandbox_id`,
  `system_message_suffix`; `DELETE /api/v1/app-conversations/{id}` → `{"success":true}`.
- **Tidak ada `/dev/kvm`** di kontainer → AVD tidak bisa jalan. Verifikasi UI di JVM:
  Robolectric `@GraphicsMode(NATIVE)` + `createAndroidComposeRule<ComponentActivity>()`,
  lalu `content.getChildAt(0).draw(Canvas(bitmap))` (bukan `captureToImage()`, yang gagal
  karena PixelCopy). PNG di `app/build/reports/screens/`.
- Perpindahan percakapan **wajib diserialisasi** (Mutex + generation counter) dan semua
  tulis profil harus membaca snapshot terbaru (`updateProfile`); sebelumnya aktivasi lama
  menimpa yang baru lewat `activeMeta` bersama.
- Komposer: `imePadding() + navigationBarsPadding()` memasang inset dua kali; pakai
  `windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))`.

## Wicara 0.2.1 (2026-11-25) — nama, ikon, muat riwayat
- **Nama aplikasi: Wicara** (sebelumnya Rollink Chat). Package sengaja tetap
  `dev.rollink.chat` agar update di atas versi lama tetap jalan. Ikon dibuat oleh
  `tools/make_icon.py` (PIL, supersample 4x): gelembung kaca zamrud + tepi emas,
  adaptive + monochrome + PNG legacy.
- **Login memuat semua percakapan**: `GET /api/v1/app-conversations/search?limit=50`
  (items + next_page_id, field `title`/`updated_at`/`sandbox_status`). Merge: judul server
  menang, preview & `lastEventTs` lokal dipertahankan, baris lokal yang belum ada di server
  tidak dibuang.
- **Login tidak lagi membuat percakapan** (hemat kuota). App mendarat di daftar; percakapan
  aktif tetap diaktivasi (`open = false`) supaya notifikasi latar tetap jalan.
- AGP menyingkat nama file resource di APK (`res/BW.xml`); verifikasi ikon pakai
  `aapt2 dump resources`, bukan nama file.

## Agentic AI 0.3.0 (2026-11-25) — riwayat penuh, memori platform
- **Bug riwayat**: `syncEvents` dulu `return` setelah halaman pertama (60 event) → percakapan
  panjang terpotong; dan `since = lastEventTs - 1s` dipakai walau cache kosong → percakapan
  kosong. Perbaikan: paginasi `page_id` (100/halaman, 20 halaman), reset kursor bila cache
  kosong, flag `loadingHistory`.
- **Memori bersama = fitur platform, bukan teks buatan app**: `GET/POST /api/v1/settings`
  dengan `enable_memory_context` + `memory_context`; `MemoryChangeCallbackProcessor` menyimpan
  MEMORY.md dari sandbox ke record pengguna. POST bersifat *partial* (aman, terverifikasi:
  tidak ada field lain berubah). Isi memori hanya baca di app.
- **Identitas**: label "Agentic AI", `applicationId = rollink.agenticai`, package Kotlin tetap
  `dev.rollink.chat` (namespace). Akibatnya app lama harus di-uninstall.
- Status header: "terhubung" (idle/finished), tanpa "siap"/"selesai".

## Agentic AI 0.3.1 (2026-11-25) — urutan, ikon, salin
- **Bug urutan**: `EventStore` menyimpan sesuai kedatangan; halaman riwayat datang terbaru→terlama,
  jadi halaman lama menempel di bawah. Perbaikan: kumpulkan semua halaman → `sortedBy(eventTimestamp)`
  → ingest; `EventStore.load()` dan `publish()` juga mengurutkan stabil menurut waktu.
  Jebakan: `page_id` di URL ter-encode (`at%3A6`), fake server harus `URLDecoder.decode`.
- **Ikon**: `tools/make_icon.py` punya assert `solid_radius <= 33dp` (safe circle 66/108) — ikon lama
  38 dp sehingga terpotong mask. Monokrom kini PNG terpisah (`ic_launcher_monochrome`).
  Verifikasi isi APK: bandingkan *piksel* PNG hasil ekstrak (aapt2 menulis ulang byte PNG, hash file
  tidak akan cocok).
- **Salin**: tekan lama bubble → clipboard; menu ⋮ → "Salin percakapan" (`domain/Transcript.kt`).

## Agentic AI 0.3.2 (2026-11-25) — pilih sebagian teks, status tunggal, toggle
- **Salin sebagian**: tekan lama bubble → panel `MessageSelectSheet` (BasicTextField readOnly dengan
  `TextFieldValue(text, TextRange(0, len))` → pegangan seleksi langsung ada, menu Salin sistem
  menyalin bagian yang dipilih). "Salin semua" = jalur cepat.
- **Status ganda** ("sedang bekerja · menyambung") berasal dari `connectionSuffix`; dihapus.
  `statusLine` kini hanya "offline" bila transport mati, selain itu label aktivitas saja.
- **Lag toggle memori**: penyebab (a) `BasicText` 6.205 karakter ditata ulang tiap recomposition,
  (b) tap diabaikan saat `memoryBusy`. Perbaikan: cuplikan 400 karakter + `remember`, dan
  `Mutex` + `memoryTarget` (worker tunggal) agar dua ketukan tak tiba terbalik di server —
  tes `rapid memory toggles settle on the last choice` menangkap kebalikannya (bodies `[true,false]`).
  Jangan pakai "kirim dua permintaan paralel + buang balasan lama": urutan tiba tidak dijamin.

## Agentic AI 0.3.3 (2026-11-25) — kebocoran antar-percakapan
- **Bug**: sync percakapan lama tetap jalan setelah pindah; `eventStore`/`lastServerTs`/messages
  dipakai bersama → event chat lama masuk store chat baru (isi tertukar) dan kursor chat baru
  termajukan (riwayat tak dimuat → macet). Perbaikan: `isCurrent(id)` fence di `syncEvents`/`ingest`/
  `deliver` + frame socket diberi tag percakapan + store dioper sebagai parameter, bukan field.
  Pindah instan: `openConversation` mengosongkan messages & memindahkan `activeMeta` saat diketuk.
- **Cache**: `EventStore` kini menulis header `{v,conversationId}`; file tanpa header cocok dibuang
  (sekali) lalu diunduh ulang. Ini juga jalur perbaikan bagi cache yang sudah tercemar.
- **Tes pembuktian**: `switching conversation shows the new history…` dan `a slow answer … cannot
  leak` — keduanya GAGAL bila fence dikembalikan ke `true` (diverifikasi dengan revert sementara).
  Jebakan saat menulis tes: `openConversation` mengembalikan early bila id tidak ada di
  `profile.conversations` (harus `newConversation()` dulu).
- "galat" → "ada masalah" (status eksekusi error & banner aliran data).

## Agentic AI 0.3.4 (2026-11-25) — judul header tertinggal
- **Bug**: `syncConversationList` menulis `activeConversationId` dari snapshot profil lama setelah
  permintaan selesai → pindah chat saat refresh daftar berjalan membuat percakapan lama jadi aktif
  lagi (judul lama di atas isi baru). Perbaikan: baca id aktif di dalam `updateProfile`/`_state.update`
  (nilai hidup), plus `openConversation` langsung menyimpan id aktif ke profil.
- **Tes**: `a list refresh started before a switch cannot restore the old title` — gagal pre-fix
  (`expected:<c-1> but was:<c-2>`). Fake butuh knob `listDelayMs`.
- **Pola umum di repo ini**: setiap penulisan state/profil dari operasi async HARUS memakai nilai
  hidup di dalam lambda update, bukan snapshot yang diambil sebelum `await`.

## Quirk: server pratinjau dist/ mati saat sandbox restart
Gejala: host work-1/work-2 membalas **502 "no available server"**. Penyebab: proses
`python3 -m http.server` di port 12000/12001 tidak bertahan melewati restart sandbox.
Perbaikan: `./tools/serve-dist.sh` (menyalakan port yang belum jalan, lalu memverifikasi 200).
Selalu verifikasi lewat URL publik + `sha256sum` APK, jangan hanya localhost.

## Agentic AI 0.3.5 (2026-11-25) — performa buka percakapan + dialog aktivitas
- **Dua penyebab lambat**: (1) `syncEvents` mengumpulkan semua halaman dulu baru menggambar
  (riwayat 1.800 pesan = 19 putaran sebelum layar terisi); (2) `activate` memegang
  `activateMutex` selama kerja jaringan. Perbaikan: `ingestPage` per halaman (publish sekali per
  batch, urut kronologis), kursor baru disimpan setelah backfill selesai; jaringan di luar kunci.
- **Tes pembuktian**: `a long history paints its newest page before the rest arrives` — gagal di
  0.3.4 ("waited for 19 pages"), lolos sekarang (≤2). Tes `opening another conversation does not
  wait…` TIDAK membedakan 0.3.4 vs 0.3.5 (fence 0.3.3 sudah membatalkan sync lama) — jangan klaim
  sebagai bukti perbaikan mutex.
- **Jebakan tes**: butuh cold backfill → hapus `files/chat/<id>.jsonl` + pindah ke percakapan lain
  dulu (openConversation early-return bila sudah aktif). Budget `MAX_HISTORY_PAGES=20` × pageSize
  100 → riwayat uji maksimum ~1.800 agar semua halaman termuat.
- **UI 0.3.5**: `TypingBubble(label, onClick)` + `AgentActivityDialog`; status running → "berpikir…";
  divider `testTag("conversation-divider")` di daftar; menu percakapan hanya Pengaturan
  (`Transcript.kt` + tesnya dihapus).

## Agentic AI 0.3.6 (2026-11-25) — notifikasi, ubah judul, pesan ganda, divider
- **Divider tak terlihat** karena `divider #E9EDEF` lebih TERANG dari latar krem `#EFEAE2`
  (kontras 1,02:1). Kini `#CFC7B9` (1,40:1). Dijaga `PaletteTest` (kontras ≥1,25) + tes piksel
  `renderToBitmap` yang memindai garis sepanjang > setengah lebar.
- **Notifikasi**: `Notifications.openApp(conversationId)` menyisipkan
  `EXTRA_CONVERSATION_ID` + request code `hashCode` per percakapan; `MainActivity` membaca di
  `onCreate`/`onNewIntent` → `pendingConversation` → `Root` memanggil `openConversation` setelah
  `Phase.CHAT`.
- **Ubah judul**: `ConversationMeta.customTitle` (default null) menang atas judul server di
  `syncConversationList`; `touchMeta` tidak menamai ulang bila `customTitle != null`.
- **Pesan ganda**: sidik jari `mine|timestampMs|text` di `seenMessages` (per aktivasi, di-seed
  dari cache) membuang salinan kedua yang datang dengan id event berbeda (socket vs REST);
  `EventMapper` memakai `llm_message.id` bila ada.
- **Jebakan tes**: `Dialog` Compose tidak pernah idle di Robolectric (AppNotIdleException) →
  pakai overlay in-tree seperti `MessageSelectSheet`. `showList()` untuk menyegarkan daftar,
  bukan `syncNow()` (yang hanya menyinkronkan event).
- **0.3.7 (2026-11-25)**: gelembung hidup ("thinking" + teks mengalir) memudar 320 ms saat pesan
  final masuk. Syarat: gelembung harus DI LUAR `LazyColumn` — item daftar dibongkar bersama
  animasinya sehingga exit tidak pernah tampil. `clearStreamingIfMatches(id, force = true)` untuk
  setiap pesan `durable` agen. Tes `the live bubble fades out…` mengandalkan
  `mainClock.autoAdvance = false` + sampel per frame 40 ms (satu lompatan besar melewati animasi).
- **Quirk**: server statis `dist/` di port 12000 mati setelah sesi berhenti → 502; nyalakan ulang
  `cd dist && python3 -m http.server 12000 --bind 0.0.0.0`.
- **0.3.8 (2026-11-25)**: pesan ganda = server mengirim echo SATU pesan lebih dari sekali (label
  `user` dan `agent`, timestamp beda) → sidik jari teks+tanggal tak bisa menyatukan. Solusi:
  `recentOutgoing` (teks→waktu saat `send`) + `echoAccepted` (klaim atomik di `echoLock`);
  echo pertama menggantikan gelembung `local-`, salinan berikutnya ≤2 menit dibuang.
  `updateMessage` berhenti bila gelembung sudah tidak ada (kalau tidak, ia menghidupkannya lagi
  setelah echo menghapusnya). Notifikasi: `Notifications.clearAll()` di `onResume` (SERVICE_ID
  bertahan setelah proses dibunuh). Ketuk-lama = sheet aksi (ubah judul/hapus); jangan taruh
  `clickable` di dalam baris karena menelan ketukan buka percakapan.

## Backlog bug (menunggu perintah user)
Lihat `.openhands/memory/BACKLOG.md`: **B-001** buka percakapan tidak mendarat di pesan
terakhir; **B-002** draft pesan hilang saat kembali ke daftar. Jangan kerjakan tanpa perintah.
- **Bukti primer API (dipakai untuk debug, tanpa biaya sandbox):** `$OPENHANDS_API_KEY` berlaku di
  `https://app.all-hands.dev/api/v1` — `GET /users/me`, `GET /app-conversations/search?limit=N`,
  `GET /conversation/{id}/events/search?limit=60&sort_order=TIMESTAMP` (nilai sah: `TIMESTAMP`,
  `TIMESTAMP_DESC`; `TIMESTAMP_ASC` ditolak 422). `app-conversations` tanpa `ids` → 422.
- **0.3.9 (2026-11-25):** pesan ganda ternyata MURNI lokal — server menyimpan satu `MessageEvent`
  `source=user` per kiriman (diverifikasi lewat API), jadi gelembung optimistis yang bertahan.
  Perbaikan berlapis: `EventStore.load()` membuang baris `local-` SENT yang teksnya ada sebagai
  baris server (lalu `rewrite()`), `reconcileLocalEchoes()` setelah tiap halaman + saat cache
  dimuat, dan `buildRows` tidak menggambar keduanya. Tes store gagal tanpa perbaikan
  (`[local-1, evt-1]`).
- **Jebakan tes:** `ConversationRepositoryTest` punya beberapa tes berwaktu (delay per halaman).
  Menambah delay membuat tes lain timeout; longgarkan ambang, jangan tambah delay.
- **Unduhan APK (2026-11-25):** proses server statis TIDAK bertahan antar-sesi/container restart →
  tautan 502. Solusi: `dist/serve.sh <port>` (idempoten, nyalakan kalau belum ada) dan
  `dist/watch.sh` (loop 30 dtk untuk port 12000+12001). Dua host: work-1 → 12000, work-2 → 12001.
  Jangan jalankan `watch.sh` di foreground — pernah membuat sesi terminal menggantung.

## 0.4.3 (2026-11-26) — audit forensik + emulator perangkat
- **Rilis 0.4.3 / versionCode 21** sudah terbit: `agentic-ai-v0.4.3` (aset 1.598.743 B,
  sha256 `476e5585…40c9`), mirror 12000 byte-identik. Repo git lokal dibuat (`git init`,
  2 commit), `.gitignore` sudah menutup keystore/APK.
- **Emulator bisa jalan TANPA KVM** di mesin ini: `ANDROID_I_WANT_MY_TCG=yes` +
  `-accel off`. Tanpa variabel itu emulator menolak. Boot ~3 menit, satu sesi
  `connectedDebugAndroidTest` ~11 menit, dan aplikasi sistem (GMS, phone) sempat ANR —
  itu efek TCG, bukan bug aplikasi. AVD: `audit34` (android-34 google_apis x86_64).
- **`local.properties` yang salah** (`sdk.dir=/home/openhands/android-sdk`, tidak ada) hanya
  jadi peringatan; sudah dibetulkan ke `/workspace/toolchain/android-sdk`.
- **Kelas bug yang terbukti nyata di repo ini** (jangan ulangi): efek Compose berumur
  panjang menangkap nilai komposisi pertama (pakai `rememberUpdatedState`); "muat lebih
  banyak" yang **mengganti** state alih-alih menggabung; penanda persist yang hanya
  di-flush di jalur sukses (pakai `finally`); `str.replace` yang tidak cocok indentasi
  tanpa `assert` → perubahan dianggap selesai padahal tidak terjadi.
- **Tes instrumentasi baru** (11, lulus di emulator): `CryptoInstrumentedTest`,
  `TokenStoreInstrumentedTest`, `EventStoreInstrumentedTest`, `LaunchInstrumentedTest`.
  APK rilis (R8) juga dipasang+diperiksa: cold start tanpa crash.

## 0.4.4 (2026-11-26) — penalaran agen di transkrip
- **Fitur:** `MessageKind.THINKING`; parser membaca `llm_message.reasoning_content`,
  `thinking_blocks[]`, dan `content[type=thinking]` (jawaban `text` menang bila satu event
  memuat keduanya). Baris "Thinking · HH.mm" 3 baris + dialog "Penalaran agen" saat diketuk.
  Dialog "Apa yang sedang dilakukan agen" + `onSubtitle` + ketukan di TypingBubble DIHAPUS.
- **Keputusan:** baris `ActionEvent` tetap tidak digambar; penalaran tidak memicu notifikasi.
- **Rilis:** `agentic-ai-v0.4.4` (versionCode 22, 1.598.743 B, sha256 `6b609a78…a2eb`).
  Ukuran APK bisa **identik** dengan versi sebelumnya walau kode berubah — bandingkan hash,
  jangan ukuran.
- **Quirk:** memasang APK rilis lalu menjalankan `connectedDebugAndroidTest` gagal dengan
  `INSTALL_FAILED_UPDATE_INCOMPATIBLE` (tanda tangan rilis ≠ debug). `adb uninstall` bisa
  balas `DELETE_FAILED_INTERNAL_ERROR` di TCG; ulangi atau pakai `pm uninstall`.

## 0.7.0 — stabilisasi tes (2026-11-24)
- **Akar `AppNotIdleException`:** `RollinkTheme` membuat `Density` baru tiap komposisi;
  `PulseDot` memakai `rememberInfiniteTransition` tanpa henti. Perbaikan: `Density` di-`remember`,
  pulse statis. Jangan kembalikan animasi infinite ke header pulse.
- **Suite Compose + Robolectric butuh `forkEvery = 1`** (state frame/idling global bocor
  antar-kelas). Tanpa itu, `ChatScreenRenderTest` gagal setelah `AppLaunchTest`. Bukti:
  459 tes, 0 gagal, 51 kelas.
- Tes activity: selesaikan animasi sebelum `destroy()`, `resume()` setelah `pause()` uji,
  dan kembalikan `mainClock.autoAdvance` di `finally`.
- **Balapan navigasi ditemukan saat gerbang 0.7.0:** `activateState` yang terlambat bisa
  menulis `screen = CHAT` setelah pengguna menekan kembali. Pagar `screenRequest`
  (`showList()` menaikkan nomor; `activate` hanya membuka chat bila nomornya masih terbaru)
  memperbaikinya. Tes regresi: `opening a conversation keeps it read after returning to the list`.
- **Gerbang 0.7.0 (2026-11-24):** 459 tes, 0 gagal; kover baris 83,77%/cabang 57,33%;
  lint 0 error/82 warning; APK 2.038.137 B sha256 `bef1eb36...ecd9`, v2-signed + zipalign.
  Build terverifikasi, **belum diunggah**; bukti `docs/QA-RELEASE-0.7.0.md`.
- **0.7.0 DIRILIS 2026-11-24:** tag `agentic-ai-v0.7.0` (`bd9a7ed`, docs) / APK dari `4b15b47`;
  aset `agentic-ai-0.7.0.apk` 2.038.137 B sha256 `bef1eb36...ecd9`, unduhan byte-identik.
  URL: https://github.com/rollinkxx/Openhands-AI/releases/download/agentic-ai-v0.7.0/agentic-ai-0.7.0.apk
