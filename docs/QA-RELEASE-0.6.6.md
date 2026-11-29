# QA Rilis 0.6.6 — Agent Pulse di daftar percakapan

Tanggal: 2026-11-24
Versi: 0.6.6 / versionCode 38
Status: build lokal terverifikasi; **belum dirilis publik**

## Tujuan

Daftar percakapan harus menjawab satu pertanyaan tanpa membuka chat: agen mana yang
sedang bekerja, mana yang menunggu tindakan pengguna, mana yang selesai, dan mana yang
gagal atau dijeda. Balasan baru juga harus terlihat dari daftar.

## Perubahan

- **Domain** `domain/AgentPulse.kt`: `PulseState` (`WORKING`, `NEEDS_YOU`, `DONE`,
  `PAUSED`, `ERROR`, `IDLE`), `PulseCounts`, dan `pulseState(meta)`.
  Sandbox `paused` menang atas status eksekusi lama; `idle` bukan `DONE` agar setiap
  percakapan yang diam tidak dihitung selesai.
- **UI** `ui/AgentPulse.kt`: header ringkasan (`AgentPulseHeader`), ring avatar,
  badge baris, dan pemisah bagian **Perlu Anda**.
- **Daftar** `ui/ConversationListScreen.kt`: header memakai daftar yang sudah difilter
  (pencarian/arsip), bagian **Perlu Anda** dipisah dengan id, dan titik belum dibaca.
- **Repository** `data/ConversationRepository.kt`: `syncConversationPulse()` memakai
  `updated_at__gte` + `sort_order=UPDATED_AT_DESC`, membaca **semua halaman** jendela
  inkremental (maksimal 20 halaman), dan hanya meminta pesan terbaru untuk baris yang
  `updated_at`-nya bergerak (maksimal 12 permintaan paralel). `applySummaries()` menghitung
  `lastReplyAt`, `unread`, dan preview tanpa menimpa judul/pin/arsip/draf lokal.
  Baris tanpa preview diisi bertahap: maksimal 12 per pulse, sisanya di pulse berikutnya
  (diuji dengan 13 percakapan).
- **API** `data/ApiClient.kt`: `lastMessages()` memakai
  `GET /api/v1/conversation/{id}/events/search?kind__eq=MessageEvent&sort_order=TIMESTAMP_DESC`.

## Verifikasi

- `./scripts/verify.sh`: **421 tes unit, 0 gagal, 0 error**.
- ktlint + detekt: hijau.
- Android lint debug: **0 error / 77 warning**.
- Kover: baris **83,97%**, cabang **56,95%** (gerbang 75%).
- SBOM CycloneDX: hijau.
- APK release: **1.984.261 byte (1,89 MiB)**
- SHA-256: `2e0c9301cc71d39b319be676e366623ce1b18ba4842139505b722be9cbd6600b`
- Package: `rollink.agenticai`, versionCode 38, versionName 0.6.6
- Tanda tangan: APK Signature Scheme v2 = true; sertifikat
  `CC:D5:39:7B:7E:6E:8C:FB:28:3E:E4:33:C1:54:46:72:9B:80:16:1A:5C:2E:27:F6:C8:FC:06:3E:1C:7C:AD:4A`
- `zipalign -c 4`: lolos.
- minSdk 26, targetSdk 35.

## Bukti regresi

- `AgentPulseTest` — pemetaan status, `paused` menang, `idle` bukan `DONE`, hitungan
  setiap baris tepat satu kali.
- `ConversationListLiveTest` — header `agent-pulse-header`, bagian
  `pulse-section-needs-you`, badge `pulse-badge-needs_you`, ring `pulse-ring-c-1`, dan
  titik `pulse-unread-c-1` benar-benar dirender.
- `ConversationRepositoryTest` — balasan agen yang tiba setelah `lastReadAt` menandai
  baris belum dibaca dan mengisi preview; `updated_at` server yang bergerak memicu fetch
  pesan terbaru; 13 baris tanpa preview terisi bertahap (12 di pulse pertama, sisanya di
  pulse berikutnya).
- `ApiClientTest` — `updated_at__gte`, `sort_order=UPDATED_AT_DESC`, dan
  `lastMessages()` memakai `TIMESTAMP_DESC`.

## Batasan

- Belum diuji di perangkat fisik. Emulator tidak tersedia di sesi ini.
- Rilis publik 0.6.6 belum dibuat; APK hanya ada di
  `app/build/outputs/apk/release/app-release.apk`.
- `pulseCursor` tidak maju bila jendela inkremental melebihi 20 halaman; pulse berikutnya
  mengulang jendela yang sama agar tidak melewatkan pembaruan, dengan biaya request lebih
  tinggi untuk akun yang sangat sibuk.
