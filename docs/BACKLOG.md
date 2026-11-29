# Sisa pekerjaan (per 2026-11-24, setelah 0.6.7)

Diurutkan menurut risiko. Status jujur: hanya yang bertanda ✅ yang sudah ada bukti
commit/tes. Angka atau klaim tanpa bukti yang bisa diperiksa diperlakukan sebagai ⏳.

## 0.6.7 (2026-11-24) — audit Agent Pulse F1–F9, F11

Build 0.6.7 / versionCode 39. Bukti gerbang ada di `docs/QA-RELEASE-0.6.7.md`.

| Pekerjaan | Bukti | Status |
|---|---|---|
| F1 batas sesi: respons akun lama tidak menyentuh sesi baru | `a delayed list response cannot resurrect a logged-out account`, `logout leaves no profile...cursor zero` | ✅ |
| F2 pemisahan waktu server/perangkat untuk unread & backoff | `pulse summary...`, `a failed summary is backed off...` | ✅ |
| F3/F6 preview/unread hanya dari balasan agen | `pulse summary...` | ✅ |
| F4/F7 dedupe daftar + guard respons kosong + prune aman | `duplicate server ids...`, `a suspicious empty server list...` | ✅ |
| F5 status baca tidak regresi setelah kembali ke daftar | `opening a conversation keeps it read...` | ✅ |
| F8 pulse bangun saat foreground dan pulih dari kontensi | `foreground wakes the pulse...`, `login starts the pulse loop` | ✅ |
| F9 semantics status agen + titik unread | `ConversationListLiveTest` + `AgentPulseTest` | ✅ |
| F11 badge repo GitHub/tanpa repo di daftar & header | `ConversationRepositoryTest`, `ConversationListLiveTest`, `ChatTopBarRepoTest` | ✅ |
| F10 label waktu/layout sempit/balasan hanya lampiran | ditunda ke 0.6.8 | ⏳ |
| Uji perangkat fisik 0.6.7 | belum ada perangkat | ⏳ |

## 0.6.6 (2026-11-24) — Agent Pulse di daftar percakapan

Build 0.6.6 / versionCode 38, dirilis sebagai tag `agentic-ai-v0.6.6`. Bukti gerbang ada di
`docs/QA-RELEASE-0.6.6.md`.

| Pekerjaan | Bukti | Status |
|---|---|---|
| Model `PulseState`/`PulseCounts` + pemetaan status eksekusi & sandbox | `AgentPulseTest` | ✅ |
| Header ringkasan + ring/badge per baris | `ConversationListLiveTest` | ✅ |
| Bagian **Perlu Anda** di atas daftar | `ConversationListLiveTest` | ✅ |
| Deteksi balasan baru + titik belum dibaca | `ConversationRepositoryTest` pulse summary | ✅ |
| Sinkronisasi inkremental `updated_at__gte` + semua halaman | `ConversationRepositoryTest` + `ApiClientTest` | ✅ |
| Fetch pesan terbaru per baris yang berubah | `ConversationRepositoryTest` pulse summary | ✅ |
| Antrean preview kosong diisi bertahap (maks. 12/pulse) | `ConversationRepositoryTest` blank previews | ✅ |
| Uji perangkat fisik untuk ring/badge/pulse | belum ada perangkat | ⏳ |
| Rilis 0.6.6 | tag `agentic-ai-v0.6.6`, aset byte-identik | ✅ |

## 0.6.5 (2026-11-24) — nada notifikasi sama dengan versi web

Rilis 0.6.5 / versionCode 37 memakai `notification.mp3` dari klien web OpenHands
sebagai nada kanal balasan. Bukti rilis: `docs/QA-RELEASE-0.6.5.md`.

| Pekerjaan | Bukti | Status |
|---|---|---|
| Nada web dibundel sebagai `res/raw/web_notification.mp3` | hash `c6d83b3e…` di APK | ✅ |
| Kanal `replies_v3` memakai nada tersebut | `NotificationsTest` URI kanal | ✅ |
| Kanal lama `replies`/`replies_v2` dihapus | `NotificationsTest` kanal lama null | ✅ |
| Atribusi lisensi nada | `NOTICE` | ✅ |
| Rilis 0.6.5 | tag `agentic-ai-v0.6.5`, APK ter-sign | ✅ |
| Uji dengar di perangkat | belum ada perangkat | ⏳ |

## 0.6.4 (2026-11-24) — notifikasi balasan di latar

Rilis 0.6.4 / versionCode 36 memperbaiki notifikasi yang tidak muncul saat aplikasi
ditinggalkan. Bukti rilis: `docs/QA-RELEASE-0.6.4.md`.

| Pekerjaan | Bukti | Status |
|---|---|---|
| Layanan latar dimulai dari `onPause`, bukan `onStop` | `BackgroundServiceTest` start-on-pause | ✅ |
| Foreground dihitung dari `onResume`/`onPause` | `AppLaunchTest` paused-not-foreground | ✅ |
| Fallback bila start dari `onPause` ditolak | `AppContainer.keepServiceRunning` | ✅ |
| Izin notifikasi ditolak dilaporkan | banner + status di Tentang | ✅ |
| Rilis 0.6.4 | tag `agentic-ai-v0.6.4`, APK ter-sign | ✅ |
| Uji perangkat: notifikasi saat layar mati / app di latar | belum ada perangkat | ⏳ |

## 0.6.3 (2026-11-24) — reliabilitas, keamanan, status jujur

Rilis 0.6.3 / versionCode 35 memuat penutupan OPEN-08/10/12, hardening notifikasi,
performa echo, dan perbaikan header "ada masalah". Bukti rilis:
`docs/QA-RELEASE-0.6.3.md`.

| Pekerjaan | Commit | Bukti | Status |
|---|---|---|---|
| OPEN-08 pembatalan start/resume | `4232af3` | `ConversationRepositoryTest` resume-pindah | ✅ |
| OPEN-10 auto-load riwayat berhenti tanpa progres | `4232af3` | `EventStoreTest` count echoed | ✅ |
| OPEN-12 fallback `SyncWorker` | `4232af3` | `SyncWorkerTest` sukses/gagal | ✅ |
| Header tidak "ada masalah" saat agen bekerja | `6b3cf7d` | `ConversationRepositoryTest` error→tool | ✅ |
| PendingIntent unik per percakapan | `345a8ee` | `NotificationsTest` data URI | ✅ |
| Gerbang rahasia CI | `345a8ee` | `scripts/check-secrets.sh` | ✅ |
| Echo O(n) | `f63c537` | `EchoRulesTest` | ✅ |
| Rilis 0.6.3 | commit rilis | tag `agentic-ai-v0.6.3`, APK ter-sign | ✅ |

## 0.6.2 (2026-11-28) — transkrip bersih & gesture daftar

Rilis 0.6.2 / versionCode 34 memuat perbaikan transkrip dan gesture daftar. Bukti rilis:
`docs/QA-RELEASE-0.6.2.md`.

| Pekerjaan | PR / commit | Bukti | Status |
|---|---|---|---|
| Output tool tidak menjadi bubble chat | PR #28 (`b6a7a52`) | `EventMapperTest` +3 | ✅ |
| Pin/arsip lewat tekan lama, swipe dihapus | PR #28 (`b6a7a52`) | `ConversationListLiveTest` +1 | ✅ |
| Rilis 0.6.2 | PR rilis | tag `agentic-ai-v0.6.2`, APK ter-sign | ✅ |

## 0.6.1 (2026-11-28) — gelombang 0.7.0 yang sudah di-merge

Rilis 0.6.1 / versionCode 33 memuat seluruh pekerjaan 0.7.0 yang sudah di-merge ke
`main` sampai tag `agentic-ai-v0.6.1` (`9f47d27`). Bukti rilis:
`docs/QA-RELEASE-0.6.1.md`.

| Pekerjaan | PR / commit | Bukti | Status |
|---|---|---|---|
| Branding: splash Android 12 + ikon notifikasi robot | PR #18 (`84bd3e7`) | `values-v31/themes.xml`, `ic_notification.xml` | ✅ |
| Aksesibilitas: kontras `textSecondary` ≥ 4,5:1 + tes regresi | PR #19 (`ab344b9`) | `Palette.kt`, `PaletteTest.kt` | ✅ |
| Dokumentasi & memori 0.7.0 | PR #20 (`a328b43`) | `docs/DOC-CONSISTENCY.md`, README, SECURITY | ✅ |
| Layar aman + pratinjau notifikasi teredaksi | PR #21 (`a502087`) | `PrivacyPrefs`, `FLAG_SECURE`, tes | ✅ |
| Keandalan: outbox, reconnect, unggah, kuota, status agen | PR #22 (`ff86e76`) | `OutboxStore`, `RateLimitParser`, tes | ✅ |
| Pin/arsip data lokal | PR #23 (`dda7160`) | `ConversationRepositoryTest` | ✅ |
| UI 0.7.0: arah panah, pencarian, setelan, pratinjau, pemisah | PR #24 (`a2232fe`) | tes UI | ✅ |
| T2 Wave 2: setelan, layout dua panel, pin/arsip UI, panel progres, hapus pesan, a11y | PR #25 (`e30d76f`) | 392 tes, ktlint/detekt/lint/R8 | ✅ |
| Rilis 0.6.1 | PR #26 (`93c7495`) | tag `agentic-ai-v0.6.1`, APK ter-sign | ✅ |

### Sisa 0.7.0 yang belum selesai

- ⏳ **Daftar 33 tugas 0.7.0 belum ada di repo.** Butirnya tidak bisa dipetakan
  satu per satu; yang bisa diverifikasi hanya tabel pekerjaan di atas.
- ✅ **OPEN-08** — ditutup 0.6.3 (`4232af3`): resume berhenti setelah pindah percakapan,
  diuji black-box.
- ✅ **OPEN-10** — ditutup 0.6.3 (`4232af3`): `count()` mengabaikan echo optimistis dan
  auto-load berhenti bila tidak ada pesan baru.
- ⏳ **Uji perangkat fisik** untuk 0.6.1 belum dilakukan.
- ⏳ **Pengukuran cakupan 0.6.1** (kover) belum dijalankan; angka terakhir yang
  tercatat masih 0.5.7 (baris 82,57% / cabang 52,35%).

## 0.6.0 (2026-11-27) — pengalaman chat & keandalan

**Selesai**
- ✅ Rename judul tersinkron ke server via `PATCH /api/v1/app-conversations/{id}`.
- ✅ Markdown: tebal, kode inline, tautan, blok kode berpagar + tombol salin.
- ✅ Pencarian daftar percakapan dan pencarian pesan di dalam chat.
- ✅ Tombol ke pesan terbaru + badge pesan baru.
- ✅ Auto-refresh tidak memutar indikator tarik-segarkan.
- ✅ Kompresi gambar (maks 1.600 px, JPEG 85) + thumbnail composer.
- ✅ Aksi pesan: salin, kutip, bagikan.
- ✅ Hapus semua percakapan lewat tekan lama + konfirmasi.
- ✅ Logo mark di header, versi aplikasi di setelan.

**Kandidat 0.7.0 — semuanya selesai di 0.6.1**
- ✅ Pin/arsip percakapan dan filter arsip — PR #23 + #25.
- ✅ Tata letak tablet/foldable dua panel — PR #25.
- ✅ Indikator kuota/rate-limit dari server — PR #22 + #25.
- ✅ Tema terang/gelap dan ukuran font sebagai preferensi eksplisit — PR #25.
- ✅ Layar privasi saat app di background (`FLAG_SECURE` sebagai opsi) — PR #21.
- ✅ Hapus pesan lokal per pesan — PR #25.
- ✅ Outbox otomatis saat koneksi kembali — PR #22 + #25.

## 0.5.7 (2026-11-27) — umpan balik uji perangkat

**Selesai**
- ✅ HTML/XML mentah (`<html>`, `</webpage_content>`, `</content>`) disanitasi; gambar
  `<img src|data-src>` diekstrak dan ditampilkan; blok kode berpagar tetap utuh.
- ✅ Balasan agen dengan `llm_message.content` berupa string/teks root tidak lagi hilang
  setelah chip aktivitas; header "sedang menulis…" ikut selesai.
- ✅ Penalaran menjadi chip satu baris + bottom sheet; tidak auto-buka.
- ✅ Caret streaming `▍` dihapus.
- ✅ Flicker scroll: baris tidak dibangun ulang per token, `contentType` per jenis baris,
  auto-scroll hanya bila perlu, request gambar diingat.
- ✅ Tombol **Gambar** langsung membuka photo picker; **Berkas** untuk dokumen.

**Bukti:** 322 tes unit (0 gagal), kover baris 82,57% / cabang 52,35%, lint 0 error/56 warning,
ktlint+detekt+kover+SBOM+assembleDebug hijau.

## Sisa audit 2026-11-25 (OPEN-xx)

Status per temuan ada di `docs/AUDIT-2026-11-25.md` §B dan bukti/uji balik di §E.

**Selesai di 0.5.6**
- ✅ OPEN-01 — kursor disegel sekali per halaman/burst, bukan per pesan (T3, `c28e8bf`).
- ✅ OPEN-03 — backoff soket kembali ke 1 detik setelah sesi terbuka (T3, `c28e8bf`).
- ✅ OPEN-04 — buffer soket dibatasi 256 frame + fallback REST (T3, `876403d`).
- ✅ OPEN-09 — 429 `Retry-After` + ETag `If-None-Match` (T3, `876403d`).
- ✅ OPEN-11 — id percakapan dari intent divalidasi terhadap milik akun (T5, `86afdad`).

**Terverifikasi tanpa perubahan kode produksi (§E)**
- ✅ OPEN-02 (B-2) — satu 401 hanya satu probe `/users/me`; 401 kedua baru logout.
- ✅ OPEN-05 (B-5) — id notifikasi per percakapan.
- ✅ OPEN-06 (B-6) — label tanggal dihitung; kini satu pemisah per hari transkrip.
- ✅ OPEN-07 (B-7) — "sesi baru" dari field `conversationGone`, bukan teks banner.
- ✅ OPEN-12 (B-12) — kegagalan start FGS menghasilkan banner.

**Sisa yang belum dikerjakan**
- ✅ OPEN-08 — ditutup 0.6.3 (`4232af3`).
- ✅ OPEN-10 — ditutup 0.6.3 (`4232af3`).

## Bug terkonfirmasi

### B-007 — Gambar `data:` URI dari agen tidak tampil di aplikasi

**Status:** ✅ selesai 2026-11-24. `DataUriFetcher.Factory` sekarang didaftarkan untuk
`Uri`; tes integrasi menjalankan `ImageLoader` Coil nyata dan menegaskan bitmap 2×2.
Markdown `![alt](https://…)` diekstrak menjadi gambar dan dibuang dari teks. Sisa: uji
manual di perangkat API 26+ dengan gambar `file_editor` dan HTTPS.

**Reproduksi:**
1. Agen mengirim gambar lewat `file_editor` (`ObservationEvent` dengan content part
   `{"type":"image","image_urls":["data:image/png;base64,..."]}`).
2. Aplikasi menampilkan teks observasi lalu placeholder **"Gambar tidak dapat dimuat"**.
3. URL HTTPS yang sama dibuka di browser menampilkan gambar normal.

**Bukti primer (2026-11-26):**
- Event `ObservationEvent` id `7ff71b65-6c33-4dfc-8d21-8e6d783ea858`, tool `file_editor`,
  timestamp `2026-11-26T23:42:17.845777`.
- `image_urls[0]` adalah data URI valid sepanjang **6.746 karakter**; setelah didekode
  menghasilkan PNG **5.043 byte, 800×450, color type 2**, sha256
  `e2416937a773e636ba40729768dcef07ebbb2fe6757e33ce605123d2ea185041`.
- File yang sama disajikan di
  `https://work-1-befhdlonbaczodto.prod-runtime.all-hands.dev/agentic-ai-0.5.2-test.png`
  dan tampil di browser (HTTP 200, `image/png`, 5.043 byte).
- Jadi server, TLS, dan payload gambar sehat; kegagalan ada di jalur decode/render klien.

**Dugaan akar masalah (urut prioritas):**
1. `DataUriFetcher.Factory` didaftarkan sebagai `Fetcher.Factory<String>`, tetapi Coil 2
   memetakan `String` menjadi `Uri` sebelum memilih fetcher. Akibatnya factory tidak pernah
   dipanggil dan `data:` jatuh ke fetcher `Uri`/HTTP yang tidak mendukung skema `data:`.
   Kandidat perbaikan: daftarkan factory untuk `Uri`, atau tambahkan `Mapper` yang
   mempertahankan `data:` sebagai `String`, lalu buktikan lewat pipeline `ImageLoader`
   sungguhan (bukan hanya instansiasi `DataUriFetcher` langsung).
2. Versi aplikasi di perangkat mungkin lebih lama dari 0.5.2. Langkah triage pertama:
   pastikan `versionName`/`versionCode` yang terpasang (0.5.2 = 26) sebelum mengubah kode.
3. Pesan agen yang berisi markdown `![alt](https://...)` saat ini tampil sebagai teks mentah,
   bukan gambar. Ini masalah terpisah: `EventMapper.imageUrls()` hanya membaca content part
   `type:image`, tidak mem-parsing markdown.

**Kriteria penerimaan:**
- Event dengan content part `type:image` dan data URI PNG valid benar-benar merender bitmap
  di perangkat API 26+; bukan placeholder error.
- Ada tes integrasi yang menjalankan `ImageLoader` Coil nyata dengan `DataUriFetcher`
  terpasang, memakai PNG data URI kecil, dan menegaskan hasil sukses. Tes lama yang hanya
  memanggil `DataUriFetcher(...).fetch()` tidak cukup karena melewati pemilihan fetcher Coil.
- Gambar HTTP(S) tetap berfungsi; `X-Session-API-Key` tetap hanya dikirim ke host percakapan.
- Markdown image di teks agen dirender sebagai gambar **atau** dijadikan tautan yang bisa
  diketuk; tidak ada markdown mentah yang bocor ke UI.
- Uji manual di perangkat dengan gambar `file_editor` dan gambar HTTPS yang di-host.

### B-008 — Tampilkan isi penalaran agen ("Thinking") di transcript

**Status:** ✅ selesai 2026-11-24. Baris `THINKING` tampil sebagai blok terpisah,
collapsible (default terbuka), memakai `rememberSaveable` per item; isi diredaksi
dengan `Redact` dan dibatasi 4.000 karakter. Tes Compose mencakup buka/tutup dan
penempatan bersama chip aktivitas.

**Konteks:**
- Payload `MessageEvent` membawa penalaran agen di `reasoning_content`, `thinking_blocks[]`,
  atau content part `type:thinking`. `EventMapper.reasoningText()` sudah membacanya dan
  `ConversationRepository` menyimpannya sebagai `ChatMessage(kind = THINKING)`.
- `ChatScreen` sengaja membuang baris `THINKING` dari transcript
  (`if (... kind == MessageKind.THINKING) return@forEach`), jadi penalaran hanya tersimpan
  untuk diagnostik dan tidak terlihat.
- Pemilik meminta isi payload yang ditandai (blok **Thinking**) ditampilkan agar chat tidak
  terasa kosong/sepi.

**Pertanyaan yang harus dijawab sebelum implementasi:**
1. Bentuk tampilan: blok **"Thinking"** yang bisa dibuka/tutup, atau teks penuh inline?
   Kalau collapsible, default terbuka atau tertutup?
2. Cakupan: hanya penalaran terbaru, atau semua penalaran di riwayat? Tampilkan selalu,
   atau hanya saat tidak ada teks jawaban final?
3. Apakah perlu toggle di Pengaturan (mis. "Tampilkan penalaran agen"), dan default-nya
   aktif atau nonaktif?
4. Batas panjang/redaksi: penalaran bisa memuat data sensitif. Perlu batas karakter,
   redaksi, atau hanya ditampilkan saat mode debug?

**Kriteria penerimaan (draf, menunggu jawaban):**
- Baris `THINKING` muncul sebagai blok terpisah di transcript, tidak tercampur bubble
  pengguna/agen dan tidak menduplikasi chip aktivitas.
- Bisa dibuka/tutup dengan aksesibilitas yang benar; status buka/tutup stabil saat scroll.
- Tidak ada kebocoran data sensitif di luar kebijakan yang dipilih pemilik.
- Tes mapper/repository/Compose diperbarui; uji manual di perangkat.

### B-009 — Ikon attachment di composer seperti versi web

**Status:** ✅ selesai 2026-11-24. Composer punya tombol paperclip aksesibel, SAF
multi-pilih, chip + thumbnail + hapus. Batas: 5 lampiran, 3 MB per berkas, 8 MB total;
nama disanitasi. Gambar dikirim sebagai content part `image` (data URI); berkas diunggah
ke `POST /api/file/upload?path=…` lalu direferensikan lewat teks. Tes: `AttachmentReaderTest`,
`ApiClientTest` (multipart + data URI), `ConversationRepositoryTest` (jalur gambar), Compose.

**Konteks:**
- Composer web punya tombol `+` / “Add Files and Images” untuk melampirkan berkas dan gambar.
- Composer Android saat ini hanya punya kolom teks, mikrofon, dan tombol kirim; belum ada
  jalur lampiran.

**Ruang lingkup yang diusulkan:**
- Tambahkan ikon attachment (paperclip/plus) di kiri composer dengan label aksesibilitas,
  membuka pemilih berkas/gambar sistem (SAF), mendukung pilih banyak, pratinjau chip,
  dan tombol hapus sebelum kirim.
- Riset dan pakai endpoint/flow upload yang sama dengan web; tangani progres, retry, batal,
  dan pesan error yang jelas.
- Batas ukuran/MIME, sanitasi nama berkas, izin URI sementara, pembersihan berkas temp,
  dan kebijakan privasi (mis. EXIF) harus ditetapkan sebelum implementasi.
- Tampilan lampiran di bubble dapat memakai jalur gambar yang sudah ada; jika server
  mengembalikan `data:` URI, perbaikan B-007 mungkin menjadi dependensi.

**Pertanyaan terbuka:**
1. Hanya gambar, atau semua jenis berkas?
2. Batas ukuran dan jumlah lampiran per pesan?
3. Kirim lampiran langsung, atau tunggu tombol kirim bersama teks?

**Kriteria penerimaan (draf):**
- Ikon terlihat dan bisa diakses; memilih gambar menampilkan pratinjau dan bisa dihapus.
- Kirim berhasil, agen menerima lampiran, dan bubble menampilkan hasilnya.
- Batal/izin ditolak/berkas terlalu besar tidak membuat aplikasi crash.
- Ada tes UI + tes jalur upload; tidak ada regresi pada composer teks.

### B-010 — Pindahkan cuplikan aktivitas tepat di bawah aktivitas agen

**Status:** ✅ selesai 2026-11-24. Detail aktivitas terakhir tampil maksimal 2 baris
tepat di bawah chip; dialog lengkap tetap tersedia. Tes Compose menegaskan cuplikan
muncul sebelum dialog dibuka dan tetap ada setelah dialog ditutup.

**Konteks:**
- Di transcript, satu run aktivitas diringkas menjadi `ActivityChip`
  (mis. “7 aktivitas · …”); rincian tiap aktivitas hanya terlihat setelah chip diketuk
  dan dialog “Apa yang sedang dilakukan agen” dibuka.
- Di daftar percakapan, `lastActivityDetail` sudah tampil di bawah chip aktivitas.
- Pemilik meminta cuplikan aktivitas dipindahkan tepat di bawah aktivitas agen.

**Pertanyaan yang harus dijawab:**
1. Cuplikan yang dimaksud adalah `ChatMessage.detail` milik aktivitas terakhir saja,
   atau detail setiap baris aktivitas?
2. Tampil permanen di bawah chip, atau hanya saat chip/dialog dibuka?
3. Apakah cuplikan di dialog tetap dipertahankan, atau dipindah seluruhnya?

**Kriteria penerimaan (draf):**
- Cuplikan aktivitas terbaru tampil tepat di bawah chip aktivitas di transcript,
  maksimal 1–2 baris dengan elipsis; tidak menggeser bubble secara mendadak.
- Chip tetap bisa diketuk untuk melihat daftar lengkap.
- Aksesibilitas: urutan baca jelas, kontras memadai, dan tidak ada teks yang terpotong
  tanpa alternatif.
- Tes Compose menegaskan cuplikan muncul di bawah chip yang benar; dialog tetap berfungsi.

## Menunggu keputusan pemilik

1. **Visibilitas repo rilis**: tetap **privat** (keputusan pemilik 2026-11-24). Sejak
   2026-11-26 tautan download **hanya lewat GitHub Releases**; mirror `work-1`/`work-2`
   tidak dipakai lagi. Tautan GitHub meminta login.
2. **Konfirmasi unduhan di perangkat**: **tidak perlu** (keputusan pemilik 2026-11-24).
3. **Tampilan penalaran**: ✅ B-008 (2026-11-24) menampilkan penalaran sebagai blok
   *Thinking* collapsible dan diredaksi. Chip aktivitas tetap meringkas aktivitas alat.
   Menunggu hasil uji pemilik di perangkat.

## Peningatan mutu (bukan bug)

4. `ModifierParameter` (2) — parameter `Modifier` belum jadi parameter opsional pertama di
   `ChatComposer` dan `ChatScreen`.
5. `UseTomlInstead` (3) — tiga string dependensi masih liter di `app/build.gradle.kts`.
6. `IconLauncherShape` (5) — ikon peluncur mengisi seluruh persegi.
7. `UnusedResources` (1) — `R.color.ic_launcher_background` tidak dipakai.
8. `ObsoleteSdkInt` — folder `mipmap-anydpi-v26` berlebihan karena `minSdk = 26`.

## Cakupan tes yang belum ada

9. Tes instrumentasi untuk `ConversationRepository` (soket, retry, 401) — saat ini hanya
   diuji di JVM dengan fake API.
10. Alur end-to-end dengan server OpenHands sungguhan di emulator (butuh token akun).
11. Uji unjuk kerja (WorkManager `SyncWorker`) di perangkat — retry baru diuji lewat
    pembacaan kode, belum ada tes.
12. Uji end-to-end jeda/lanjutkan agen dan badge context terhadap server OpenHands sungguhan;
    saat ini bentuk event `stats`/`full_state` hanya diuji dengan fixture.
13. ✅ Unggah gambar/berkas dari perangkat sudah ada (B-009, 2026-11-24). Sisa: uji
    manual di perangkat untuk SAF, batas ukuran, dan unggah berkas ke sandbox.

## Accessibility (added 2026-11-26)

- TalkBack pass on hardware: transcript reading order, selection sheet, memory preview,
  context badge, pause/resume, dan indikator mengetik.
- Measure `LightPalette`/`DarkPalette` contrast against WCAG AA and adjust the tokens that fail.

## Ditunda ke 0.6.8 (audit Agent Pulse 0.6.6, 2026-11-24)

- Label “Diperbarui” di header pulse tidak menua saat daftar diam; perlu clock yang
  diperbarui berkala tanpa memicu fetch.
- `PulseStatsRow` bisa terpotong pada layar sempit atau font scale besar; perlu layout
  dua baris/flow.
- Balasan agen yang hanya berisi lampiran (tanpa teks) belum menghasilkan preview/unread;
  perlu model preview lampiran dan teks fallback.
