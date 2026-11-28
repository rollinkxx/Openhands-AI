# Audit keamanan & privasi — 2026-11-24

Ruang lingkup: klien Android `rollink.agenticai` (bukan server OpenHands). Audit bersifat
read-only kecuali satu hardening yang tercantum di §3.

## 1) Ringkasan

| Area | Verdict | Bukti |
|---|---|---|
| Penyimpanan token | **Baik** | `TokenStore` menyegel profil dengan AES/GCM 256-bit; kunci di AndroidKeyStore; `allowBackup=false` |
| Transport | **Baik** | `DEFAULT_BASE_URL` HTTPS; `usesCleartextTraffic=false`; session key agen ditolak bila URL bukan HTTPS/localhost |
| Log & crash | **Baik** | `Logx` meredaksi Bearer/PAT/JWT/email/blob; logcat hanya debug; crash report privat, tidak diunggah |
| Notifikasi | **Baik setelah hardening** | channel balasan bersuara; preview bisa disembunyikan; `PendingIntent` immutable |
| Komponen ekspor | **Baik** | hanya `MainActivity` (launcher + `ACTION_SEND text/plain`); service `exported=false` |
| Input lintas aplikasi | **Baik** | share text dipangkas, kosong ditolak, batas 20.000 karakter; conversation id divalidasi kepemilikan |
| Supply chain | **Cukup** | SBOM CycloneDX tersedia; tidak ada scanner CVE otomatis di CI |
| Rahasia di repo | **Baik** | `keystore/`, `keystore.properties`, `local.properties` di-ignore; scan literal tidak menemukan token nyata |

## 2) Temuan

| ID | Temuan | Severity | Status |
|---|---|---|---|
| SEC-01 | `PendingIntent` notifikasi memakai `conversationId.hashCode()` sebagai request code; dua id dengan hash sama bisa saling menimpa | rendah | **fixed**: ditambah data URI unik per percakapan |
| SEC-02 | Tidak ada pemindaian CVE otomatis di CI; hanya SBOM | rendah | sebagian: `scripts/check-secrets.sh` kini menjadi gerbang rahasia di CI; scanner CVE database tetap terbuka |
| SEC-03 | `isSecureAgentUrl` mengizinkan `localhost`/`127.0.0.1` HTTP untuk replika lokal | rendah | diterima: hanya untuk pengembangan; server produksi mengirim HTTPS |
| SEC-04 | Preview notifikasi default menampilkan isi pesan | rendah | diterima: ada sakelar `hideNotificationPreview`; default mengikuti perilaku chat pada umumnya |
| SEC-05 | Tidak ada certificate pinning | rendah | diterima: pinning menambah risiko operasional saat rotasi sertifikat; TLS + cleartext-off sudah menjadi baseline |
| SEC-06 | Tidak ada remote crash reporting | info | diterima: privasi by design; laporan hanya keluar bila user membagikannya |

## 3) Perubahan yang diterapkan

`Notifications.openApp` sekarang menambahkan data URI
`rollink://conversation/<id>` ke intent. Identitas `PendingIntent` mencakup data URI,
sehingga tabrakan `hashCode()` tidak lagi bisa membuat notifikasi satu percakapan membuka
percakapan lain. Tes `pending intents of two conversations do not overwrite each other`
diperluas untuk memaku data URI yang berbeda.

## 4) Supply chain

- `./gradlew cyclonedxBom` menghasilkan `app/build/reports/cyclonedx/bom.json`.
- `./gradlew dependencyUpdates` menghasilkan `build/dependencyUpdates/report.txt`.
- Versi saat audit: AGP 8.7.3, Kotlin 2.0.21, OkHttp 4.12.0, WorkManager 2.10.0,
  Coil 2.7.0, Robolectric 4.14.1.
- Upgrade mayor (OkHttp 5, Kotlin 2.5, ktlint 14) **tidak** dilakukan dalam rilis ini:
  risiko regresi lebih besar daripada manfaat, dan tidak ada CVE kritis yang diketahui
  pada versi terpasang. Jadwalkan sebagai gelombang terpisah dengan uji regresi penuh.

## 5) Batasan

- Tidak ada pemindaian CVE berbasis database (mis. OWASP Dependency-Check/Trivy) pada
  sesi ini; klaim "tidak ada CVE kritis" terbatas pada pengetahuan versi, bukan hasil
  scanner.
- Tidak ada uji penetrasi perangkat/root/jaringan nyata.
