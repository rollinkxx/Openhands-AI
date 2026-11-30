# Agentic AI (sebelumnya Wicara / Rollink Chat)

Klien chat Android untuk agen otonom OpenHands. Satu percakapan per pengguna,
token OpenHands disimpan di perangkat, UI mengikuti perilaku WhatsApp.

- Namespace: `dev.rollink.chat` · applicationId: `rollink.agenticai` · versi **0.7.0** (versionCode 40)
- minSdk 26 (Android 8.0), targetSdk 35
- **Unduhan APK terakhir (0.7.0):**
  https://github.com/rollinkxx/Openhands-AI/releases/download/agentic-ai-v0.7.0/agentic-ai-0.7.0.apk
  (repo privat → perlu login GitHub)
- Ukuran 0.6.7: **1,91 MiB** (2.001.309 byte) · SHA-256
  `28268f442b6786543baabbadb9173e5290d0363fe9c70b957971006de57fdbbe`
- Rilis **0.6.7** juga tersedia sebagai tag `agentic-ai-v0.6.7` (commit `922bf30`); APK dibangun
dari commit tersebut. APK hasil build lokal ada di `app/build/outputs/apk/release/app-release.apk`.
- Rilis **0.7.0** (versionCode 40) tersedia sebagai tag `agentic-ai-v0.7.0` (commit dokumentasi
`bd9a7ed`); APK dibangun dari commit `4b15b47`. Ukuran 2.038.137 byte (1,94 MiB), SHA-256
`bef1eb36ff4d4fd2b5fb146bfb694f0c33a95fe390d71ce79034f55131aeecd9`. Aset diunduh ulang
byte-identik (`cmp`).

## Pasang

```bash
adb install -r app-release.apk
```

Atau salin APK ke HP lalu buka (izinkan "install unknown apps" untuk file manager).
APK hasil build lokal ada di `app/build/outputs/apk/release/app-release.apk`.

Sertifikat penanda tangan (SHA-256):
`CC:D5:39:7B:7E:6E:8C:FB:28:3E:E4:33:C1:54:46:72:9B:80:16:1A:5C:2E:27:F6:C8:FC:06:3E:1C:7C:AD:4A`

Keystore ada di `keystore/rollink-release.jks` **di dalam proyek** (volume `/workspace`
persisten), kredensial di `keystore.properties`. Keduanya masuk `.gitignore`.
**Backup keduanya** — pembaruan APK harus ditandatangani dengan kunci yang sama.

## Pakai

1. Buat token di `app.all-hands.dev` → Settings → API Keys.
2. Buka app → tempel token → **Masuk**. Token diverifikasi ke `/api/v1/users/me`.
3. Tulis pesan. Percakapan pertama dibuat sekali; semua pesan berikutnya memakai
   percakapan yang sama (tidak pernah membuat sesi baru per pesan).
4. Menu ⋮ → Pengaturan: status koneksi, toggle koneksi latar, sinkronkan, keluar.

## Notifikasi saat app ditutup

Mode latar memakai **foreground service** dengan channel `IMPORTANCE_MIN`:
notifikasi senyap, tanpa suara/getar, dan **boleh di-swipe** dari panel notifikasi
selama service tetap hidup (Android 13+). Notifikasi balasan memakai kanal
`replies_v3` dengan nada `notification.mp3` yang sama seperti klien web OpenHands.
Ini yang membuat balasan masuk dalam hitungan detik tanpa server perantara.
Matikan lewat Pengaturan bila tidak ingin
notifikasi permanen; pesan tetap tersinkron saat app dibuka (dan WorkManager
catch-up tiap 15 menit sebagai jaring pengaman).

## Data & keamanan

- Token dan profil disegel AES-GCM 256 dengan kunci Android Keystore
  (alias `rollink.profile.v1`); tidak pernah masuk log, URL, atau backup
  (`allowBackup=false`, `dataExtractionRules` mengecualikan sharedpref & `files/chat`).
- Kredensial WebSocket dikirim sebagai frame `auth` pertama, bukan query string.
- Session key agen hanya dikirim ke URL HTTPS; URL non-HTTPS ditolak sebelum request.
- Hanya HTTPS; `usesCleartextTraffic=false`.
- Riwayat chat disimpan lokal sebagai JSONL di `files/chat/<conversation>.jsonl`,
  maksimum 4000 pesan per percakapan.
- Tidak ada telemetri, tidak ada server pihak ketiga.

## Arsitektur singkat

```
Compose foundation-only UI → ChatViewModel → ConversationRepository
                                   ├── ApiClient (OkHttp + kotlinx.serialization)
                                   ├── SessionSocket (/sockets/session, auth frame, after_seq)
                                   ├── EventStore (JSONL append-only, dedupe by event id)
                                   ├── TokenStore (Keystore AES-GCM + SharedPreferences)
                                   └── ChatService (FGS specialUse) + SyncWorker (15 menit)
```

Detail keputusan: `docs/ADR-001-stack-and-size.md`, `docs/ADR-002-data-and-streaming.md`.
Spesifikasi UI: `docs/UI-SPEC.md`. Daftar periksa konsistensi dokumen:
`docs/DOC-CONSISTENCY.md`.

## Build & verifikasi

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export ANDROID_HOME=$HOME/android-sdk
./scripts/verify.sh          # tes + lint + build debug/release + signature + ukuran
```

Selain itu ada gerbang mutu yang dijalankan CI pada setiap push dan pull request:

```bash
./gradlew ktlintCheck detekt koverVerifyDebug cyclonedxBom   # gaya, analisis statis, cakupan, SBOM
```

Bukti terakhir (gerbang 0.7.0, 2026-11-24): **459 tes unit lulus, 0 gagal, 0 dilewati**
(termasuk Robolectric yang menjalankan `Application`+`MainActivity`, alur repository terhadap
MockWebServer, uji aksesibilitas yang menyusuri pohon semantik, uji `ImageLoader` Coil nyata
untuk `data:` URI, dan uji yang menolak teks UI hardcoded). Cakupan terukur: baris
**83,77%** dan cabang **57,33%** (gerbang 75%); lint **0 error / 82 warning**; ktlint,
detekt (terhadap baseline), dan `koverVerifyDebug` hijau. APK release 0.7.0 ter-sign v2 &
zipalign dan memuat `assets/dexopt/baseline.prof`. Suite Compose/Robolectric berjalan satu
JVM per kelas (`forkEvery = 1`) karena state frame global bocor antar-kelas.

Teks UI utama ada di `app/src/main/res/values/strings.xml`; uji `HardcodedStringTest`
gagal bila ada `text = "..."` baru yang lolos di `ui/`. Label tanggal ("HARI INI"/"KEMARIN")
masih dibentuk di `domain/TranscriptDate` dan belum dapat diterjemahkan.

SHA-256 `app-release.apk` (0.7.0): `bef1eb36ff4d4fd2b5fb146bfb694f0c33a95fe390d71ce79034f55131aeecd9`.
SHA-256 `app-release.apk` (0.6.7): `28268f442b6786543baabbadb9173e5290d0363fe9c70b957971006de57fdbbe`.
SHA-256 `app-release.apk` (0.6.6): `8dcccad3fdfaea81e5b0d14b4fa7c22b971b07d725ab9b48bf887b79dd26dbdf`.
SHA-256 `app-release.apk` (0.6.1): `3e9858ecee0a0d2ebb8ea4dd9732a9eef5409d612b515c934f1f4adc545210ff`.
SHA-256 `app-release.apk` (0.5.7): `7e6b63ab83d5cf3808fa6b8e8ef3badcf3149823886d29a2798a33390b4b262d`.
APK rilis dibangun dari commit `69fd2c1` (tag `agentic-ai-v0.5.7`); metadata VCS di dalam
APK membuat build dari commit lain menghasilkan hash berbeda.
SHA-256 `app-release.apk` (0.5.6): `ddc822a4e8e94aa3669a125b16376f6c347d3459f65d6f0d8e0be996b248d8f5`.
SHA-256 `app-release.apk` (0.5.5): `7d36c1246f6c6436eb55766e11979babe87286042770172773846ed2ac716756`.

## Batasan yang diketahui

- Belum diuji di perangkat fisik dari sisi pengembang. Emulator API 34 berjalan lewat TCG
  (tanpa KVM) dan 11 tes instrumentasi lulus; uji asap manual ada di `docs/SMOKE-TEST.md`.
- TalkBack dan rasio kontras belum diukur; lihat `docs/ACCESSIBILITY.md`.
- Notifikasi latar bergantung pada OEM: sebagian vendor mematikan service; perlu
  whitelist baterai. Fallback: polling saat app dibuka + catch-up 15 menit.
- Belum ada: balasan suara, multi-akun, tema kustom, i18n selain Indonesia.
  (Lampiran berkas/gambar dari perangkat: satu tombol lampiran (paperclip) membuka menu
  **Gambar** — photo picker multi-pilih — dan **Berkas** — pemilih dokumen; maksimal
  5 lampiran, 3 MB per berkas, 8 MB total; berkas diunggah ke sandbox lewat
  `POST /api/file/upload`.)
- `Sesi baru` di Pengaturan membuat percakapan baru secara sadar; riwayat lama
  tetap tersimpan di perangkat tetapi tidak lagi ditampilkan.
- Pemuatan awal melakukan backfill hingga 20 halaman × 60 event (≈1.200 event) dan tampilan
  awal memuat 1.500 pesan terakhir dari penyimpanan lokal; menggulir ke atas memuat blok
  1.500 pesan berikutnya secara otomatis (baris "muat pesan lama" tetap ada). Rantai
  auto-load bisa berhenti bila blok berikutnya kosong atau seluruh isinya sudah tampil
  (duplikat), dan belum ada penelusuran ke halaman server yang lebih lama dari batas backfill.

## Riwayat perbaikan
**0.7.0** — onboarding, Agent Pulse yang bisa ditindaklanjuti, dan stabilisasi tes:
- **Onboarding sebelum login.** Layar awal menjelaskan produk dan batas privasi sebelum token
  diminta; alur login tetap sama setelahnya.
- **Pulse fokus.** Filter status di daftar (bekerja, menunggu Anda, gagal, dijeda), header
  bermerek, dan lembar ringkasan yang bisa dibuka untuk melihat tugas yang perlu tindakan.
- **Aksesibilitas.** Skala font sistem dihormati di seluruh tema; kontrol pulse punya label
  dan `stateDescription`; titik status tidak lagi beranimasi tanpa henti.
- **Balapan navigasi.** `showList()` memagari pemuatan riwayat yang terlambat, sehingga
  menekan kembali saat percakapan masih dimuat tidak membuka ulang layar chat.
- **Kualitas.** 459 tes unit hijau, 0 gagal; ktlint + detekt + Android lint + R8 release hijau.
  APK v2-signed, versionCode 40; rilis GitHub `agentic-ai-v0.7.0`.

**0.6.7** — perbaikan audit Agent Pulse 0.6.6 (F1–F9, F11):
- **Sesi tidak bocor.** Epoch sesi membatalkan job daftar, pulse, dan soket saat logout/login;
  respons terlambat dari akun lama tidak bisa menghidupkan kembali daftar.
- **Status baca stabil.** Unread dan backoff memakai timestamp server; preview dan unread hanya
  berasal dari balasan agen, bukan pesan sendiri; membuka percakapan menandai baca secara idempoten.
- **Pulse tidak diam.** Wake foreground dan retry cepat saat kunci daftar sibuk; cursor direset
  saat login. Daftar memakai `distinctBy(id)`, prune hanya dari daftar lengkap, dan guard dua
  respons kosong berturut-turut.
- **Aksesibilitas & repo.** `stateDescription` status agen, `contentDescription` titik unread,
  badge repo GitHub di daftar, dan “Tanpa repo” di header.
- **Kualitas.** 437 tes unit hijau, ktlint + detekt + Android lint + R8 release hijau.
  APK v2-signed, versionCode 39; rilis GitHub `agentic-ai-v0.6.7`.

**0.6.6** — Agent Pulse: status hidup tiap percakapan di daftar:
- **Header ringkasan.** Satu baris di atas daftar menghitung agen yang bekerja, menunggu
  Anda, gagal, dijeda, dan selesai; warna titik mengikuti keadaan paling mendesak. Waktu
  sinkron terakhir ikut tampil.
- **Ring & badge per baris.** Avatar memakai ring status (bekerja, menunggu, perlu Anda,
  dijeda, bermasalah); baris yang perlu tindakan atau gagal mendapat badge teks. Sandbox
  yang dijeda menang atas status eksekusi lama, jadi baris tidak terus terlihat hijau.
- **Bagian Perlu Anda.** Percakapan yang menunggu konfirmasi atau macet dipindah ke bagian
  paling atas, di atas "Semua percakapan".
- **Balasan baru.** Balasan agen yang tiba setelah percakapan terakhir dibaca menampilkan
  titik belum dibaca; membuka percakapan menghapusnya. Saat pengguna sedang di dalam chat,
  balasan untuk percakapan itu tidak ditandai belum dibaca.
- **Sinkronisasi inkremental.** Daftar memakai `updated_at__gte` + `sort_order=UPDATED_AT_DESC`
  dan membaca semua halaman jendela itu (maksimal 20 halaman), sehingga akun sibuk tidak
  melewatkan pembaruan lama.
  Hanya baris yang `updated_at`-nya bergerak yang meminta pesan terbaru (maksimal 12 permintaan
  paralel per pulse).
- **Kualitas.** 421 tes unit hijau, ktlint + detekt + Android lint + R8 release hijau.
  APK v2-signed, versionCode 38; rilis GitHub `agentic-ai-v0.6.6`.

**0.6.5** — nada notifikasi balasan sama dengan versi web:
- **Nada mengikuti klien web.** `notification.mp3` dari OpenHands dibundel sebagai
  `res/raw/web_notification.mp3` dan dipasang pada kanal `replies_v3` dengan
  `AudioAttributes` notifikasi; kanal lama `replies`/`replies_v2` dihapus agar tidak
  ada dua kanal balasan di Setelan.
- **Kanal baru memaksa nada berlaku.** Android membekukan nada kanal setelah dibuat,
  jadi `replies_v3` diperlukan agar perubahan ini terdengar pada instalasi lama.
- **Kualitas.** 411 tes unit hijau, ktlint + detekt + Android lint + R8 release hijau.
  APK v2-signed, versionCode 37. Atribusi nada ada di `NOTICE`.

**0.6.4** — notifikasi balasan agen saat aplikasi di latar (belum diuji di perangkat fisik):
- **Notifikasi tidak lagi kosong saat aplikasi ditinggalkan.** Layanan koneksi latar
  dimulai dari `onPause`, bukan `onStop`; Android 12+ menolak start dari `onStop`.
  Bila pabrikan tetap menolak, layanan dipertahankan dari `onResume` sebagai fallback.
- **Status "foreground" memakai `onResume`/`onPause`.** Layar mati atau tertutup
  dianggap latar, sehingga balasan tidak lagi dianggap sudah dibaca.
- **Izin notifikasi yang ditolak dilaporkan.** Banner menunjuk ke Setelan; status izin
  dan kanal balasan terlihat di Pengaturan → Tentang.
- **Kualitas.** 411 tes unit hijau, ktlint + detekt + Android lint + R8 release hijau.
  APK v2-signed, versionCode 36.

**0.6.3** — reliabilitas, keamanan, dan status yang jujur (belum diuji di perangkat fisik):
- **Header tidak lagi bilang "ada masalah" saat agen bekerja.** Status eksekusi lama
  (`error`) dibersihkan oleh event tool berikutnya; header dan panel progres kini
  membaca fakta yang sama.
- **Riwayat tidak macet.** `EventStore.count()` hanya menghitung baris yang tampil, dan
  pemuatan pesan lama berhenti bila tidak ada pesan baru, sehingga tombol "muat pesan
  lama" tidak berputar tanpa hasil.
- **Sinkronisasi tahan proses mati.** `SyncWorker` mengulang kegagalan sementara dan
  diuji untuk sukses/gagal; resume berhenti polling setelah pengguna membuka percakapan lain.
- **Keamanan.** `PendingIntent` notifikasi memakai data URI unik per percakapan; CI
  menjalankan gerbang rahasia deterministik.
- **Performa.** Pencocokan echo di transkrip 1.500 pesan berubah dari O(n²) menjadi O(n).
- **Kualitas.** 408 tes unit hijau, ktlint + detekt + Android lint + R8 release hijau.
  APK v2-signed, zipalign, versionCode 35.

**0.6.2** — transkrip bersih dan gesture daftar yang aman (belum diuji di perangkat fisik):
- **Output tool tidak lagi menjadi bubble.** `ObservationEvent` hanya menampilkan image
  part eksplisit; teks terminal, body PR, dan badge Markdown di dalam log tidak masuk
  transkrip. Detail mentah tetap tersedia lewat aktivitas.
- **Pin/arsip lewat tekan lama.** Swipe dihapus agar tidak bentrok dengan scroll; tekan
  lama membuka action sheet, dengan haptic feedback dan custom action TalkBack.
- **Kualitas.** 395 tes unit hijau, ktlint + detekt + Android lint + R8 release hijau.
  APK v2-signed, zipalign, versionCode 34.

**0.6.1** — gelombang UI/UX, privasi, dan aksesibilitas (belum diuji di perangkat fisik):
- **Setelan lengkap.** Sakelar layar aman dan pratinjau notifikasi, pilihan tema
  (sistem/terang/gelap), skala teks, info endpoint server, ukuran cache, dan tombol
  bersihkan cache. Perubahan tema/skala menerapkan ulang activity agar konsisten.
- **Tata letak tablet/foldable.** Dua panel (daftar + chat) pada lebar >= 840dp; panel
  kanan menampilkan ajakan memilih percakapan saat belum ada yang dibuka.
- **Pin & arsip.** Tekan lama baris untuk membuka aksi pin/arsip (swipe dihapus agar
  tidak bentrok dengan scroll), filter Aktif/Arsip, indikator pin, dan aksi yang sama
  tersedia sebagai custom action TalkBack.
- **Status agen & antrean.** Panel progres agen, progres unggah dengan batal, batas kuota,
  dan jumlah pesan outbox yang menunggu koneksi.
- **Aksi pesan.** Hapus pesan lokal yang belum terkirim dari bottom sheet pesan.
- **Aksesibilitas & lokalisasi.** Label klik/tekan-lama, pemisah tanggal dari resource,
  dan format tanggal mengikuti locale perangkat.
- **Kualitas.** 392 tes unit hijau, ktlint + detekt + Android lint + R8 release hijau.
  APK v2-signed, zipalign, versionCode 33.

**0.6.0** — gelombang pengalaman chat & keandalan (belum diuji di perangkat fisik):
- **Judul percakapan tersinkron ke web.** Rename kini optimistis di perangkat lalu
  `PATCH /api/v1/app-conversations/{id}`; kegagalan jaringan menampilkan banner dan
  judul lokal tetap tersimpan.
- **Markdown & blok kode.** Bubble merender tebal, kode inline, tautan, dan blok berpagar
  dengan label bahasa serta tombol salin; teks streaming yang belum tertutup tetap tampil.
- **Pencarian.** Daftar percakapan punya pencarian judul/preview; header chat punya
  pencarian pesan yang melompat ke posisi pesan.
- **Tombol ke pesan terbaru.** FAB muncul saat pembaca menggulir ke atas, dengan badge
  jumlah pesan baru; tidak muncul saat sudah di dasar.
- **Refresh senyap.** Auto-refresh tidak lagi memutar indikator tarik-segarkan; indikator
  hanya untuk tarik manual.
- **Lampiran gambar.** Foto dikompres ke sisi maksimum 1.600 px / JPEG 85 sebelum upload,
  dengan thumbnail pratinjau dan batas ukuran yang sama.
- **Satu tombol lampiran.** Ikon gambar dan penjepit yang terpisah digabung menjadi satu
  tombol paperclip dengan menu **Gambar**/**Berkas**, agar kolom teks tetap lebar di layar
  kecil.
- **Aksi pesan.** Bottom sheet pesan menambah Kutip dan Bagikan selain Salin semua.
- **Hapus semua percakapan.** Tekan lama satu percakapan untuk menghapus seluruh riwayat
  dengan dialog konfirmasi; mode pilih massal tetap tersedia.
- **Identitas visual.** Header memakai logo mark chat + wordmark "Agentic AI".
- **Setelan.** Dialog setelan menampilkan versi aplikasi dan kode build.
- **Kualitas.** 326 tes unit hijau, ktlint + detekt + Android lint + kover + R8 release
  hijau. APK v2-signed, zipalign, versionCode 32.

**0.5.7** — perbaikan umpan balik uji perangkat (belum diuji di perangkat fisik):
- **HTML/XML mentah tidak lagi tampil.** Transkrip tidak lagi membocorkan tag seperti
  `<html><body></body></html>`, `</webpage_content>`, atau `</content>`. Sanitizer membuang
  `script`/`style`, komentar, deklarasi, tag blok/penutup, dan mendekode entitas; blok kode
  berpagar tetap utuh dan `1 < 2` tidak dianggap tag.
- **Gambar dari HTML tampil.** `<img src>`/`<img data-src>` (kutip ganda, tunggal, atau tanpa
  kutip) diekstrak menjadi lampiran gambar, bukan teks mentah; `data-src` menang atas `src`.
- **Balasan agen tidak hilang setelah aktivitas.** `MessageEvent` final dengan
  `llm_message.content` berupa string (atau teks di root `content`/`text`/`message`/
  `extended_content`) kini dipetakan menjadi bubble. Ini juga menutup header
  "sedang menulis…" yang menggantung setelah chip aktivitas.
- **Penalaran rapi.** Penalaran menjadi chip satu baris ("Penalaran · N langkah") yang
  membuka bottom sheet berisi teks lengkap (redaksi, batas 4.000 karakter, scroll, salin);
  tidak pernah terbuka otomatis.
- **Caret streaming dihapus.** Bubble streaming tidak lagi menambahkan karakter `▍`.
- **Scroll tidak berkedip.** Baris transkrip hanya dibangun ulang saat daftar pesan berubah
  (bukan setiap token), `contentType` dipasang per jenis baris, dan auto-scroll hanya
  dilakukan bila baris terbaru keluar dari layar; request gambar diingat agar tidak restart.
- **Galeri langsung.** Composer punya tombol **Gambar** yang langsung membuka photo picker
  multi-pilih (fallback `image/*`) dan tombol **Berkas** untuk dokumen. Batas 5 lampiran,
  3 MB per berkas, 8 MB total tetap berlaku.

Bukti 0.5.7: 322 tes unit (0 gagal), cakupan baris 82,57% / cabang 52,35%, lint 0 error/56
warning, ktlint+detekt+kover+SBOM+assembleDebug hijau.

**0.5.6** — gelombang perbaikan setelah 0.5.5 (belum diuji di perangkat fisik):
- **B-4** buffer soket dibatasi 256 frame; luapan membuang frame lalu memicu sinkronisasi REST
  sehingga pesan `durable` tetap masuk, dan frame `sync` berjalan di job terpisah, bukan di
  consumer.
- **B-9** `events` menghormati 429 `Retry-After` (delta-detik atau HTTP-date, maksimal 2
  percobaan, bisa dibatalkan) dan memakai ETag `If-None-Match` (304 = halaman kosong, bukan
  error); 401 tidak pernah diulang.
- **B-8** percakapan baru yang selesai disiapkan tidak lagi mencuri layar bila pengguna sudah
  pindah; percakapan tetap masuk daftar dengan banner, `activeConversationId` dibiarkan.
- **OPEN-01/03** kursor disegel sekali per halaman/burst (bukan per pesan) dan backoff soket
  kembali ke 1 detik setelah sesi terbuka.
- **OPEN-11** id percakapan dari intent divalidasi terhadap percakapan milik akun, termasuk
  saat daftar masih kosong (aturan murni `domain/ConversationAccess`).
- **B-2/B-7/B-11/B-12** diverifikasi ulang dengan tes tanpa perubahan kode produksi: satu 401
  hanya memicu satu probe `/users/me`, tombol "sesi baru" memakai field `conversationGone`,
  id intent tetap divalidasi, dan kegagalan start FGS menghasilkan banner. Rincian + uji balik:
  `docs/AUDIT-2026-11-25.md` §E.
- Transkrip memakai **satu pemisah tanggal per hari** ("HARI INI", "KEMARIN", tanggal) dan
  **memuat pesan lama otomatis** saat menggulir ke atas.
- **Bagikan teks** dari aplikasi lain menjadi draf composer (dipangkas 20.000 karakter,
  digabung dengan draf, tidak pernah terkirim otomatis) dan baru dibaca saat activity dibuat
  baru, sehingga rotasi/pemulihan proses tidak menduplikasi teks.

Batasan 0.5.6: auto-load bisa berhenti bila blok berikutnya kosong atau duplikat; fallback
`SyncWorker` belum ber-tes (butuh `work-testing`); belum ada uji di perangkat fisik.
Bukti: 294 tes unit (0 gagal), cakupan baris 82,56% / cabang 52,35%, lint 0 error/56 warning,
ktlint+detekt+kover hijau (gerbang 2026-11-27). APK 0.5.6 ter-sign v2, zipalign, dan
memuat baseline profile (SHA-256 di atas).

**0.5.5** — memperbaiki force close `java.lang.IllegalArgumentException: unexpected host` di
`okhttp3.HttpUrl$Builder.host` yang muncul saat OkHttp 4.12 memvalidasi ulang host di thread
dispatcher asinkron (jalur gambar Coil dan WebSocket). URL gambar/WebSocket kini divalidasi
sebelum mencapai OkHttp: `ImageUrls.resolveOrNull` menolak host tak valid dan menampilkan
placeholder "Gambar tidak dapat dimuat", `SessionSocket` memakai `HttpUrl` builder, dan
`HttpDispatchers` memasang dispatcher logging di Coil + `ApiClient` agar kegagalan asinkron
dicatat, bukan mematikan proses. Bukti: 242 tes unit (0 gagal), ktlint/detekt bersih, cakupan
baris 82,57% / cabang 52,35%, lint 0 error/56 warning, APK release ter-sign v2 + zipalign.
Regresi terbukti: tes host malformed gagal pada implementasi lama (ImageUrls 2, SessionSocket 1),
lalu hijau setelah patch.

Setelah 0.5.5: semua perbaikan yang di-merge pasca-0.5.5 (OPEN-01/03, OPEN-11, B-4/B-8/B-9)
sudah masuk 0.5.6. Status lengkap tiap temuan audit 2026-11-25 — termasuk verifikasi B-2/B-5/
B-6/B-7/B-11/B-12 — ada di `docs/AUDIT-2026-11-25.md` §B dan §E. Sisa pekerjaan yang belum
dikerjakan: OPEN-08 dan OPEN-10 (lihat `docs/BACKLOG.md`).

**0.5.4** — daftar tugas agen (`task_tracker`) tampil sebagai kartu dengan status dan progres;
satu event yang membawa jawaban sekaligus penalaran kini menampilkan keduanya, bukan membuang
Thinking. Daftar percakapan membaca semua halaman server dan hanya memangkas baris yang sudah
pernah terlihat di server, jadi percakapan yang dihapus di Web benar-benar hilang tanpa
menghapus percakapan baru yang belum terindeks. Detail aktivitas dibungkus kartu, gambar kecil
tidak lagi direntangkan, teks tebal/kode inline dirender tanpa penanda Markdown, dan daftar
punya pull-to-refresh + waktu sinkron terakhir. Bukti: 236 tes unit (0 gagal), ktlint/detekt
bersih, cakupan baris 82,2% / cabang 52,1%, lint 0 error/56 warning, APK release ter-sign v2 +
zipalign.

**0.5.3** — gambar `data:` URI dari agen benar-benar tampil: fetcher Coil didaftarkan untuk
`Uri`, markdown `![alt](https://…)` diekstrak menjadi gambar, dan tes integrasi menjalankan
`ImageLoader` Coil nyata. Penalaran agen tampil sebagai blok *Thinking* collapsible yang
diredaksi. Composer mendapat paperclip dengan SAF multi-pilih, pratinjau, hapus, batas
5 lampiran / 3 MB per berkas / 8 MB total, serta jalur unggah berkas ke sandbox. Cuplikan
aktivitas terakhir tampil di bawah chip tanpa menghilangkan dialog lengkap. Bukti: 224 tes
unit (0 gagal), ktlint/detekt bersih, cakupan baris 81,6%, lint 0 error/51 warning, APK
release ter-sign v2 + zipalign. Verifikasi manual di perangkat fisik masih tertunda.

**0.5.2** — percakapan baru kini benar-benar dibuat baru: klien tidak lagi mengirim
`conversation_id` acak yang membuat server mencari percakapan lama, sehingga tombol
"Percakapan baru" tidak gagal. Streaming percakapan lama tetap hidup sampai percakapan
baru siap, jadi kegagalan awal tidak memutus sinkronisasi. Daftar percakapan memakai
ikon aksesibel alih-alih teks "Pilih", latar seleksi hanya muncul saat mode pilih,
menampilkan cuplikan aktivitas terakhir, dan menghapus banyak percakapan dengan urutan
yang aman (percakapan aktif terakhir). Dialog salin pesan tidak lagi memakai kotak teks
yang bisa disunting. Bukti: 210 tes unit (0 gagal), ktlint/detekt bersih, cakupan baris
82,6%, lint 0 error/51 warning, APK release ter-sign v2 + zipalign.

**0.5.1** — percobaan menampilkan gambar `data:` URI dari agen: `DataUriFetcher` dengan
batas payload 8 MiB dan area bitmap 16 MP; kredensial sesi hanya dikirim ke host percakapan.
Namun di perangkat gambar masih menampilkan "Gambar tidak dapat dimuat" (B-007).
Daftar percakapan mendapat mode pilih, pilih semua/batal, hapus banyak dengan konfirmasi,
dan pelaporan kegagalan parsial. Dialog pengaturan dipadatkan, indikator mengetik
diekstrak menjadi komponen bersama, ikon peluncur diperbarui, dan tes optimistic-send
yang flaky diperbaiki. Bukti: 207 tes unit (0 gagal), 11 tes instrumentasi di emulator
API 34 (0 gagal), ktlint/detekt bersih, cakupan baris 82,5%, lint 0 error/51 warning,
APK release ter-sign v2 + zipalign.

**0.5.0** — UI chat ditingkatkan: gambar dari agen tampil inline (Coil) dan bisa dibuka
layar penuh; header baru dengan avatar warna per percakapan, indikator mengetik, tombol
jeda/lanjutkan agen, dan badge context window yang bisa diketuk; tautan di pesan bisa
diketuk; daftar percakapan menampilkan chip aktivitas terakhir dan avatar berwarna;
streaming tidak lagi memaksa gulir ke bawah saat pengguna sedang membaca riwayat.
Kredensial sesi agen tidak pernah dikirim ke URL non-HTTPS. Bukti: 189 tes unit
(0 gagal), ktlint/detekt bersih, cakupan baris 81,7%, lint 0 error, APK release
ter-sign v2 + zipalign.

**0.4.5** — penalaran agen tidak lagi tampil di transkrip. Aktivitas alat diringkas menjadi
satu chip `N aktivitas · ringkasan`; ketuk untuk melihat delapan aktivitas terakhir. Penalaran
tetap disimpan untuk diagnostik, tetapi tidak dihitung sebagai balasan dan tidak memunculkan
indikator kedua. Chip memakai target sentuh 48dp dan teksnya berasal dari resource.
Bukti: 166 tes unit (0 gagal), lint 0 error, APK ter-sign v2 + zipalign, dipasang dan
dijalankan di emulator API 34 tanpa `FATAL` dari proses aplikasi.

**0.4.4** — penalaran agen ("Thinking") tampil tiga baris di transkrip, ketuk untuk membaca
seluruhnya; dialog "Apa yang sedang dilakukan agen" dihapus. Rincian: `docs/AUDIT-2026-11-26.md`.

**0.4.3** — kirim selalu menggulir ke pesan terbaru (termasuk saat keyboard memperkecil
layar), "muat pesan lama" tidak menghapus pesan yang belum tersimpan di disk, cursor riwayat
tersimpan walau pengambilan terputus, id percakapan dari notifikasi divalidasi, sinkronisasi
latar dicoba ulang saat gagal, kunci Keystore tidak bisa diganti balapan. Rincian dan bukti:
`docs/AUDIT-2026-11-26.md`.

**0.4.2** — draf pesan benar-benar bertahan:
- daftar percakapan yang disegarkan dari server tidak lagi membuang draf (penyebab utama);
- draf disimpan ke percakapan pemiliknya, bukan "percakapan yang sedang terbuka saat tulis";
- status agen dibaca dari server setiap 10 detik saat koneksi realtime putus (dulu 30 detik).

**0.4.0** — enam perbaikan UX dari laporan user:
- keyboard menutup setelah kirim (`clearFocus` + `hide`), bukan menutupi balasan;
- satu penanda aktivitas saja: chip daftar dihapus, penanda live hilang setelah agen membalas;
- titik tiga langsung membuka Pengaturan (status header = pintu ke dialog agen);
- buka percakapan langsung di pesan terakhir, tanpa animasi;
- draf pesan disimpan per percakapan (debounce 500 ms, dipulihkan saat dibuka);
- "offline" hanya bila REST gagal — socket mati tidak lagi berarti offline.

**0.3.9** — akar pesan ganda:
- Bukti primer: percakapan asli diperiksa lewat API. Server menyimpan **satu** `MessageEvent`
  (`source=user`), teks identik byte-per-byte, tanpa salinan berlabel agen. Jadi duplikat murni
  di sisi aplikasi: gelembung optimistis bertahan di samping salinan server.
- Perbaikan berlapis: `EventStore.load()` membuang baris `local-…` berstatus `SENT` yang teksnya
  sudah ada sebagai baris server (dan menulis ulang berkasnya), `ConversationRepository`
  merekonsiliasi state setelah tiap halaman dan saat cache dimuat, dan `buildRows` tidak pernah
  menggambar keduanya.
- Tes baru: `EventStoreTest` "a delivered bubble and its server copy load as one message"
  (gagal tanpa perbaikan: `[local-1, evt-1]`), `ChatScreenRenderTest` "a delivered bubble next to
  its server copy is drawn once".

**0.3.2** — pilih sebagian teks, satu status, toggle memori responsif:
- **Pilih sebagian teks**: tekan lama sebuah pesan membuka panel "Pilih teks" berisi pesan itu
  dalam kolom baca-saja yang **sudah terseleksi penuh**; geser pegangan untuk memilih sebagian,
  lalu ketuk Salin pada menu sistem. Tombol "Salin semua" menyalin seluruh pesan.
- **Status header tunggal**: `statusLine` tidak lagi menempelkan status transport. Contoh
  "sedang bekerja · menyambung" hilang; hanya "offline" yang menggantikan status ketika server
  benar-benar tak terjangkau.
- **Toggle memori bersama**: isi memori (bisa ribuan karakter) dulu ditata ulang setiap gambar
  ulang sehingga sakelar terasa macet; kini hanya cuplikan 400 karakter + jumlah karakter asli.
  Ketukan tidak lagi diabaikan saat permintaan masih berjalan — permintaan terbaru yang menang
  dan balasan lama dibuang.

**0.3.1** — urutan riwayat, ikon, dan salin teks:
- **Urutan pesan mengikuti waktu, bukan urutan kedatangan.** `EventStore` menyimpan baris sesuai
  kedatangan, dan halaman riwayat datang dari yang terbaru ke terlama, sehingga halaman lama
  menempel di bawah pesan baru. Sekarang halaman dikumpulkan dulu lalu disusun menurut waktu,
  `EventStore.load` dan `publish` juga selalu mengurutkan menurut stempel waktu (stabil untuk
  waktu yang sama). Diuji dengan 7 pesan lintas 3 halaman plus dua tes urutan di `EventStoreTest`.
- **Ikon baru** yang lebih premium: kaca zamrud dengan tepi emas ber-bevel, kilau, bayangan, dan
  facet. Seluruh artwork kini berada di dalam *safe circle* 66/108 dp (diverifikasi otomatis:
  radius solid 32,3 dp ≤ 33 dp), jadi tidak terpotong mask bulat/squircle/kotak. Lapisan
  monokrom terpisah dipakai untuk ikon bertema.
- **Salin teks**: tekan lama satu pesan untuk menyalin isinya; menu ⋮ → "Salin percakapan"
  menyalin seluruh transkrip berurutan (`Saya · 16.00` / `Agen · 16.01`).

**0.3.0** — riwayat penuh, status jujur, identitas dan memori baru:
- **Riwayat tidak lagi terpotong.** `syncEvents` dulu berhenti di halaman pertama (60 event),
  jadi percakapan panjang hanya menampilkan ekornya. Sekarang halaman dimundurkan lewat
  `page_id` (100 event/halaman, maksimal 20 halaman) sampai habis.
- **Tidak ada lagi layar kosong.** Bila cache lokal kosong tetapi kursor percakapan menunjukkan
  posisi lanjut (instalasi baru / cache terhapus), kursor direset dan seluruh riwayat dimuat ulang.
  Selama memuat, header dan isi menampilkan "memuat riwayat…".
- **Status header**: `terhubung`, `sedang bekerja`, `menunggu konfirmasi`, `dijeda`, `macet`,
  `ada masalah`, `menghapus…`, `sandbox dijeda`, `menyiapkan sandbox`. Kata "siap" dan "selesai" hilang.
- **Memori bersama memakai fitur platform**: `enable_memory_context` + `memory_context`
  (`GET`/`POST /api/v1/settings`). Agen menulis MEMORY.md di sandbox, callback server menyimpannya
  ke akun, dan percakapan baru menerimanya. Aplikasi hanya menyalakan/mematikan sakelar dan
  menampilkan isinya (hanya baca). Mekanisme `system_message_suffix` buatan sendiri dibuang.
- **Identitas baru**: label "Agentic AI", `applicationId` `rollink.agenticai`
  (package Kotlin tetap `dev.rollink.chat`). Karena applicationId berubah, Android menganggapnya
  aplikasi baru: versi lama harus di-uninstall lebih dulu.

**0.2.1** — nama baru, ikon baru, dan riwayat yang langsung termuat:
- Aplikasi berganti nama menjadi **Wicara** dengan ikon gelembung kaca zamrud bertepi emas
  (adaptive icon + monokrom + PNG legacy semua kerapatan). Package tetap
  `dev.rollink.chat` supaya pembaruan di atas versi lama tidak kehilangan data.
- **Login memuat seluruh percakapan akun** lewat `GET /api/v1/app-conversations/search`
  (50 terbaru), termasuk yang dibuat di web. Judul dari server menggantikan placeholder,
  cuplikan pesan lokal dan kursor sinkronisasi tetap dipertahankan.
- **Login tidak lagi memakai kuota**: percakapan baru hanya dibuat saat tombol + ditekan.
  Aplikasi mendarat di daftar percakapan; percakapan aktif tetap disinkronkan di latar
  untuk notifikasi.

**0.2.0** — daftar percakapan dan memori per percakapan:
- Tombol kembali membuka **daftar percakapan** (ala WhatsApp). Ketuk baris untuk masuk,
  tombol + membuat percakapan baru, tekan lama untuk menghapus (lokal + `DELETE` ke server).
- **Tiap percakapan punya sandbox dan memori sendiri.** Tidak ada lagi `sandbox_id` yang
  dipakai ulang; kuota 20/hari dihitung per percakapan, jadi pembuatan hanya terjadi saat
  pengguna menekan +.
- **Pengaturan memori**: *isolasi* (default) atau *global*. Mode global menyertakan teks
  memori bersama (`system_message_suffix`) pada percakapan **baru**; percakapan lama tidak
  berubah.
- **Status header lengkap**: sedang menulis, sedang bekerja, menunggu konfirmasi, dijeda,
  macet, ada masalah, menghapus, sandbox dijeda, selesai, siap — plus penanda `offline` /
  `menyambung` hanya saat koneksi bermasalah.
- **Komposer diperbaiki**: inset memakai `WindowInsets.ime.union(navigationBars)` supaya
  tidak terpotong bilah navigasi, tinggi minimum 48dp dan sejajar dengan tombol kirim.
- **Verifikasi visual di JVM**: `ChatScreenRenderTest` merender layar sungguhan lewat
  Robolectric native graphics dan menyimpan PNG ke `app/build/reports/screens/`.

**0.1.3** — empat keluhan uji coba di HP:
1. Header menampilkan `finished` padahal agen sedang bekerja, dan selalu `polling` walau
   WebSocket hidup. Penyebab: subtitle diisi mentah dari `execution_status` (idle/running/
   finished) dan loop polling menimpa label `LIVE`. Sekarang status dihitung oleh
   `statusLabel()` (streaming → running → sandbox → finished → siap), status di-refresh
   dari server tiap 30 detik, dan polling tidak menyentuh label saat socket hidup.
2. Enter mengirim pesan. Penyebab: `ImeAction.Send` + `KeyboardActions(onSend)`. Sekarang
   `ImeAction.Default` + multiline: Enter = baris baru, kirim hanya lewat tombol.
3. Ikon kembali tidak bereaksi. Penyebab: `onBack = {}`. Sekarang tombol dan gestur back
   menyembunyikan aplikasi (`moveTaskToBack`) sehingga layanan latar tetap jalan.
4. Keyboard muncul sendiri. Tidak ada pemanggilan `requestFocus` di kode; yang paling
   mungkin adalah pemulihan fokus setelah activity dibuat ulang (mis. membuka app dari
   notifikasi). Ditambahkan `keyboard.hide()` saat layar chat dibuka, tap pada area
   percakapan menutup keyboard, dan animasi gulir tidak lagi dipicu tiap delta streaming.

**0.1.2** — balasan agen tidak pernah muncul (dilaporkan pengguna). Dua penyebab nyata,
diverifikasi langsung ke API produksi:
1. `events/search` dipanggil dengan `sort_order=TIMESTAMP_ASC`; server hanya menerima
   `TIMESTAMP` / `TIMESTAMP_DESC` → **HTTP 422** pada setiap sinkronisasi.
2. Timestamp event dari agent-server tidak berzona waktu (`2026-11-25T00:13:39.574851`);
   `Instant.parse` gagal sehingga kursor memakai jam HP dan event berikutnya terlewat.
Perbaikan tambahan: frame `sync` memicu catch-up REST, polling tetap jalan meski
WebSocket "LIVE" (tidak bisa lagi mematikan sinkronisasi diam-diam), echo pesan sendiri
tidak lagi tampil dobel, id percakapan dari server (`app_conversation_id`) diadopsi,
dan pemuatan awal memakai urutan menurun (pesan terbaru dulu).
