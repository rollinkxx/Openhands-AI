# Sisa pekerjaan (per 2026-11-26, setelah 0.5.0)

Diurutkan menurut risiko. Status jujur: hanya yang bertanda ✅ yang sudah ada bukti.

## Menunggu keputusan pemilik

1. **Visibilitas repo rilis**: tetap **privat** (keputusan pemilik 2026-11-24). Tautan
   GitHub memang meminta login; APK dibagikan lewat mirror.
2. **Konfirmasi unduhan di perangkat**: **tidak perlu** (keputusan pemilik 2026-11-24).
3. **Tampilan penalaran**: ✅ diganti chip aktivitas pada 0.4.5. Penalaran tidak ditampilkan;
   aktivitas alat diringkas dan bisa dibuka lewat chip. 0.5.0 menambah kontrol jeda/lanjutkan
   agen dan badge context window. Menunggu hasil uji pemilik.

## Peningatan mutu (bukan bug)

4. `ModifierParameter` (2) — parameter `Modifier` belum jadi parameter opsional pertama di
   `ChatComposer` dan `ChatScreen`.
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
12. Uji end-to-end jeda/lanjutkan agen dan badge context terhadap server OpenHands sungguhan;
    saat ini bentuk event `stats`/`full_state` hanya diuji dengan fixture.
13. Unggah gambar dari perangkat belum ada; 0.5.0 baru menampilkan gambar yang dikirim agen.

## Accessibility (added 2026-11-26)

- TalkBack pass on hardware: transcript reading order, selection sheet, memory preview,
  context badge, pause/resume, dan indikator mengetik.
- Measure `LightPalette`/`DarkPalette` contrast against WCAG AA and adjust the tokens that fail.
