# ADR-002 — Penyimpanan lokal, HTTP, dan streaming

Status: diterima (2026-11-24)

## Konteks

Aplikasi harus: (a) mempertahankan satu percakapan per pengguna, (b) menampilkan
balasan streaming secepat mungkin, (c) tetap kecil (< 2 MB release), (d) tidak
menyimpan token di tempat yang bisa dieksfiltrasi.

## Keputusan

### 1. JSONL append-only, bukan Room/SQLite

Akses data hanya dua pola: muat N pesan terakhir, dan tambah/ubah status satu
pesan. JSONL per percakapan (`files/chat/<id>.jsonl`) dengan *last-write-wins per
id* memenuhi keduanya tanpa KSP, schema migration, atau ~1 MB kode Room. Batas
4000 pesan per percakapan dengan kompaksi otomatis.

Konsekuensi: tidak ada query kompleks (pencarian, filter). Bila nanti dibutuhkan
(pencarian riwayat), migrasi ke Room dilakukan dengan membaca JSONL sekali.

### 2. OkHttp langsung + kotlinx.serialization, tanpa Retrofit

Enam endpoint dengan DTO kecil; Retrofit + converter menambah ~400 KB dan lapisan
yang tidak dipakai. Semua error dipetakan eksplisit ke `ApiResult`
(`Unauthorized`, `Http(code)`, `Network`, `Decode`).

### 3. WebSocket sesi sebagai sumber realtime, REST sebagai rekonsiliasi

- WS: `https://<runtime>/sockets/session/{conversation_id}` (prefix `/api`
  dilepas, karena `/api` adalah mount HTTP agent-server), autentikasi frame
  pertama `{"type":"auth","session_api_key":...}`, reconnect dengan `after_seq`.
- Frame yang dikenal: `sync`, `durable`, `transient`, `item_started`, `delta`,
  `item_aborted`, `error`. Frame lain diabaikan (envelope bisa tumbuh).
- `delta` hanya untuk tampilan sementara; teks final selalu dari event `durable`
  agar tidak ada duplikasi.
- Fallback: `GET /api/v1/conversation/{id}/events/search` **selalu** berjalan
  (10 dtk saat app terlihat, 20 dtk saat latar) — bukan hanya ketika WS mati.
  Kursor memakai timestamp server terakhir, bukan jam perangkat.
- Kontrak yang diverifikasi ke produksi (2026-11-25):
  - `sort_order` hanya menerima `TIMESTAMP` (naik) atau `TIMESTAMP_DESC` (turun);
    nilai lain → **HTTP 422**. Pemuatan awal memakai `TIMESTAMP_DESC` + `limit=60`
    agar yang tampil adalah pesan terbaru, lalu dibalik saat disisipkan.
  - `timestamp` event **tanpa zona waktu** dan bermakna UTC; parsing harus
    mencoba `Instant`, lalu `OffsetDateTime`, lalu `LocalDateTime` + `UTC`.
  - Frame `sync` hanya memberi `through_seq` ("kamu sudah sinkron sampai sini"),
    **tidak** memutar ulang backlog → aplikasi melakukan catch-up REST saat
    menerima frame ini.
  - Server dapat memberi `app_conversation_id` sendiri (32 hex tanpa tanda hubung);
    id itu yang diadopsi untuk lookup dan kirim berikutnya.

### 4. Foreground service `specialUse`, bukan `dataSync`

`dataSync` dibatasi 6 jam/24 jam di Android 15 dan akan memicu `onTimeout()`.
`specialUse` tidak memiliki batas itu. Konsekuensinya Play Store meminta
justifikasi, tetapi distribusi di sini sideload pribadi sehingga tidak relevan.
Channel notifikasi `IMPORTANCE_MIN` + `setSilent` agar tidak mengganggu, dan
notifikasi FGS dapat di-swipe pada Android 13+.

### 5. Identitas percakapan deterministik

`conversationId = UUIDv5(namespace, "v1:" + userId + ":" + profileId)`.
Token tidak ikut di-hash sehingga rotasi token tidak memutus percakapan; pengguna
berbeda selalu mendapat UUID berbeda; `profileId` acak per instalasi mencegah tabrakan.

## Alternatif yang ditolak

| Alternatif | Alasan |
|---|---|
| Room + WorkManager sync penuh | +1 MB, kebutuhan query tidak ada |
| Retrofit + Moshi | Lapisan tambahan tanpa manfaat pada 6 endpoint |
| Push FCM + relay | Relay harus memegang kredensial akun; latency polling 15–60 s lebih buruk daripada WS |
| `dataSync` FGS | Dibunuh sistem setelah 6 jam |
| Menyimpan token di SharedPreferences biasa | Bisa dibaca dari backup/root |
