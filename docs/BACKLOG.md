# Sisa pekerjaan (per 2026-11-26, setelah 0.4.3)

Diurutkan menurut risiko. Status jujur: hanya yang bertanda ✅ yang sudah ada bukti.

## Menunggu keputusan pemilik

1. **Visibilitas repo rilis**: repo `rollinkxx/Openhands-AI` masih privat, jadi tautan
   GitHub meminta login. Perlu keputusan untuk menjadikannya publik.
2. **Konfirmasi unduhan di perangkat**: APK besar (~1,6 MB) belum ada layar konfirmasi
   sebelum mengunduh.
3. **Tampilan penalaran**: dipilih "tiga baris + dialog" pada 0.4.4. Bila setelah dipakai
   terasa terlalu panjang/pendek, jumlah baris tinggal diubah di `ThinkingRow`.

## Peningatan mutu (bukan bug)

4. `ModifierParameter` (3) — parameter `Modifier` belum jadi parameter opsional pertama di
   `ChatComposer` dan komponen lain.
5. `UseTomlInstead` (3) — tiga string dependensi masih liter di `app/build.gradle.kts`.
6. `IconLauncherShape` (5) — ikon peluncur mengisi seluruh persegi.
7. `UnusedResources` (1) — `R.color.ic_launcher_background` tidak dipakai.
8. `ObsoleteSdkInt` — folder `mipmap-anydpi-v26` berlebihan karena `minSdk = 26`.

## Cakupan tes yang belum ada

9. Tes instrumentasi untuk `ConversationRepository` (soket, retry, 401) — saat ini hanya
   diuji di JVM dengan fake API.
10. Alur end-to-end dengan server OpenHands sungguhan di emulator (butuh token akun).
11. Uji unjuk kerja (WorkManager `SyncWorker`) di perangkat — retry baru diuji lewat
    pembacaan kode, belum ada tes.

## Accessibility (added 2026-11-26)

- TalkBack pass on hardware: transcript reading order, selection sheet, memory preview.
- Measure `LightPalette`/`DarkPalette` contrast against WCAG AA and adjust the tokens that fail.
