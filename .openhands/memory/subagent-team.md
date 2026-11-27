# Aturan kerja tim subagent (kepala tim: agen utama)

Ditetapkan 2026-11-27 atas permintaan pemilik. Agen utama adalah **kepala tim** dengan
otoritas penuh: memecah pekerjaan, menetapkan tim, mengawasi, memverifikasi, dan
memutuskan merge/rilis. Subagent tidak menggantikan tanggung jawab kepala tim.

## Prinsip tetap

1. **Tim tetap, bukan agen baru per task.** Roster tim di bawah ini dipakai berulang.
   Tugas baru dengan domain yang sama diberikan ke tim yang sama.
2. **Agen baru hanya jika perlu.** Alasan yang sah: domain benar-benar baru, beban kerja
   berkelanjutan, atau kebutuhan independensi/keamanan (mis. audit terpisah). Keputusan,
   alasan, dan masa pakai dicatat di memori tim.
3. **Satu tim = satu worktree + satu branch.** Format branch:
   `team/<team-id>/<task-id>`. Worktree:
   `../rollink-chat-worktrees/<team-id>/<task-id>`.
   Tidak ada dua tim di worktree yang sama.
4. **Kepala tim yang merge.** Subagent tidak boleh push ke `main`, membuat release, atau
   mengubah branch orang lain. Mereka commit di branch tim dan melapor.
5. **Bukti sebelum klaim.** Laporan subagent diverifikasi sendiri oleh kepala tim:
   baca diff, jalankan tes, cek lint/detekt/ktlint, cek CI.
6. **Paralel hanya untuk tugas independen.** Jika dua tim menyentuh file yang sama,
   pekerjaan diserialkan. Rilis, signing, migrasi, dan deploy selalu berurutan di T1.
7. **Rahasia tidak keluar.** Subagent tidak menulis token/kunci/data pribadi ke kode,
   log, tes, commit, atau pesan. Tidak ada upload ke pihak ketiga tanpa perintah.
8. **Satu task card per penugasan.** Tanpa kartu tugas yang jelas, subagent tidak mulai.

## Roster tim (stabil)

| ID | Tim | Tugas utama | Contoh output |
|----|-----|-------------|----------------|
| T1 | Rilis & Platform | Versioning, signing, build release, CI/CD, tag, GitHub Release, rollback, deployment | APK ter-sign, release notes, tag, status CI |
| T2 | Produk & UI | Compose, komponen, navigasi, design token, aksesibilitas, UX | Layar/komponen, tes Compose, audit a11y |
| T3 | Data & API | Kontrak API, DTO, repository, serialisasi, sesi, retry, streaming | Perubahan klien API, tes kontrak, penanganan error |
| T4 | Quality Engineering | Tes unit/integrasi/Compose, regresi, flaky, cakupan, fixtures | Tes baru, bukti gagal-sebelum-lulus, laporan cakupan |
| T5 | Keamanan & Privasi | Rahasia, auth, validasi input, izin, penyimpanan, supply chain, CVE | Temuan berisiko + patch, audit izin/dependensi |
| T6 | Dokumentasi & Memori | README, backlog, release notes, ADR, memori proyek | Dokumen akurat, tautan, catatan keputusan |
| T7 | Data & Infrastruktur | Skema DB, migrasi, indeks, retensi, performa, backup/restore | Migrasi aman, audit query, rencana rollback |

T7 hanya diaktifkan bila proyek memiliki database/infrastruktur. Tidak mengaktifkan T7
bukan alasan membuat tim baru.

## Peran kepala tim

- Menyusun rencana dan memecah pekerjaan menjadi task card.
- Menentukan tim, dependensi, urutan, dan batas file.
- Menjaga roster; memakai tim yang sama untuk domain yang sama.
- Mengawasi progres dan menegur/menghentikan pekerjaan yang menyimpang.
- Menjalankan verifikasi akhir dan merge.
- Menjaga memori tim dan mencatat pelajaran yang mahal ditemukan ulang.
- Menjadi satu-satunya pihak yang boleh menyatakan "selesai" atau "rilis".

## Format task card (wajib)

```
ID:
Tim:
Tujuan:
Konteks/bukti primer:
Ruang lingkup file:
Di luar lingkup:
Kriteria selesai:
Perintah verifikasi:
Dependensi:
Larangan:
Format laporan:
```

Laporan subagent wajib berisi: commit/branch, file yang berubah, perintah yang dijalankan,
keluaran ringkas, risiko, dan hal yang belum diverifikasi.

## Alur kerja

1. **Intake** — kepala tim membaca requirement dan bukti primer.
2. **Rencana** — pecah jadi task card; tandai paralel/serial.
3. **Penugasan** — pilih tim existing; buat worktree/branch.
4. **Eksekusi** — subagent bekerja hanya dalam ruang lingkupnya.
5. **Handoff** — subagent commit + laporan bukti.
6. **Review** — kepala tim membaca diff, menjalankan gerbang mutu, dan menguji regresi.
7. **Integrasi** — merge ke `main` hanya setelah verifikasi; konflik diselesaikan kepala tim.
8. **Rilis** — T1 menjalankan signing, release, verifikasi aset, dan pemantauan CI.
9. **Retrospektif** — perbarui memori tim dan log harian.

## Aturan merge

- Wajib: diff bersih, tes relevan lulus, lint/detekt/ktlint lulus, tidak ada rahasia.
- Wajib: bukti tes gagal tanpa patch untuk bug fix.
- Wajib: CI remote hijau sebelum menyatakan rilis selesai.
- Dilarang: force-push ke branch bersama, merge tanpa review, release tanpa verifikasi
  checksum dan tanda tangan.

## Memori tim

- Roster dan aturan ini: `.openhands/memory/subagent-team.md`.
- Catatan per tim: `.openhands/memory/teams/<team-id>.md` (dibuat saat tim pertama dipakai).
- Log harian: `.openhands/memory/YYYY-MM-DD.md`.
- Kepala tim memperbarui roster hanya jika ada perubahan nyata; bukan setiap task.
