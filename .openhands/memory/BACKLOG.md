# Backlog — Agentic AI (rollink-chat)

Status per 2026-11-27 (rilis terakhir: 0.5.5 / versionCode 29, tag `agentic-ai-v0.5.5`;
0.5.6 / versionCode 30 sedang disiapkan, APK belum dibangun). Semua item B-001..B-006 SELESAI
dan terverifikasi tes + APK yang sudah diunggah.
**Aturan: jangan kerjakan item di bawah tanpa perintah eksplisit dari user.**

## B-001 — Buka percakapan tidak mendarat di pesan terakhir  [selesai]

SELESAI 0.4.0: `listState.scrollToItem` (tanpa animasi) tiap kali jumlah baris berubah, ditambah tes yang memaku jam Compose sehingga animasi akan gagal.
- **Gejala:** saat percakapan dibuka, posisi daftar tidak berada di pesan paling bawah;
  user harus menggulir sendiri ke bawah.
- **Dugaan penyebab:** `ChatScreen` memakai `LazyColumn` + `listState`; lompatan ke item
  terakhir kemungkinan hanya dilakukan sekali (`LaunchedEffect(messages.size)`) sebelum
  halaman riwayat progresif selesai dimuat atau sebelum item terukur, sehingga hasilnya
  berhenti di tengah. Perlu menunggu ukuran item / memakai `scrollToItem` setelah frame
  dan mengulang saat jumlah pesan bertambah sampai stabil di dasar.
- **Kriteria terima:** buka percakapan dengan riwayat panjang (mis. 1.800 pesan, dimuat
  bertahap) → pesan terakhir terlihat penuh tanpa menggulir; juga benar saat kembali dari
  latar dan saat pesan baru masuk.
- **Tes wajib:** tes yang **gagal** pada kode sekarang (posisi dasar vs tengah) lalu lulus
  setelah perbaikan.

## B-002 — Draft pesan hilang saat kembali ke daftar percakapan  [selesai]

**Dibuka ulang setelah uji user 0.4.0** (draf masih hilang). Akar yang terbukti:
`showList()` menjalankan `syncConversationList`, yang **membangun ulang setiap
`ConversationMeta` dari jawaban server tanpa membawa `draft`** — jadi draf terhapus dari profil
sebelum percakapan dibuka lagi. Diperbaiki di 0.4.1 dengan `mergeServerConversations()` yang
memakai profil *terkini* (bukan snapshot) dan menyalin `draft`; ditambah `pendingDraft`
(id pemilik + teks) yang di-flush saat pindah layar agar draf tidak pernah tertulis ke
percakapan lain. Tes: `a refresh of the conversation list does not drop the draft`
(gagal bila `draft` tidak disalin — sudah diverifikasi negatif) dan
`a draft typed just before switching stays with its own conversation`.

SELESAI 0.4.0: draf disimpan per percakapan di `ConversationMeta.draft` (debounce 500 ms), dipulihkan saat percakapan dibuka, dikosongkan setelah terkirim; 2 tes repo.
- **Gejala:** teks yang sedang diketik hilang ketika pengguna menekan kembali ke menu
  daftar percakapan; seharusnya tersimpan sebagai draft.
- **Harapan user:** draft disimpan per percakapan dan muncul lagi saat percakapan itu
  dibuka kembali (bukan hanya bertahan selama layar chat hidup).
- **Dugaan penyebab:** draft disimpan sebagai state lokal `ChatScreen` (`rememberSaveable`),
  jadi hilang ketika layar chat keluar dari komposisi; tidak ada penyimpanan draft di
  `ChatViewModel`/`ConversationRepository`.
- **Kriteria terima:** ketik "halo dunia" → kembali ke daftar → buka percakapan yang sama →
  teks masih ada dan kursor di akhir; draft percakapan lain tidak bocor ke percakapan ini;
  setelah terkirim, draft kosong.
- **Tes wajib:** tes yang gagal pada kode sekarang, mencakup: pulih setelah pindah
  percakapan, tidak tercampur antar percakapan, dan kosong setelah kirim.

## B-003 — Status agen "offline" padahal agen sudah membalas di web  [selesai]

SELESAI 0.4.0: `ChatUiState.restHealthy` di-set dari hasil REST; `statusLine` hanya menulis "offline" bila socket mati DAN REST gagal. 2 tes StatusText.

Gejala (2026-11-25): header percakapan di aplikasi menampilkan **offline**, sementara versi web
menunjukkan agen sudah membalas.

Fakta kode yang relevan:
- `statusLine()` (`domain/StatusText.kt`) menampilkan `"offline"` **setiap kali**
  `connection == Connection.OFFLINE`, menimpa status eksekusi dari server.
- `ConversationRepository.startStream()` men-set `OFFLINE` pada dua keadaan:
  1. `sessionApiKey == null || conversationUrl == null` → loop tiap 3 detik;
  2. socket tertutup saat `isAppForeground() == false`.
- Kedua field itu ada di respons API saat sandbox `RUNNING` (diverifikasi lewat
  `GET /api/v1/app-conversations/search`), tetapi meta percakapan juga **di-cache** di
  `TokenStore` (`conversationUrl`, `sessionApiKey`) sehingga bisa basi setelah sandbox dibuat ulang.

Hipotesis (urut kemungkinan):
1. Meta percakapan basi (kunci/URL dari sandbox lama) → socket gagal, padahal REST jalan dan pesan
   tetap masuk lewat polling → label "offline" salah.
2. Penghitung foreground (`App.startedActivities`/`isForeground`) salah saat dialog/rotasi →
   socket putus dianggap "aplikasi di latar" → `OFFLINE` walau layar sedang terbuka.
3. Sandbox `PAUSED` → `session_api_key`/`conversation_url` tidak ada → `OFFLINE` permanen, padahal
   pesan bisa dikirim dan agen membalas setelah sandbox di-resume.

Arah perbaikan (harus mengikuti prinsip: satu label, jujur):
- `"offline"` hanya bila **REST juga** tidak terjangkau (mis. kontak sukses terakhir lebih tua dari
  ambang), bukan karena WebSocket mati — transport adalah detail implementasi.
- Segarkan meta percakapan (GET percakapan) sebelum connect; resume sandbox bila perlu.
- Tes yang gagal tanpa perbaikan: state `connection=POLLING` + `executionStatus=finished` tidak
  boleh menghasilkan "offline"; socket gagal + polling sukses tidak boleh menghasilkan "offline".

Bukti yang masih dibutuhkan dari user: apakah pesan agen **juga tidak muncul** di aplikasi, dan
apakah label "offline" menetap atau berubah sendiri.

## B-004 — Titik tiga kanan atas sebaiknya langsung membuka Pengaturan  [selesai]

SELESAI 0.4.0: titik tiga langsung memanggil `onOpenSettings` (menu perantara dihapus); status di header bisa diketuk untuk membuka dialog agen. 1 tes render.

Sekarang: `ChatScreen` menampilkan `ChatMenu` (menu berisi Pengaturan + entri lain) setelah titik tiga
ditekan. Permintaan user: titik tiga **langsung** membuka isi Pengaturan.

Yang harus diputuskan saat mengerjakan: entri lain yang sekarang ada di menu (mis. aktivitas agen)
butuh rumah baru — usulan: pindahkan ke dalam dialog Pengaturan, atau akses lewat ketuk-lama judul.
Jangan sampai fungsi hilang tanpa pengganti.

Tes yang dibutuhkan: menekan titik tiga memunculkan konten Pengaturan langsung (bukan menu).

## B-005 — Bug: keyboard masih muncul setelah pesan terkirim  [selesai]

SELESAI 0.4.0: `clearFocus()` + `keyboard?.hide()` setelah kirim; tes gagal bila perbaikan dimatikan.

Sekarang: `ChatScreen` composer memanggil `onSend(text)` lalu `draft = ""` (sekitar baris 268) tanpa
menutup keyboard atau melepas fokus; `LaunchedEffect(Unit) { keyboard?.hide() }` (baris 141) hanya
menyembunyikan sekali saat layar pertama kali dibuka.

Dua kemungkinan bacaan gejala — perlu dipastikan saat mengerjakan:
1. Keyboard **tetap terbuka** setelah pesan terkirim (perilaku sekarang), dan user ingin ia tertutup.
2. Keyboard **muncul kembali sendiri** setelah terkirim (fokus direbut ulang oleh recomposition).

Rencana perbaikan (mengikuti permintaan user: tutup setelah kirim): panggil `keyboard?.hide()`,
lepaskan fokus dari `TextField` (FocusManager.clearFocus), dan pastikan tidak ada auto-focus yang
mengembalikannya; tetap bisa mengetik lagi dengan mengetuk kolom.

Tes yang dibutuhkan: setelah `onSend` dipanggil, kolom tidak memegang fokus dan tidak ada permintaan
keyboard baru; pesan tetap terkirim tepat satu kali.

## B-006 — Aktivitas agen tampil ganda di kiri bawah percakapan  [selesai]

SELESAI 0.4.0: chip daftar aktivitas dihapus; penanda live hilang begitu agen membalas pesan terakhir. 3 tes render.

Gejala (2026-11-25): di kiri bawah percakapan ada **dua** penanda aktivitas agen. Yang diinginkan
user: hanya **satu**, dan menekannya membuka dialog agen — bukan daftar aktivitas.

Dua elemen yang sekarang muncul:
1. `ChatRow.Activities` → `ActivityChip(label, count)` di dalam `LazyColumn` (chip "N aktivitas"
   yang merangkum ActionEvent berurutan).
2. `AgentLiveRow` di luar `LazyColumn` → `TypingBubble(label = lastActivity, onClick = onOpenActivity)`
   yang membuka `AgentActivityDialog`.

Arah perbaikan: sisakan satu penanda (yang membuka dialog) dan hilangkan chip daftar aktivitas di
dalam daftar pesan. Perlu keputusan user: chip "N aktivitas" dihapus seluruhnya (riwayat aktivitas
hanya lewat dialog), atau hanya disembunyikan saat gelembung live tampil.

Tes yang dibutuhkan: state berisi beberapa ActionEvent + aktivitas live → hanya satu node penanda
aktivitas, dan menekannya membuka dialog.

## 2026-11-25 — Audit menyeluruh (0.4.2, versionCode 20)

Laporan lengkap: `docs/AUDIT-2026-11-25.md`. 8 cacat diperbaiki, 12 terbuka.

| ID | Cacat | Severity | Status |
|---|---|---|---|
| B-101 | Pesan pengguna terhapus oleh teks agen yang sama | berat | ✅ fixed + tes + uji balik |
| B-102 | Pemadatan penyimpanan membuang pesan terbaru | berat | ✅ fixed + tes + uji balik |
| B-103 | Ketuk ganda kirim = dua pesan | sedang | ✅ fixed + tes + uji balik |
| B-104 | "offline" tak pernah tampil saat app di depan | sedang | ✅ fixed + tes + uji balik |
| B-105 | Hapus percakapan sukses lokal walau server menolak | sedang | ✅ fixed + tes + uji balik |
| B-106 | Logout menyisakan transkrip di perangkat | sedang (privasi) | ✅ fixed + tes |
| B-107 | Draf kosong saat buka ulang (meta basi) | ringan | ✅ fixed |
| B-108 | `ensureLoaded` menandai loaded sebelum baca | ringan | ✅ fixed |

## Audit 2026-11-25 (OPEN-01..OPEN-12) — status per 0.5.6

Status lengkap + bukti + uji balik: `docs/AUDIT-2026-11-25.md` §B dan §E. 0.5.6 menyelesaikan
OPEN-01/03/04/09/11; OPEN-02/05/06/07/12 terverifikasi tanpa perubahan kode produksi; sisa
OPEN-08 dan OPEN-10.

| ID | Temuan | Dampak | Perkiraan usaha | Status |
|---|---|---|---|---|
| OPEN-01 | Profil terenkripsi ditulis ulang per pesan (`advanceServerCursor` + `touchMeta`) | boros IO: 2.000 pesan ≈ 4.000 enkripsi | sedang | ✅ selesai 0.5.6 (T3 `c28e8bf`) |
| OPEN-02 | Satu 401 langsung logout + token dihapus | gangguan sesaat memaksa pasang token lagi | kecil | ✅ terverifikasi (§E-1) |
| OPEN-03 | Backoff soket tidak pernah kembali ke 1 detik | sambung ulang hingga 15 detik | kecil | ✅ selesai 0.5.6 (T3 `c28e8bf`) |
| OPEN-04 | `inbound` UNLIMITED + `sync` menjalankan REST di consumer | memori/antrean bisa menumpuk | sedang | ✅ selesai 0.5.6 (T3 `876403d`) |
| OPEN-05 | Satu id notifikasi untuk semua percakapan | balasan dua percakapan saling menimpa | kecil | ✅ terverifikasi (§E-2) |
| OPEN-06 | `DateChip("HARI INI")` statis | riwayat lama berlabel hari ini | kecil | ✅ terverifikasi (§E-3); pemisah per hari di 0.5.6 |
| OPEN-07 | Tombol "Mulai sesi baru" dipicu `contains("sesi baru")` | teks banner jadi logika UI | kecil | ✅ terverifikasi (§E-4) |
| OPEN-08 | `awaitStartTask` 240 s / `resumeSandbox` 30 s tidak bisa dibatalkan | proses jalan terus setelah pindah | kecil | ⏳ terbuka: guard `resumeSandbox` belum ber-tes |
| OPEN-09 | Tanpa penanganan 429/`Retry-After`, tanpa ETag | sinkronisasi berulang menarik body penuh | sedang | ✅ selesai 0.5.6 (T3 `876403d`) |
| OPEN-10 | `EventStore.load()` maksimum 1.500 pesan | percakapan sangat panjang kehilangan awalan di layar | sedang | ⏳ terbuka: auto-load bisa berhenti bila blok kosong/duplikat |
| OPEN-11 | `MainActivity` menerima id percakapan apa pun dari intent | aplikasi lain bisa memaksa membuka id sembarang | kecil | ✅ selesai 0.5.6 (T5 `86afdad`) |
| OPEN-12 | FGS dimulai tepat saat activity berhenti; kegagalan ditelan `runCatching` | streaming latar bisa diam-diam tak jalan | kecil | ✅ terverifikasi (§E-7); fallback `SyncWorker` belum ber-tes |

## Utang struktural (bukan bug)

- ~~**Kode aplikasi belum di version control.**~~ **SELESAI (2026-11-27):** kode aplikasi
  kini berada di repo git `rollinkxx/Openhands-AI` (branch `main`, riwayat penuh; rilis
  ditandai tag `agentic-ai-v0.5.5`). Bukti: `git log`/`git tag` di worktree, commit rilis
  `acd6369` (merge PR #16), versi 0.5.5 / versionCode 29. Tidak ada lagi risiko "tanpa
  riwayat" yang dulu dicatat.
- **Repo rilis privat** → tautan GitHub menuntut login. Keputusan ada di user.
