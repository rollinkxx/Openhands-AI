# Uji asap manual (perangkat fisik)

Dijalankan sekali setelah instalasi, ±10 menit. Catat hasil di kolom bukti.

Daftar ini akumulatif sejak 0.1.0: langkah lama dipertahankan sebagai riwayat uji,
tetapi nama/versi di dalamnya bisa tertinggal. Untuk rilis saat ini, pakai APK
`app-release.apk` dari GitHub Releases (lihat `README.md`) dan perbarui langkah yang
perilakunya sudah berubah.

| # | Langkah | Harapan | Bukti |
|---|---|---|---|
| 1 | `adb install -r app-release.apk` | Terpasang, ikon "Agentic AI" | |
| 2 | Buka app | Layar login hijau, tanpa crash | |
| 3 | Tempel token salah → Masuk | Pesan "Token ditolak (401)" | |
| 4 | Tempel token benar → Masuk | Masuk ke chat, subjudul "agen otonom · …" | |
| 5 | Kirim "halo" | Bubble kanan "mengirim" → centang; balasan mengalir di bubble kiri | |
| 6 | Kirim 3 pesan lagi | Semua di percakapan yang sama | |
| 7 | Menu ⋮ → Pengaturan | Percakapan menampilkan 8 karakter id yang sama seperti sebelumnya | |
| 8 | Tutup app (home), tunggu balasan | Notifikasi "Balasan agen" muncul tanpa membuka app | |
| 9 | Swipe notifikasi service dari panel | Service tetap hidup; kirim pesan lagi → balasan tetap masuk | |
| 10 | Buka app lagi | Riwayat lengkap, tidak ada percakapan baru (id sama) | |
| 11 | Mode pesawat → kirim pesan | Pesan "gagal, ketuk untuk kirim ulang" | |
| 12 | Matikan mode pesawat → ketuk pesan gagal | Pesan terkirim sekali (tidak ganda) | |
| 13 | `adb logcat -d | grep -i "<8 karakter token>"` | Tidak ada hasil | |
| 14 | Pengaturan → Keluar → masuk lagi | Cache lokal (`files/chat`) terhapus saat keluar; percakapan lama muncul lagi dengan id sama karena riwayat diunduh ulang dari server | |

Bukti pendukung dari sisi server (opsional):

```bash
curl -s -H "Authorization: Bearer $TOKEN" \
  "https://app.all-hands.dev/api/v1/app-conversations?ids=$CONVERSATION_ID" | jq '.[0].id'
```

## Tambahan uji 0.1.3

15. Kirim pesan panjang dengan beberapa kali Enter → pesan terkirim hanya saat tombol
    kirim ditekan, dan baris baru ikut terkirim.
16. Saat agen bekerja, header menampilkan "sedang bekerja · langsung" (atau "polling"
    bila WebSocket mati), bukan "finished".
17. Tekan tombol kembali di header dan gestur back sistem → aplikasi masuk ke latar,
    notifikasi layanan tetap ada, dan pesan baru tetap masuk.
18. Buka aplikasi dari notifikasi pesan baru → keyboard tidak terbuka sendiri; ketuk
    area percakapan untuk menutup keyboard bila sedang terbuka.

## Tambahan uji 0.2.0

19. Buka percakapan, tekan tombol kembali → daftar percakapan muncul; ketuk baris lain →
    riwayat percakapan itu yang tampil (bukan riwayat percakapan sebelumnya).
20. Tombol + membuat percakapan baru; header menampilkan judul percakapan yang aktif.
21. Tekan lama baris percakapan → konfirmasi hapus; setelah dihapus baris hilang dan
    percakapan berikutnya terbuka.
22. Pengaturan → aktifkan "Memori global antar percakapan", isi teks, buat percakapan baru:
    agen mengingat isi memori itu. Matikan kembali untuk percakapan yang benar-benar bersih.
23. Saat agen bekerja, header menampilkan "sedang bekerja"; saat selesai "selesai"; saat
    sandbox dijeda "sandbox dijeda".
24. Ketik pesan panjang: kolom teks membesar ke atas, tombol kirim tetap sejajar, dan tidak
    ada bagian yang tertutup bilah navigasi.

## Tambahan uji 0.2.1

25. Hapus data aplikasi (atau pasang di perangkat baru), login dengan token: daftar langsung
    berisi percakapan yang sudah ada, tanpa membuat percakapan baru.
26. Judul percakapan yang dibuat di web muncul di daftar.
27. Nama di launcher dan judul notifikasi tertulis "Wicara", ikon gelembung zamrud.
28. Buka daftar percakapan lalu kembali ke chat: tidak ada percakapan baru yang tercipta.

## Tambahan uji 0.3.0

29. Uninstall "Wicara" lebih dulu, pasang 0.3.0, login: daftar percakapan lama muncul.
30. Buka percakapan panjang (banyak pesan): seluruh riwayat tampil, bukan hanya bagian akhir;
    saat memuat tertulis "memuat riwayat…".
31. Header menampilkan "terhubung" saat agen diam, "sedang bekerja" saat bekerja.
32. Pengaturan → "Memori bersama": isi memori dari akun tampil dan tidak bisa diedit;
    matikan sakelar, buat percakapan baru, pastikan agen tidak membawa memori lama.

## Tambahan uji 0.3.1

33. Buka percakapan panjang: urutan pesan naik menurut waktu, tidak ada halaman lama di bawah.
34. Lihat ikon di launcher (bulat, squircle, kotak): seluruh gelembung terlihat, tidak terpotong.
35. Tekan lama satu pesan → teks tersalin dan muncul "Pesan disalin"; tempel di aplikasi lain.
36. Menu ⋮ → "Salin percakapan" → tempel: seluruh transkrip berurutan, lengkap dengan waktu.

## Tambahan uji 0.3.2

37. Tekan lama pesan → panel "Pilih teks" muncul dengan teks terseleksi; geser pegangan lalu
    Salin → hanya bagian yang dipilih yang tersalin.
38. Header hanya menampilkan satu status (tidak ada "· menyambung"); matikan data → "offline".
39. Ketuk sakelar "Memori bersama" berkali-kali cepat: sakelar mengikuti ketukan, tanpa macet.

## Tambahan uji 0.3.3

40. Pindah cepat chat1 → chat2 → chat3 → chat1: setiap judul selalu berpasangan dengan isinya.
41. Pindah saat agen masih membalas chat sebelumnya: tidak ada pesan chat lama muncul di chat baru.
42. Buka percakapan yang sebelumnya macet: riwayat termuat penuh (cache lama dibuang, unduh ulang).

## Tambahan uji 0.3.4

43. Kembali ke daftar lalu cepat buka percakapan lain: judul header selalu sama dengan isi chat.
44. Lakukan berulang sambil koneksi lambat: judul tidak pernah "tertinggal" di percakapan lama.

## Tambahan uji 0.3.5

45. Buka percakapan dengan riwayat panjang di jaringan lambat: pesan terbaru muncul dulu,
    sisanya menyusul tanpa layar kosong.
46. Ketuk indikator titik tiga: dialog menampilkan langkah agen terakhir; "Tutup" menutupnya.
47. Header menampilkan "berpikir…" saat agen berjalan tetapi belum menulis teks.
48. Daftar percakapan menampilkan garis pemisah antar baris.
49. Menu titik tiga di dalam percakapan hanya berisi "Pengaturan".

## Tambahan uji 0.3.6

50. Tutup aplikasi, kirim pesan dari web, ketuk notifikasi: aplikasi terbuka langsung di
    percakapan itu.
51. Saat aplikasi sedang di percakapan lain, ketuk notifikasi: pindah ke percakapan yang benar.
52. Ketuk nama percakapan di daftar → ubah judul → Simpan. Tarik untuk menyegarkan daftar:
    judul tetap.
53. Daftar percakapan menampilkan garis pemisah yang jelas terlihat.
54. Kirim satu pesan di percakapan baru: hanya muncul satu gelembung.

## Tambahan uji 0.6.6 — Agent Pulse

55. Buka daftar saat satu agen berjalan: header menampilkan jumlah agen bekerja dan baris
    percakapan itu punya ring berwarna; percakapan diam tidak diberi badge "Selesai".
56. Buat agen menunggu konfirmasi: percakapan pindah ke bagian **Perlu Anda** di atas daftar
    dan badge **Perlu Anda** muncul.
57. Jeda sandbox percakapan yang status eksekusinya masih "running": ring berubah menjadi
    status jeda, bukan tetap hijau.
58. Kirim pesan dari web saat aplikasi di daftar: setelah sinkron, baris menampilkan preview
    balasan baru dan titik belum dibaca; buka percakapan itu → titik hilang.
59. Buka percakapan A, lalu kirim balasan untuk A dari web saat masih di dalam chat: tidak
    ada titik belum dibaca untuk A; kembali ke daftar, percakapan B yang berubah tetap
    menampilkan titiknya.

## Tambahan uji 0.6.7 — audit Agent Pulse

60. Ganti akun saat daftar sedang memuat: percakapan akun lama tidak boleh muncul di akun
    baru, dan indikator belum dibaca tidak diwarisi.
61. Buka percakapan yang punya balasan baru, kembali ke daftar: titik belum dibaca tetap
    hilang setelah refresh dan setelah aplikasi ditutup-buka.
62. Hubungkan repo GitHub ke percakapan: badge **GitHub · nama-repo** muncul di baris daftar
    dan header chat. Percakapan tanpa repo menampilkan **Tanpa repo** di header.
63. Matikan layar lalu hidupkan saat daftar terbuka: status agen menyegar tanpa menunggu
    interval 30 detik.
