# Audit Forensik Agent Pulse 0.6.6

Tanggal: 2026-11-24
Basis kode: `main` `b28b1a9` (rilis 0.6.6 / versionCode 38)
Sifat: read-only; tidak ada kode yang diubah oleh audit ini.

## Tujuan

Mencari bug logika, race, dan perilaku tersembunyi pada Agent Pulse dan sinkronisasi
daftar percakapan. Fokus pada jalur transisi: login/logout, buka/tutup percakapan,
resume dari background, perbedaan jam perangkat, pagination, dan kegagalan jaringan.

## Ringkasan

| # | Prioritas | Temuan | Perilaku yang diharapkan |
|---|---|---|---|
| F1 | Kritis | Batas sesi login/logout tidak dijaga | Tidak ada data akun lama yang masuk ke akun baru; logout tidak boleh menulis profil lagi |
| F2 | Tinggi | `activateState` menulis snapshot profil lama | Membuka percakapan menandai dibaca secara permanen sampai balasan baru |
| F3 | Tinggi | Pesan sendiri bisa dianggap balasan agen | Hanya pesan agen yang boleh mengubah preview dan unread |
| F4 | Tinggi | Pulse tidak dimulai setelah login pertama; resume tertunda | Pulse aktif setelah login dan segera sync saat foreground |
| F5 | Tinggi | `paused` menang atas `needs-you`/`error` | `NEEDS_YOU > ERROR > PAUSED > WORKING > DONE` |
| F6 | Sedang | Jam server dan jam HP dicampur | Perbandingan waktu hanya dalam satu domain waktu |
| F7 | Sedang | Kegagalan summary tanpa backoff | Baris gagal tidak boleh memblokir baris sehat |
| F8 | Sedang | Duplikat ID dan prune saat respons kosong | Daftar di-dedupe; transcript tidak dihapus oleh respons kosong transien |
| F9 | Sedang | Status pulse/unread hanya visual | Screen reader dapat membaca status agen dan balasan baru |
| F10 | Rendah | Tulis profil langsung dan detail UI | Tidak ada lost update; label/statistik pulse tetap benar |
| F11 | Wajib | Koneksi repo tidak terlihat | Setiap percakapan menunjukkan apakah terhubung ke GitHub dan repo mana |

## Bukti dan perilaku yang diharapkan

### F1 — Batas sesi login/logout

Bukti:
- `data/ConversationRepository.kt:280-310` — `logout()` tidak membatalkan `pulseJob`,
  full sync, atau `syncRunner`, dan tidak mereset `pulseCursor`.
- `data/ConversationRepository.kt:253-265` — `login()` menjalankan full sync tanpa
  generation/session check.
- `data/ConversationRepository.kt:2007-2015` — `updateProfile()` hanya memeriksa
  `profile != null`, bukan identitas sesi.
- `data/ConversationRepository.kt:1300-1306`, `1456-1458`, `226-227` — penulisan
  `profile =` dan `tokens.save()` langsung di luar `updateProfile`.

Perilaku yang diharapkan:
- Respons sync yang dimulai dengan token/profil lama dibuang bila sesi sudah berubah.
- Logout membatalkan seluruh job daftar dan tidak mungkin diikuti `tokens.save()`
  dari job lama.
- `pulseCursor` kembali 0 saat sesi berganti.
- Login sukses selalu memulai pulse.

### F2 — Snapshot profil lama di `activateState`

Bukti:
- `data/ConversationRepository.kt:830-834` — `openConversation()` menangkap `current`
  sebelum `markConversationRead()`.
- `data/ConversationRepository.kt:599-613` — `markConversationRead()` menulis
  `unread=false` dan `lastReadAt`.
- `data/ConversationRepository.kt:1403-1408`, `1456-1458` — `activateState()` menulis
  `current.copy(activeConversationId = meta.id)`.

Perilaku yang diharapkan:
- Membuka percakapan tidak boleh mengembalikan `unread=true`, `lastReadAt` lama,
  preview lama, atau status eksekusi lama.
- Penulisan profil aktivasi memakai profil hidup dan `updateProfile`.

### F3 — Kepemilikan pesan untuk preview/unread

Bukti:
- `data/ConversationRepository.kt:536-544` — fallback memilih pesan user bila tidak ada
  teks agen di 5 pesan terbaru.
- `data/ConversationRepository.kt:570-575` — unread dihitung dari timestamp pesan
  fallback tanpa mengetahui `mine`.

Perilaku yang diharapkan:
- Hanya `MessageEvent` dengan `source != "user"` yang boleh menaikkan `lastReplyAt`
  dan memicu unread.
- Bila tidak ada balasan agen dalam jendela, preview/unread tidak berubah.
- Pesan user tidak pernah membuat titik unread.

### F4 — Siklus hidup pulse

Bukti:
- `data/ConversationRepository.kt:187` — `startPulse()` dipanggil di `start()` hanya
  bila profil tersimpan ada.
- `data/ConversationRepository.kt:253-265` — `login()` tidak memanggil `startPulse()`.
- `data/ConversationRepository.kt:474-475` — `startPulse()` langsung return bila job
  masih aktif.
- `data/ConversationRepository.kt:326-328`, `2987` — resume tidak membangunkan delay
  5 menit.

Perilaku yang diharapkan:
- Setelah login sukses, pulse berjalan tanpa perlu navigasi tambahan.
- Saat activity resume dan layar daftar, satu sync pulse dilakukan segera.
- Logout menghentikan loop.

### F5 — Prioritas status

Bukti: `domain/AgentPulse.kt:27-37` — `sandbox == "paused"` diperiksa sebelum
`NEEDS_YOU` dan `ERROR`.

Perilaku yang diharapkan:
- `paused + waiting_for_confirmation` tetap `NEEDS_YOU`.
- `paused + error` tetap `ERROR`.
- `paused` hanya menang atas status kerja/selesai yang sudah basi.

### F6 — Domain waktu

Bukti:
- `data/ConversationRepository.kt:599-600` — `lastReadAt = clock()` (jam HP).
- `data/ConversationRepository.kt:570-575` — dibandingkan dengan timestamp server.
- `data/ConversationRepository.kt:581-585` — `summaryFetchedAt` kadang timestamp
  server, kadang jam HP.

Perilaku yang diharapkan:
- Waktu server tidak pernah dibandingkan langsung dengan jam perangkat.
- Kegagalan/percobaan ulang memakai jam perangkat secara terpisah.
- Perubahan jam perangkat tidak membuat balasan yang sudah dibaca menjadi unread.

### F7 — Backoff summary

Bukti:
- `data/ConversationRepository.kt:547` — kegagalan tidak menaikkan `summaryFetchedAt`.
- `data/ConversationRepository.kt:581-588` — hanya sukses yang menaikkan cursor.
- `data/ConversationRepository.kt:514-517` — 12 kandidat teratas berdasarkan `serverTs`.

Perilaku yang diharapkan:
- Baris gagal punya `nextSummaryAttemptAt` dan backoff eksponensial.
- Baris sehat diprioritaskan di atas baris yang sedang backoff.
- Satu baris rusak tidak boleh menghabiskan seluruh kuota 12.

### F8 — Integritas daftar

Bukti:
- `data/ConversationRepository.kt:699-712` — `mergeServerConversations` tidak
  melakukan `distinctBy`.
- `ui/ConversationListScreen.kt:497-520` — `LazyColumn` memakai key id.
- `data/ConversationRepository.kt:382-384`, `669-695` — respons kosong dapat memicu
  penghapusan transcript aktif.
- `data/ConversationRepository.kt:385-389` — cursor full sync maju walau
  `page.complete == false`.

Perilaku yang diharapkan:
- Server list di-dedupe berdasarkan id sebelum merge.
- Respons kosong pertama tidak menghapus data lokal; respons kosong berulang boleh
  prune.
- Cursor hanya maju bila seluruh halaman terbaca.

### F9 — Aksesibilitas

Bukti:
- `ui/ConversationListScreen.kt:805-841` — ring hanya visual; titik unread tanpa
  semantics.
- `res/values/strings.xml:218-219` — `cd_pulse_status` dan `cd_pulse_unread` belum
  dipakai.

Perilaku yang diharapkan:
- Setiap baris mengekspos status agen melalui `stateDescription`/`contentDescription`.
- Titik unread diumumkan sebagai balasan baru.
- Tes UI memeriksa semantics, bukan hanya `testTag`.

### F10 — Temuan rendah

- `setBackgroundEnabled` menulis profil langsung; gunakan `updateProfile`.
- `nowMs` hanya berubah saat daftar berubah; label “Diperbarui” tidak menua.
- `PulseStatsRow` bisa terpotong pada layar sempit/font besar.
- Balasan agen berupa gambar saja tidak pernah menjadi unread/preview.

### F11 — Visibilitas koneksi repo GitHub

Requirement tambahan 2026-11-24: setiap percakapan harus bisa menunjukkan apakah
percakapan itu terhubung ke repo GitHub atau tidak, dan repo mana yang dipakai.

Bukti kontrak API dari `GET /api/v1/app-conversations/search` (respons live):
- `selected_repository` — `"rollinkxx/Openhands-AI"` atau `null`.
- `selected_branch` — `"main"` atau `null`.
- `git_provider` — `"github"` atau `null`.
- `repositories[]` — objek dengan `repository`, `branch`, `git_provider`,
  `status` (`"cloned"`), `primary`, `path`, dan `error`.

Perilaku yang diharapkan:
- `AppConversation` memetakan field tersebut tanpa request tambahan.
- `ConversationMeta` menyimpan `repoProvider`, `repoFullName`, `repoBranch`, `repoStatus`.
- Daftar percakapan menampilkan badge “GitHub · owner/repo” bila terhubung; tidak ada
  badge bila tidak terhubung.
- Header chat menampilkan badge repo yang sama untuk percakapan aktif.
- `repositories[]` dipakai sebagai fallback bila `selected_repository` null; repo
  `primary=true` menang.
- Bila server mengosongkan repo (null), badge lokal juga hilang; jangan mempertahankan
  repo lama.
- Badge punya `contentDescription`: “Terhubung ke GitHub: owner/repo” atau
  “Tidak terhubung ke repo”.
- Tidak ada perubahan API server dan tidak ada request baru per percakapan.

## Di luar cakupan audit ini

- Perubahan protokol server OpenHands.
- Migrasi database server.
- Perbaikan performa besar di luar Agent Pulse.
- Uji perangkat fisik; tetap menjadi item smoke test terpisah.
