# Desain 0.7.0 — Pulse Focus

Status: disetujui pemilik lewat permintaan "buat plan agar skor bisa naik lalu eksekusi
hingga rilis APK" (2026-11-24). Dokumen ini menjadi dasar plan
`docs/superpowers/plans/2026-11-24-pulse-focus-0.7.0.md`.

## Tujuan

Menaikkan nilai produk dari **7,4/10** menjadi sekitar **8,2/10** tanpa berpura-pura
sudah menyelesaikan hal yang belum bisa dibuktikan (uji perangkat fisik, push
independen dari OEM). Fokus pada tiga hal yang paling terasa oleh pengguna:

1. **Kesan pertama** — onboarding yang menjelaskan nilai aplikasi dalam 30 detik.
2. **Kegunaan harian** — mode fokus dan ringkasan yang membuat percakapan yang butuh
   keputusan langsung terlihat.
3. **Identitas visual** — header Pulse yang khas, bukan kartu putih generik.

## Sasaran dan non-sasaran

**Sasaran**

- Pengguna baru memahami tiga nilai utama sebelum login: satu ruang agen, Agent
  Pulse, dan kendali/privasi.
- Pengguna dengan banyak percakapan bisa menyaring **Perlu Anda**, **Bekerja**, atau
  **Semua** tanpa menggulir daftar.
- Ringkasan Pulse memberi jawaban langsung: apa yang menunggu, mana yang paling lama,
  dan apa yang sedang dikerjakan.
- Semua kontrol baru punya label aksesibilitas, target minimal 48dp, dan bertahan pada
  font 200%.
- Tidak ada API baru, telemetri baru, atau izin baru.

**Non-sasaran**

- Push notification independen dari OEM; tetap pekerjaan terpisah.
- Uji perangkat fisik; tidak dapat diklaim dari lingkungan ini.
- Multi-akun, balasan suara, tema kustom, i18n baru.
- Redesain total bubble chat; perubahan visual dibatasi pada Pulse dan onboarding.

**Anti-sasaran**

- Menambah animasi yang mengganggu atau mengurangi keterbacaan.
- Menyembunyikan percakapan dari daftar tanpa jalan kembali.
- Menampilkan angka yang tidak berasal dari data server yang sudah ada.
- Mengklaim skor 8,5+ padahal keandalan lapangan belum diukur.

## Pendekatan yang dipilih

### A. Onboarding tiga kartu sebelum login (dipilih)

Tiga halaman pendek dengan ilustrasi Canvas, indikator halaman, tombol **Lanjut**,
**Kembali**, **Lewati**, dan **Mulai**. Status dilihat disimpan di `AppPrefs` sehingga
hanya tampil sekali. Onboarding hanya muncul pada fase `AUTH`; pengguna yang sudah
punya sesi tidak dipaksa melihatnya.

Alasan: biaya rendah, dampak besar pada kesan pertama, tidak menyentuh autentikasi
atau API. Alternatif "tips di dalam chat" lebih mudah dilewatkan dan tidak menjawab
"apa ini?" sebelum login.

### B. Filter Pulse dan ringkasan sebagai satu sistem (dipilih)

- Baris chip **Semua / Perlu Anda / Bekerja** di bawah header, dengan jumlah.
- Header Pulse menjadi kartu gradien yang bisa diketuk untuk membuka **Ringkasan**.
- Ringkasan berisi angka utama, percakapan yang paling lama menunggu, daftar
  **Perlu keputusan**, dan **Sedang bekerja**. Setiap baris membuka percakapan.
- "Perlu Anda" mencakup status `NEEDS_YOU` dan `ERROR`, karena keduanya butuh
  perhatian manusia. Ini memperbaiki perilaku 0.6.7 yang menaruh error di luar bagian
  tindakan.

Alasan: memakai data `ConversationMeta` yang sudah ada; tidak perlu endpoint baru.
Alternatif "hanya kartu ringkasan" menambah bacaan tanpa aksi. Alternatif "hanya
filter" tidak memberi konteks mengapa percakapan itu penting.

### C. Identitas visual terbatas pada Pulse (dipilih)

Palet mendapat `brandDeep`; header memakai gradien `brand → brandDeep`, teks
`textOnBrand`, chip statistik transparan, dan titik status yang berdenyut halus saat
ada agen bekerja. Onboarding memakai bahasa visual yang sama.

Alasan: perubahan kecil, konsisten, dan tidak membongkar bubble chat yang sudah
dikenal pengguna. Alternatif "tema baru total" berisiko merusak kontras dan
kebiasaan.

## Perilaku yang ditetapkan

### Onboarding

- Halaman 1: satu ruang untuk semua agen.
- Halaman 2: Agent Pulse — lihat mana yang bekerja, menunggu, gagal.
- Halaman 3: kendali dan privasi — token terenkripsi, tanpa telemetri.
- Tombol **Lewati** menyelesaikan onboarding dan langsung ke login.
- Tombol **Mulai** di halaman terakhir menyelesaikan onboarding.
- Sistem back pada halaman > 0 kembali satu halaman.
- Ilustrasi dekoratif tidak dibacakan TalkBack; teks halaman yang dibacakan.

### Filter

- `Semua`: perilaku 0.6.7, dengan bagian **Perlu Anda** lalu **Semua percakapan**.
- `Perlu Anda`: hanya `NEEDS_YOU` + `ERROR`, diurutkan dari yang paling lama menunggu.
- `Bekerja`: hanya `WORKING`.
- Filter kosong menampilkan pesan dan tombol **Tampilkan semua percakapan**.
- Filter tidak mengubah data, hanya tampilan; refresh dan pilihan tetap bekerja.

### Ringkasan

- Judul **Ringkasan**, waktu sinkron terakhir, dan tombol tutup.
- Angka utama: jumlah keputusan yang menunggu; jika tidak ada, error; jika tidak ada,
  agen bekerja; jika semua kosong, **Semua tenang**.
- Kartu **Paling lama menunggu** hanya muncul bila ada `NEEDS_YOU`/`ERROR`.
- Daftar maksimal 5 percakapan yang butuh keputusan dan 3 yang bekerja.
- Baris dapat diketuk untuk membuka percakapan; ringkasan tertutup saat membuka.
- Tombol **Lihat semua yang perlu Anda** menutup ringkasan dan mengaktifkan filter.

## Aksesibilitas dan keamanan

- Semua kontrol baru: target minimal 48dp, label teks atau `contentDescription`,
  `selected` untuk chip, dan `onClickLabel` untuk header.
- Teks pada gradien memakai `textOnBrand`; kontras diuji di `PaletteTest`.
- Tidak ada data baru yang dikirim; ringkasan dihitung lokal dari daftar percakapan.
- Tidak ada izin baru. Onboarding tidak meminta izin notifikasi; permintaan tetap
  terjadi setelah login seperti 0.6.7.
- `AppPrefs` hanya menyimpan boolean `onboarding_seen` di perangkat.

## Struktur file

- Baru: `domain/PulseBrief.kt`, `ui/OnboardingScreen.kt`, `ui/PulseBriefSheet.kt`
- Ubah: `data/AppPrefs.kt`, `MainActivity.kt`, `ui/AgentPulse.kt`,
  `ui/ConversationListScreen.kt`, `ui/Palette.kt`, `res/values/strings.xml`
- Tes: `domain/PulseBriefTest.kt`, `OnboardingTest.kt`, `PulseBriefSheetTest.kt`,
  `AppPrefsTest.kt`, `ConversationListLiveTest.kt`, `AccessibilityTest.kt`,
  `PaletteTest.kt`

## Ukuran pekerjaan

Satu proyek kecil-menengah: 6 tugas implementasi + 1 tugas rilis. Setiap tugas
memiliki tes yang bisa gagal sendiri dan satu commit.
