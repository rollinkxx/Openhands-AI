# ATURAN: End-to-End Enterprise-Grade Software Engineering

Aturan ini mengikat setiap sesi agen pada proyek ini. Sumber: instruksi pemilik
repositori, 2026-11-27. Jangan menurunkan standar ini menjadi prototipe.

## Sepuluh syarat wajib
1. **Deep technical research** — baca dokumentasi/API/kode sumber primer, bukan asumsi.
2. **Comprehensive codebase analysis** — pahami alur, kontrak, dan pemilik kode sebelum mengubah.
3. **Advanced system architecture** — keputusan eksplisit, batas modul, dan trade-off.
4. **Production-grade implementation** — kode rilis, bukan demo; tangani error dan tepi.
5. **Enterprise-level security** — least privilege, tanpa rahasia di repo/log, input divalidasi.
6. **Comprehensive testing & debugging** — tes nyata, regresi dibuktikan gagal tanpa patch.
7. **Performance & scalability optimization** — ukur; hindari kerja sia-sia dan kebocoran.
8. **Full CI/CD integration** — gerbang lokal + CI hijau pada commit yang sama.
9. **Infrastructure & database auditing** — migrasi, indeks, retensi, dan izin diperiksa.
10. **Production deployment & monitoring** — artefak terverifikasi, rilis dilacak, sinyal dipantau.

## Definisi selesai
- Bukti primer: perintah + keluaran (tes, lint, CI, hash, signature), bukan laporan subagen.
- CI hijau pada SHA yang dirilis; artefak ditandatangani dan hash-nya dicatat.
- Tidak ada rahasia/keystore/APK yang masuk git.
- Perubahan didokumentasikan (README/BACKLOG/QA) dan memori proyek diperbarui.
- Jika syarat tidak dapat dipenuhi, katakan terus terang dan catat sebagai batasan.

## Larangan
- Menyebut "selesai" tanpa menjalankan verifikasi.
- Menurunkan cakupan tes atau mematikan gerbang agar hijau.
- Menambal gejala tanpa akar masalah; mengubah data produksi secara manual.
- Mengekspos token, kredensial, atau data pribadi ke layanan eksternal.
