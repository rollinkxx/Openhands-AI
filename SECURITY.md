# Keamanan

## Model ancaman singkat

Perangkat pribadi, satu pengguna, token OpenHands milik pengguna. Aset yang
dilindungi: token API, session key sandbox, isi percakapan. Pihak yang tidak
diinginkan: aplikasi lain di perangkat, backup cloud, pencurian perangkat,
proxy jaringan.

## Kontrol yang diterapkan

| Risiko | Kontrol |
|---|---|
| Token dibaca aplikasi lain | AES-GCM 256, kunci non-exportable di Android Keystore |
| Token ikut backup | `allowBackup=false` + `dataExtractionRules` mengecualikan sharedpref & `files/chat` |
| Token bocor lewat log | Tidak ada logging kredensial; pesan error hanya kode HTTP |
| Token bocor lewat URL | Auth WS dikirim sebagai frame pertama |
| MITM | Hanya HTTPS, `usesCleartextTraffic=false`, tidak ada pinning (lihat bawah) |
| Session key agen bocor ke URL non-HTTPS | `agentPost` menolak URL selain HTTPS (localhost hanya untuk tes) |
| Gambar dari server membocorkan kredensial | Coil memuat URL dari event tanpa menyertakan token sesi |
| Data tersisa setelah keluar | `Keluar` menghapus profil terenkripsi **dan** seluruh cache transkrip lokal: `ConversationRepository.logout()` memanggil `File(filesDir, "chat").deleteRecursively()`, lalu mengosongkan state di memori |
| Komponen diekspor tidak sengaja | `MainActivity` (launcher, memang harus exported) dan `ChatService` (`exported=false`, `specialUse`). Komponen WorkManager/ProfileInstaller yang exported dilindungi izin signature (`DUMP`) dari library, bukan kode kita |
| Akses tanpa izin notifikasi | Izin `POST_NOTIFICATIONS` diminta saat runtime |

## Keputusan sadar (trade-off)

- **Tanpa certificate pinning.** Pinning akan membuat app mati total ketika
  Cloudflare mengganti rantai sertifikat. Risiko MITM dikurangi dengan TLS
  default Android 15 dan tanpa cleartext.
- **Riwayat chat tidak dienkripsi.** Isinya ada di penyimpanan privat app
  (`files/chat`), terlindungi oleh sandbox Android + enkripsi perangkat. Enkripsi
  lapis kedua akan menambah kunci yang harus dikelola tanpa manfaat nyata untuk
  satu pengguna. Bila perangkat dipakai bersama, gunakan kunci layar.
- **`FLAG_SECURE` tidak dipasang.** Screenshot masih memungkinkan; bisa
  ditambahkan bila diminta.
- **Keluar hanya membersihkan perangkat, bukan server.** Logout menghapus token,
  profil terenkripsi, dan `files/chat` di perangkat; percakapan tetap ada di akun
  OpenHands dan diunduh ulang saat masuk lagi. Untuk menghapus data server, hapus
  percakapan dari aplikasi (hapus satu atau hapus semua) atau dari web.

## Pelaporan

Temuan keamanan: buka issue pribadi di repo ini (atau hubungi pemilik
perangkat). Sertakan versi APK dan langkah reproduksi.
