# QA rilis 0.6.7 (versionCode 39)

Status: **dirilis** — verifikasi lokal lulus 2026-11-24; PR #31 digabung; tag
`agentic-ai-v0.6.7` dan aset GitHub tersedia.

## Perubahan

Memperbaiki temuan audit Agent Pulse 0.6.6 (F1–F9, F11):

| Temuan | Perbaikan | Bukti tes |
|---|---|---|
| F1 sesi bocor | `sessionEpoch` + `ProfileIdentity`; job daftar/pulse/soket dibatalkan saat logout/login | `a delayed list response cannot resurrect a logged-out account`, `logout leaves no profile on disk and a new login starts from cursor zero` |
| F2 waktu perangkat vs server | unread/backoff memakai timestamp server; `lastReadAt` hanya penanda legacy | `six newer own messages do not replace the agent preview or raise unread`, `a failed summary is backed off before it is retried` |
| F3/F6 preview & unread dari pesan sendiri | preview/unread hanya dari balasan agen, termasuk saat 6 pesan sendiri lebih baru | `six newer own messages do not replace the agent preview or raise unread` |
| F4 balasan agen beruntun | cursor dan timestamp server tidak memundurkan status | `AgentPulseTest`, `ConversationRepositoryTest` |
| F5 status baca regresi | `lastSeenAgentReplyAt` + `markConversationRead` idempoten | `opening a conversation keeps it read after returning to the list` |
| F7 daftar duplikat/kosong | `distinctBy(id)`, prune hanya daftar lengkap, guard dua respons kosong | `duplicate server ids...`, `a suspicious empty server list...` |
| F8 pulse diam | wake saat foreground; retry cepat bila mutex sibuk; cursor reset saat login | `foreground wakes the pulse...`, `login starts the pulse loop` |
| F9 aksesibilitas | `stateDescription` status agen + `contentDescription` titik unread | `ConversationListLiveTest` semantics |
| F11 konektivitas repo | badge GitHub/repo di daftar dan header; “Tanpa repo” di header | `a conversation records its GitHub repository...`, `ConversationListLiveTest`, `ChatTopBarRepoTest` |

F10 (label waktu menua, layout stats sempit, balasan hanya lampiran) ditunda ke 0.6.8
dan dicatat di `docs/BACKLOG.md`.

## Gerbang verifikasi lokal

Perintah: `./scripts/verify.sh` (log `/tmp/verify-0.6.7.log`), 2026-11-24.

- Tes unit + Robolectric: **437 tes, 0 gagal, 0 error, 0 dilewati**.
- ktlint + detekt: **hijau**.
- Android lint debug: **0 error, 76 warning** (fatal on error).
- Kover debug: **baris 6.239/7.400 = 84,31%**; cabang 2.985/5.283 = 56,50%;
  `koverVerifyDebug` hijau (ambang baris 75%).
- SBOM CycloneDX: **hijau**.
- Build debug + release: **hijau**; R8 release hijau.
- APK release: `app/build/outputs/apk/release/app-release.apk`, **2.001.309 byte (1,91 MiB)**.
- SHA-256 kandidat: `28268f442b6786543baabbadb9173e5290d0363fe9c70b957971006de57fdbbe`.
- `apksigner verify --verbose`: **Verifies**, v2 = true (v1/v3/v4 false).
- `zipalign -c 4`: **exit 0**.

## Setelah rilis

Isi bagian ini setelah tag `agentic-ai-v0.6.7` dibuat:

- Commit rilis: `922bf30` (tag `agentic-ai-v0.6.7`; PR #31, merge `72d472e`).
- Ukuran + SHA-256 APK aset: 2.001.309 byte, `28268f442b6786543baabbadb9173e5290d0363fe9c70b957971006de57fdbbe`.
- Verifikasi unduhan byte-identik (`cmp`): **identik**.
- URL aset: `https://github.com/rollinkxx/Openhands-AI/releases/download/agentic-ai-v0.6.7/agentic-ai-0.6.7.apk`
