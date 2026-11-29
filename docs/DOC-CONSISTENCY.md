# Konsistensi dokumentasi

Dokumen di repo ini menjelaskan perilaku yang sudah ada di kode. Setiap perubahan
perilaku wajib memperbarui dokumen yang menyebut perilaku itu **pada commit yang
sama**, bukan di commit rilis berikutnya.

## Peta perubahan → dokumen

| Jika Anda mengubah... | Perbarui juga |
|---|---|
| Logout, penghapusan data, retensi, backup | `SECURITY.md` (tabel kontrol + keputusan sadar), `README.md` §Data & keamanan, `docs/SMOKE-TEST.md` langkah Keluar |
| Izin, exported component, HTTPS/cleartext, penyimpanan token | `SECURITY.md` tabel kontrol, `README.md` §Data & keamanan |
| Composer, tombol lampiran, bubble, header, dialog | `docs/UI-SPEC.md` §Perilaku, `README.md` §Batasan bila batasannya berubah |
| Status daftar / Agent Pulse (ring, badge, bagian Perlu Anda, belum dibaca) | `docs/UI-SPEC.md` §Perilaku butir 14, `README.md` riwayat versi |
| Token warna atau kontras | `docs/UI-SPEC.md` §Token warna, `docs/ACCESSIBILITY.md` |
| Jumlah/isi tes, cakupan, lint | `README.md` §Build & verifikasi, `docs/BACKLOG.md` bukti; jalankan suite, jangan salin angka lama |
| Rilis baru (versi, APK, SHA-256, tautan) | `README.md` (header + riwayat + SHA), `docs/BACKLOG.md`, `.openhands/memory/MEMORY.md`, `docs/UI-SPEC.md` §Anggaran ukuran bila ukuran berubah |
| Item backlog selesai | `docs/BACKLOG.md`: ubah ⏳ → ✅ hanya dengan bukti commit + tes |
| Nama/versi aplikasi | `README.md`, `docs/SMOKE-TEST.md`, `docs/UI-SPEC.md` bila menyebut label |

## Daftar periksa sebelum commit dokumen

1. **Cocokkan dengan kode, bukan dengan ingatan.** Baca implementasinya
   (`grep`/`sed` pada `app/src/main`), lalu tulis kalimat yang bisa dibuktikan.
2. **Satu sumber kebenaran.** Status rilis dan angka tes ada di `README.md`;
   status pekerjaan ada di `docs/BACKLOG.md`. Jangan menyalin status lama ke
   dokumen ketiga.
3. **Jangan menandai selesai tanpa bukti.** Item ⏳ tetap ⏳ sampai ada commit
   dan tes yang menyebut perilakunya. PR yang masih terbuka bukan ✅.
4. **Jangan mengarang artefak.** Ukuran, SHA-256, nomor CI, dan tautan rilis
   hanya ditulis bila sudah diverifikasi. Bila belum ada, tulis "menyusul".
5. **Jalankan pemeriksaan tautan** (lihat bawah) dan pastikan setiap path yang
   disebut benar-benar ada.
6. **Sebutkan yang tidak diverifikasi.** Bila tes tidak dijalankan di sesi itu,
   tulis sumber angkanya (laporan gerbang, atau hitungan anotasi `@Test`).

## Pemeriksaan tautan dan path

Tautan Markdown relatif serta path dalam backtick harus menunjuk file yang ada.
Jalankan dari akar repo:

```bash
python3 - <<'PY'
import pathlib, re

root = pathlib.Path(".")
files = [pathlib.Path("README.md"), pathlib.Path("SECURITY.md"), *root.glob("docs/*.md")]
missing = []
for doc in files:
    text = doc.read_text(encoding="utf-8")
    targets = re.findall(r"\]\(([^)#]+)", text)
    targets += re.findall(r"`((?:docs|app|scripts|tools|config)/[^`\s]+)`", text)
    for target in targets:
        target = target.strip().rstrip(".,;:")
        if target.startswith(("http://", "https://", "mailto:")):
            continue
        # Path hasil build/generate tidak ada sebelum build dijalankan.
        if target.startswith(("app/build/",)) or "/generated/" in target:
            continue
        if not (doc.parent / target).exists() and not pathlib.Path(target).exists():
            missing.append(f"{doc}: {target}")
print("\n".join(missing) if missing else "OK: semua tautan/path relatif ada")
PY
```

Kegagalan skrip berarti ada path yang sudah dipindahkan atau dihapus; perbaiki
dokumen atau path-nya sebelum merge.

## Contoh yang pernah melenceng

- `SECURITY.md` pernah menyatakan riwayat chat tetap di perangkat setelah
  `Keluar`, padahal `ConversationRepository.logout()` menghapus
  `files/chat` secara rekursif (diperbaiki 2026-11-28).
- `docs/UI-SPEC.md` pernah menyebut dua tombol lampiran dan ikon mikrofon,
  padahal 0.6.0 memakai satu tombol dengan menu **Gambar**/**Berkas** dan tanpa
  mikrofon (diperbaiki 2026-11-28).
- `README.md` masih menyebut 322 tes (angka gerbang 0.5.7) padahal rilis 0.6.0
  memakai 326 tes (diperbaiki 2026-11-28).
