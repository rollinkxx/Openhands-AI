# Agent Pulse and Repository Visibility 0.6.7 — Perbaikan Temuan Audit Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Menghilangkan race sesi, regresi status baca, false unread, dan kegagalan sinkronisasi Agent Pulse yang ditemukan pada audit 0.6.6, menampilkan status koneksi repo GitHub tiap percakapan, lalu merilis 0.6.7 yang terverifikasi.

**Architecture:** Tambahkan batas sesi eksplisit (`sessionEpoch` + `ProfileIdentity`) dan satu jalur tulis profil (`updateProfile`) sehingga respons jaringan dari akun lama tidak pernah menyentuh profil baru. Pisahkan waktu server dari waktu perangkat untuk unread/backoff, lalu jadikan balasan agen satu-satunya sumber preview/unread. Payload daftar yang sama juga membawa `selected_repository`/`repositories`, sehingga badge GitHub dapat ditampilkan tanpa request tambahan; setelah logika inti lulus tes, dedupe daftar, amankan prune, tambah semantics aksesibilitas, dan rilis.

**Tech Stack:** Kotlin, Android SDK 35, Jetpack Compose, Kotlin Coroutines/Flow, OkHttp/MockWebServer, Robolectric, JUnit4, Gradle, ktlint, detekt, Kover, GitHub Actions.

**Spec:** `docs/audits/2026-11-24-agent-pulse-forensic-audit.md`

## Global Constraints

- Branch kerja: `fix/0.6.7-audit`, dibuat dari `main` sebelum Task 1.
- Versi rilis: **0.6.7 / versionCode 39**; tag `agentic-ai-v0.6.7`.
- minSdk 26, targetSdk 35, compileSdk 35; jangan menambah dependency baru.
- Tidak ada perubahan API server, database, atau migrasi SQL.
- Status repo memakai payload `GET /api/v1/app-conversations/search` yang sudah ada; tidak ada request baru per percakapan.
- Profil lama harus tetap terbaca. `lastReadAt` dipertahankan sebagai field legacy; keputusan unread baru memakai timestamp server.
- Tidak boleh ada token, session key, atau isi transcript di log.
- Teks UI baru berbahasa Indonesia; nama tes dan identifier kode berbahasa Inggris.
- Semua task harus lulus `./scripts/verify.sh` sebelum release: tes unit, ktlint, detekt, Android lint (0 error), Kover (baris >= 75%), SBOM, dan R8 release.
- Commit kecil per task. Jangan push/merge/release sebelum task verifikasi akhir.

## Review Focus

1. **Login/logout saat sync berjalan** — respons akun lama tidak boleh muncul di akun baru dan logout tidak boleh menyisakan profil tersimpan.
2. **User mengirim lebih dari 5 pesan setelah balasan agen** — preview tetap balasan agen terakhir; tidak ada unread palsu.
3. **Jam perangkat maju/mundur** — balasan yang sudah dibaca tidak menjadi unread; update baru tidak hilang.
4. **Pagination > 20 halaman, ID duplikat, atau respons kosong** — tidak ada crash key, cursor tidak melompat, transcript tidak terhapus.
5. **Sandbox paused bersamaan dengan waiting/error** — `NEEDS_YOU` dan `ERROR` tetap menang atas `PAUSED`.
6. **Repo GitHub terhubung, tidak terhubung, lalu dikosongkan server** — badge mengikuti data server dan tidak mempertahankan repo lama.

---

### Task 1: Session boundary and list job lifecycle

**Files:**
- Modify: `app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt`
- Test: `app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt`

**Interfaces:**
- Consumes: `TokenStore.Profile.profileId`, `tokens.save/clear`, `scope`, `pulseJob`.
- Produces:
  - `private data class SessionIdentity(val epoch: Int, val profileId: String)`
  - `private val sessionEpoch: AtomicInteger`
  - `private var listSyncJob: Job?`
  - `private fun currentSession(): SessionIdentity?`
  - `private fun isCurrentSession(session: SessionIdentity): Boolean`
  - `private fun updateProfile(expected: SessionIdentity? = null, transform: (TokenStore.Profile) -> TokenStore.Profile)`
  - `private fun launchListSync(current: TokenStore.Profile, source: RefreshSource)`
  - `internal fun pulseCursorForTest(): Long` (test accessor only)

- [ ] **Step 1: Write the failing session-boundary tests**

Add to `ConversationRepositoryTest`:

```kotlin
@Test
fun `logout cancels an in-flight list refresh before another account signs in`() {
    api.serverConversations = listOf("a-1", "a-2")
    api.listDelayMs = 700
    repo.showList()
    await("old list request started") { api.calls.any { it.contains("/app-conversations/search") } }

    repo.logout()
    api.listDelayMs = 0
    api.serverConversations = listOf("b-1")
    repo.login("token-456")

    await("new account listed") { repo.state.value.conversations.any { it.id == "b-1" } }
    Thread.sleep(900)
    assertEquals(
        "old account rows must not leak into the new session",
        listOf("b-1"),
        repo.state.value.conversations.map { it.id },
    )
}

@Test
fun `logout leaves no profile on disk and a new login starts from cursor zero`() {
    api.serverConversations = listOf("a-1")
    api.updatedAtByConversation = mapOf("a-1" to "2030-01-01T00:00:00Z")
    repo.showList()
    await("old cursor observed") { repo.pulseCursorForTest() > 0 }

    repo.logout()
    assertNull(tokens.load())
    assertEquals(0L, repo.pulseCursorForTest())

    api.serverConversations = listOf("b-1")
    api.updatedAtByConversation = mapOf("b-1" to "2026-11-24T00:00:00Z")
    repo.login("token-456")
    await("new account listed") { repo.state.value.conversations.any { it.id == "b-1" } }
    assertTrue(
        "new session must not inherit the old cursor",
        repo.pulseCursorForTest() < Instant.parse("2030-01-01T00:00:00Z").toEpochMilli(),
    )
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: FAIL — `pulseCursorForTest` is missing and/or `a-1` leaks after login.

- [ ] **Step 3: Implement session identity, cancellation, and guarded profile writes**

In `ConversationRepository`:
- Add `sessionEpoch` and `listSyncJob`.
- `currentSession()` returns `profile?.let { SessionIdentity(sessionEpoch.get(), it.profileId) }`.
- `isCurrentSession` compares both epoch and live `profileId`.
- `updateProfile` takes `expected: SessionIdentity?`; inside `synchronized(this)`, return if `expected != null && !isCurrentSession(expected)`.
- `logout()` wraps its profile/token mutation in `synchronized(this)`, calls `sessionEpoch.incrementAndGet()`, `pulseJob?.cancel()`, `listSyncJob?.cancel()`, `syncRunner?.cancel()`, sets both jobs null, resets `pulseCursor = 0`, then clears tokens/profile.
- `login()` success increments `sessionEpoch`, cancels old jobs, resets `pulseCursor = 0`, and only then installs the new profile.
- Replace every `scope.launch { runCatching { syncConversationList(...) } }` with `launchListSync(current, source)`.
- `launchListSync` captures `currentSession()`, stores `listSyncJob`, and passes that session to `syncConversationList`.
- `syncConversationList`, `syncConversationPulse`, and `applySummaries` take/capture a `SessionIdentity`; after each network call, return without merging if `!isCurrentSession(session)`.
- `pulseCursor` writes only when `page.complete` and session is current.
- Remove direct `profile = updated` / `tokens.save(updated)` from `setBackgroundEnabled`; use `updateProfile`.
- Add `internal fun pulseCursorForTest(): Long = pulseCursor`.

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: PASS; both tests green.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt \
        app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt
git commit -m "fix(sync): fence profile writes by session epoch"
```

---

### Task 2: Activation must write the live profile

**Files:**
- Modify: `app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt`
- Test: `app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt`

**Interfaces:**
- Consumes: `updateProfile`, `markConversationRead`, `SessionIdentity`.
- Produces: `activateState` returns the live profile after setting `activeConversationId`; no direct `tokens.save` or `profile =`.

- [ ] **Step 1: Write the failing read-regression test**

```kotlin
@Test
fun `opening a conversation keeps it read after returning to the list`() {
    api.serverConversations = listOf("c-1", "c-2")
    repo.showList()
    await("both rows listed") { repo.state.value.conversations.size == 2 }

    val future = Instant.ofEpochMilli(System.currentTimeMillis() + 60_000).toString()
    api.lateEvents = listOf(
        """{"id":"late-c-2","kind":"MessageEvent","source":"agent",""" +
            """"timestamp":"$future","llm_message":{"role":"assistant",""" +
            """"content":[{"type":"text","text":"laporan siap"}]}}""",
    )
    api.updatedAtByConversation = mapOf("c-2" to future)
    repo.showList()
    await("c-2 unread") { repo.state.value.conversations.first { it.id == "c-2" }.unread }

    repo.openConversation("c-2")
    await("c-2 opened") { repo.state.value.activeConversationId == "c-2" }
    repo.showList()
    await("list visible") { repo.state.value.screen == Screen.LIST }

    val meta = repo.state.value.conversations.first { it.id == "c-2" }
    assertFalse("read row must stay read: $meta", meta.unread)
    val saved = tokens.load()!!.conversations.first { it.id == "c-2" }
    assertFalse("read state must be persisted: $saved", saved.unread)
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: FAIL — `unread` returns true after `showList()`.

- [ ] **Step 3: Replace the stale snapshot write in `activateState`**

In `activateState`:
- Read `val live = profile ?: current`.
- Call `updateProfile(currentSession()) { it.copy(activeConversationId = meta.id) }`.
- Set `val updated = profile ?: live`.
- Remove `tokens.save(updated)` and `profile = updated`.
- Read `freshMeta` from the live profile after the update.
- Keep `activeMeta = freshMeta`.
- Return `updated` for the network phase.

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: PASS; `unread` remains false in state and on disk.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt \
        app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt
git commit -m "fix(list): preserve read state when activating a conversation"
```

---

### Task 3: Agent-only preview and unread model

**Files:**
- Modify: `app/src/main/java/dev/rollink/chat/domain/Model.kt`
- Modify: `app/src/main/java/dev/rollink/chat/data/TokenStore.kt`
- Modify: `app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt`
- Modify: `app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt` (extend `FakeAgentApi` to honor `limit`/`kind__eq`)
- Test: `app/src/test/java/dev/rollink/chat/data/TokenStoreProfileTest.kt` (create)

**Interfaces:**
- Produces on `ConversationMeta`:
  - `val lastSeenAgentReplyAt: Long = 0`
  - `val summaryAttemptAt: Long = 0`
  - `val summaryFailures: Int = 0`
  - `val nextSummaryAttemptAt: Long = 0`
- Produces `private data class SummaryUpdate(val id: String, val agentText: String?, val agentTimestampMs: Long, val serverTs: Long, val ok: Boolean)`.
- `lastReadAt` stays for migration only; it must not drive new unread decisions.

- [ ] **Step 1: Write the failing ownership/migration tests**

Add to `ConversationRepositoryTest`:

```kotlin
@Test
fun `own messages never create unread or replace the agent preview`() {
    api.serverConversations = listOf("c-1")
    api.historyByConversation = mapOf(
        "c-1" to listOf("pesan 1", "pesan 2", "pesan 3", "pesan 4", "pesan 5", "pesan 6"),
    )
    repo.showList()
    await("agent preview") { repo.state.value.conversations.first { it.id == "c-1" }.preview == "balasan c-1" }

    repo.openConversation("c-1")
    await("c-1 opened") { repo.state.value.activeConversationId == "c-1" }
    api.updatedAtByConversation = mapOf("c-1" to "2026-11-25T00:02:00Z")
    repo.showList()
    await("summary refresh settles") { !repo.state.value.listRefreshing }

    val meta = repo.state.value.conversations.first { it.id == "c-1" }
    assertEquals("balasan c-1", meta.preview)
    assertFalse("own messages must not be unread: $meta", meta.unread)
}
```

Create `app/src/test/java/dev/rollink/chat/data/TokenStoreProfileTest.kt`:

```kotlin
@Test
fun `migrate marks already-read rows as seen up to their last agent reply`() {
    val profile = TokenStore.Profile(
        token = "t",
        userId = "u",
        conversations = listOf(
            ConversationMeta(id = "read", unread = false, lastReplyAt = 100, lastReadAt = 50),
            ConversationMeta(id = "unread", unread = true, lastReplyAt = 200, lastReadAt = 0),
        ),
    )

    val migrated = profile.migrate()

    assertEquals(100L, migrated.conversations.first { it.id == "read" }.lastSeenAgentReplyAt)
    assertEquals(0L, migrated.conversations.first { it.id == "unread" }.lastSeenAgentReplyAt)
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest' --tests 'dev.rollink.chat.data.TokenStoreProfileTest'`
Expected: FAIL — fields/functions are missing; own-message test shows false unread.

- [ ] **Step 3: Implement agent-only unread and legacy migration**

- In `FakeAgentApi`, for `events/search` requests with `kind__eq=MessageEvent`, filter to
  message events, apply `sort_order=TIMESTAMP_DESC`, and take `limit` (default 5) before
  returning. This makes the 5-message window real in tests.
- Add the four `ConversationMeta` fields.
- In `TokenStore.Profile.migrate`, for every conversation with `lastSeenAgentReplyAt == 0L && !unread`, set it to `lastReplyAt`; apply this even when `conversations` is non-empty.
- In `summaryFor`, select only `!it.mine && it.text.isNotBlank()`. If none, return `agentText = null`, `agentTimestampMs = 0`.
- In `applySummaries`, only update `preview`, `lastReplyAt`, and `updatedAt` when an agent reply exists.
- Unread rule:
  ```text
  no agent reply               -> keep meta.unread
  viewing active chat          -> false and lastSeenAgentReplyAt = max(...)
  lastSeenAgentReplyAt <= 0    -> false
  agentTimestampMs > seen      -> true
  otherwise                    -> keep meta.unread
  ```
- In `markConversationRead`, set `lastSeenAgentReplyAt = max(lastSeenAgentReplyAt, lastReplyAt)` and `unread = false`; stop using `clock()` for unread.
- Update `ConversationMeta.lastReadAt` comment to “legacy; migration only”.

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest' --tests 'dev.rollink.chat.data.TokenStoreProfileTest'`
Expected: PASS; preview stays “balasan c-1” and unread is false.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/domain/Model.kt \
        app/src/main/java/dev/rollink/chat/data/TokenStore.kt \
        app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt \
        app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt \
        app/src/test/java/dev/rollink/chat/data/TokenStoreProfileTest.kt
git commit -m "fix(pulse): only agent replies drive preview and unread"
```

---

### Task 4: Summary failure backoff and queue fairness

**Files:**
- Modify: `app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt`
- Modify: `app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt` (extend `FakeAgentApi`)

**Interfaces:**
- Produces on `ConversationRepository`:
  - `private data class SummaryCandidate(val id: String, val serverTs: Long, val failures: Int)`
  - `private fun summaryRetryDelayMs(failures: Int): Long`
  - Constants: `SUMMARY_RETRY_BASE_MS = 60_000L`, `SUMMARY_RETRY_MAX_MS = 30 * 60_000L`, `SUMMARY_LOCAL_RETRY_MS = 10 * 60_000L`.
- `summaryFetchedAt` only stores a server timestamp when `serverTs > 0`.
- `nextSummaryAttemptAt` stores a device-clock deadline.

- [ ] **Step 1: Extend the fake API and write the failing fairness test**

In `FakeAgentApi`, add:
```kotlin
@Volatile var summaryFailuresByConversation: Map<String, Int> = emptyMap()
```
When `events/search` has `kind__eq=MessageEvent`, decrement the counter for that conversation and return HTTP 500 while it is positive.

Add a test:

```kotlin
@Test
fun `a failing summary does not starve healthy rows`() {
    api.serverConversations = (1..13).map { "c-$it" }
    api.summaryFailuresByConversation = mapOf("c-1" to 100)
    api.updatedAtByConversation = buildMap {
        put("c-1", "2026-11-25T00:59:00Z")
        (2..13).forEach { put("c-$it", "2026-11-25T00:0${it % 10}:00Z") }
    }
    repo.showList()
    await("first batch settles") { !repo.state.value.listRefreshing }
    repo.showList()

    await("healthy row previews") {
        repo.state.value.conversations.count { it.preview.isNotBlank() } >= 12
    }
    assertTrue(
        "c-1 must not block the queue",
        repo.state.value.conversations.first { it.id == "c-13" }.preview.isNotBlank(),
    )
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: FAIL — `c-13` never gets a preview because failed rows occupy the 12 slots.

- [ ] **Step 3: Implement candidate filtering and backoff**

- Build candidates from rows whose `nextSummaryAttemptAt <= clock()` and either `serverTs > summaryFetchedAt` or blank preview with `summaryFetchedAt == 0`.
- Sort by `failures` ascending, then `serverTs` descending; take 12.
- On success:
  - `summaryFailures = 0`.
  - `summaryFetchedAt = max(old, serverTs)` only when `serverTs > 0`.
  - `nextSummaryAttemptAt = 0` when `serverTs > 0`, otherwise `clock() + SUMMARY_LOCAL_RETRY_MS`.
- On failure:
  - `summaryFailures += 1`.
  - `summaryFetchedAt` unchanged.
  - `nextSummaryAttemptAt = clock() + summaryRetryDelayMs(newFailureCount)`.
- `summaryRetryDelayMs(n) = min(SUMMARY_RETRY_BASE_MS * 2^(n-1), SUMMARY_RETRY_MAX_MS)`.

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: PASS; 12 healthy rows get previews and `c-1` does not monopolize the queue.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt \
        app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt
git commit -m "fix(pulse): back off failed summaries and keep queue fair"
```

---

### Task 5: Start pulse after login and wake it on foreground

**Files:**
- Modify: `app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt`
- Test: `app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt`

**Interfaces:**
- Produces:
  - `private val pulseWake: Channel<Unit>`
  - `private val pulseIntervalMs: Long`
  - `private val pulseBackgroundMs: Long`
  - `internal fun isPulseRunningForTest(): Boolean`
  - `internal fun pulseSyncCountForTest(): Int`
  - Test helper `private fun conversationRepository(pulseIntervalMs: Long, pulseBackgroundMs: Long, foreground: () -> Boolean = { true }): ConversationRepository` that builds a fresh repo against the same `MockWebServer` and a fresh `TokenStore(context, MemorySecretBox())`.
- `startPulse()` sends `pulseWake.trySend(Unit)` when the job is already active.

- [ ] **Step 1: Write the failing lifecycle tests**

```kotlin
@Test
fun `login starts the pulse loop without navigation`() {
    repo.logout()
    assertFalse(repo.isPulseRunningForTest())

    repo.login("token-456")

    await("pulse running after login") { repo.isPulseRunningForTest() }
}

@Test
fun `foreground wakes a sleeping pulse immediately`() {
    var foreground = false
    val fastRepo = conversationRepository(
        pulseIntervalMs = 60_000,
        pulseBackgroundMs = 60_000,
        foreground = { foreground },
    )
    fastRepo.start()
    fastRepo.login("token-456")
    await("signed in") { fastRepo.state.value.phase == Phase.CHAT }
    fastRepo.showList()
    await("initial full sync done") { fastRepo.state.value.lastSyncAt > 0 }

    val before = fastRepo.pulseSyncCountForTest()
    foreground = true
    fastRepo.onForeground()
    await("foreground sync runs now") { fastRepo.pulseSyncCountForTest() > before }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: FAIL — `isPulseRunningForTest` missing; second test times out because the loop sleeps 60 s.

- [ ] **Step 3: Add wakeable pulse loop and call it after login**

- Add constructor params `pulseIntervalMs` / `pulseBackgroundMs` with current constants as defaults.
- Add the test helper `conversationRepository(...)` to `ConversationRepositoryTest`; it must
  call `start()` then leave login to the test, so the “login starts pulse” assertion is real.
- Add `pulseSyncCount: AtomicInteger`; increment it after `applyPulsePage()` returns successfully.
- Add `internal fun pulseSyncCountForTest(): Int = pulseSyncCount.get()`.
- Add `pulseWake = Channel<Unit>(Channel.CONFLATED)`.
- `startPulse()`:
  - If active, `pulseWake.trySend(Unit)` and return.
  - Capture `sessionEpoch`; loop while `isActive && sessionEpoch.get() == captured`.
  - Run one sync when `screen == LIST && isAppForeground()`.
  - Wait with `select { pulseWake.onReceive { }; onTimeout(if (foreground) pulseIntervalMs else pulseBackgroundMs) { } }`.
- `login()` success calls `startPulse()` after profile/state are installed.
- `logout()` cancels and nulls `pulseJob`.
- `onForeground()` calls `startPulse()` (which wakes an active job).
- Add `internal fun isPulseRunningForTest(): Boolean = pulseJob?.isActive == true`.

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: PASS; pulse exists after login and foreground wake updates `lastSyncAt`.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt \
        app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt
git commit -m "fix(pulse): start on login and wake on foreground"
```

---

### Task 6: Status priority for paused rows

**Files:**
- Modify: `app/src/main/java/dev/rollink/chat/domain/AgentPulse.kt`
- Test: `app/src/test/java/dev/rollink/chat/domain/AgentPulseTest.kt`

**Interfaces:**
- `pulseState` priority must be: `NEEDS_YOU`, `ERROR`, `PAUSED`, `WORKING`, `DONE`, `IDLE`.

- [ ] **Step 1: Write the failing status tests**

```kotlin
@Test
fun `needs-you and error win over a paused sandbox`() {
    assertEquals(
        PulseState.NEEDS_YOU,
        pulseState(meta(execution = "waiting_for_confirmation", sandbox = "PAUSED")),
    )
    assertEquals(
        PulseState.ERROR,
        pulseState(meta(execution = "error", sandbox = "PAUSED")),
    )
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.domain.AgentPulseTest'`
Expected: FAIL — both return `PAUSED`.

- [ ] **Step 3: Reorder `pulseState`**

Check `NEEDS_YOU` first, then `ERROR`, then `PAUSED`, then `WORKING`, then `DONE`. Update the KDoc to state that a paused sandbox only outranks stale working/done status.

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.domain.AgentPulseTest'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/domain/AgentPulse.kt \
        app/src/test/java/dev/rollink/chat/domain/AgentPulseTest.kt
git commit -m "fix(pulse): surface needs-you and error before paused"
```

---

### Task 7: List dedupe, empty-response guard, and cursor safety

**Files:**
- Modify: `app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt`
- Test: `app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt`

**Interfaces:**
- Produces:
  - `private var consecutiveEmptyServerLists: Int`
  - `mergeServerConversations` dedupes server rows by `id`.
  - Full-sync cursor advances only when `page.complete`.
  - `ONE empty complete list` keeps local rows; `two consecutive` may prune.

- [ ] **Step 1: Write the failing integrity tests**

```kotlin
@Test
fun `duplicate server ids are merged once`() {
    val merged = repo.mergeServerConversations(
        local = emptyList(),
        server = listOf(AppConversation(id = "c-1"), AppConversation(id = "c-1", title = "dua")),
        pruneMissing = false,
    )
    assertEquals(listOf("c-1"), merged.map { it.id })
}

@Test
fun `one empty complete list keeps local conversations`() {
    api.serverConversations = listOf("c-1")
    repo.showList()
    await("c-1 listed") { repo.state.value.conversations.any { it.id == "c-1" } }

    api.serverConversations = emptyList()
    repo.showList()
    await("refresh finished") { !repo.state.value.listRefreshing }
    assertTrue(repo.state.value.conversations.any { it.id == "c-1" })
}

@Test
fun `an incomplete full sync does not advance the pulse cursor`() {
    api.serverConversations = (1..2_001).map { "c-$it" }
    api.pageSize = 100
    repo.showList()
    await("incomplete refresh finished") { !repo.state.value.listRefreshing }
    assertEquals(0L, repo.pulseCursorForTest())
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: FAIL — duplicate ids remain, empty response deletes `c-1`, cursor advances.

- [ ] **Step 3: Implement dedupe, empty guard, and complete-only cursor**

- In `mergeServerConversations`, use `server.distinctBy { it.id }` before mapping.
- Add `consecutiveEmptyServerLists` counter.
- In `syncConversationList`, if `page.complete && page.items.isEmpty() && local serverSeen rows exist`:
  - First occurrence: keep local data, set `listSyncError` to a new string `list_empty_server_guard`, return without prune.
  - Second consecutive: allow prune and `clearRemotelyDeletedActive`.
  - Reset counter to 0 on any non-empty list.
- Advance `pulseCursor` only when `page.complete`.
- `applyPulsePage` already advances only when complete; keep it.

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: PASS; duplicate merged once, `c-1` survives one empty response, cursor stays 0.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt \
        app/src/main/res/values/strings.xml \
        app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt
git commit -m "fix(list): guard empty and duplicate server lists"
```

---

### Task 8: Accessibility semantics for pulse and unread

**Files:**
- Modify: `app/src/main/java/dev/rollink/chat/ui/AgentPulse.kt`
- Modify: `app/src/main/java/dev/rollink/chat/ui/ConversationListScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/dev/rollink/chat/ConversationListLiveTest.kt`

**Interfaces:**
- Produces `internal fun pulseStateLabelRes(state: PulseState): Int?` (reuse `pulseBadgeRes`).
- Produces `internal fun pulseAccessibilityLabel(state: PulseState): String?` via `stringResource(R.string.cd_pulse_status, label)`.
- Row semantics: `stateDescription` = status label; unread dot exposes `cd_pulse_unread`.

- [ ] **Step 1: Write the failing semantics tests**

In `ConversationListLiveTest` with a `PulseState.NEEDS_YOU` row and `unread=true`:
```kotlin
compose.onNodeWithTag("conversation-row-c-1")
    .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Status agen: Perlu Anda"))
compose.onNodeWithTag("pulse-unread-c-1", useUnmergedTree = true)
    .assertContentDescriptionEquals("Balasan baru")
```

Add a working row test:
```kotlin
compose.onNodeWithTag("conversation-row-c-2")
    .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Status agen: Bekerja"))
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationListLiveTest'`
Expected: FAIL — semantics are absent.

- [ ] **Step 3: Add semantics to the row and unread dot**

- Expose `pulseBadgeRes` as `internal fun pulseStateLabelRes`.
- In `ConversationRow`, compute `val statusLabel = pulseAccessibilityLabel(pulse)`.
- Add `Modifier.semantics(mergeDescendants = true) { if (statusLabel != null) stateDescription = statusLabel }` to the row.
- Add `Modifier.semantics { contentDescription = stringResource(R.string.cd_pulse_unread) }` to the unread dot.
- Use `cd_pulse_status` for the row state description; keep `cd_pulse_unread` on the dot.

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationListLiveTest'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/ui/AgentPulse.kt \
        app/src/main/java/dev/rollink/chat/ui/ConversationListScreen.kt \
        app/src/main/res/values/strings.xml \
        app/src/test/java/dev/rollink/chat/ConversationListLiveTest.kt
git commit -m "feat(a11y): expose pulse status and unread semantics"
```

---

### Task 9: Repository connectivity visibility (F11)

**Files:**
- Modify: `app/src/main/java/dev/rollink/chat/data/Dtos.kt`
- Modify: `app/src/main/java/dev/rollink/chat/domain/Model.kt`
- Modify: `app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt`
- Create: `app/src/main/java/dev/rollink/chat/ui/components/RepoBadge.kt`
- Modify: `app/src/main/java/dev/rollink/chat/ui/ConversationListScreen.kt`
- Modify: `app/src/main/java/dev/rollink/chat/ui/components/ChatHeaderState.kt`
- Modify: `app/src/main/java/dev/rollink/chat/ui/components/ChatTopBar.kt`
- Modify: `app/src/main/java/dev/rollink/chat/ui/ChatScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt`
- Test: `app/src/test/java/dev/rollink/chat/ConversationListLiveTest.kt`
- Test: `app/src/test/java/dev/rollink/chat/ChatScreenRenderTest.kt`

**Interfaces:**
- Produces on `AppConversation`:
  - `@SerialName("selected_repository") val selectedRepository: String? = null`
  - `@SerialName("selected_branch") val selectedBranch: String? = null`
  - `@SerialName("git_provider") val gitProvider: String? = null`
  - `val repositories: List<AppRepository> = emptyList()`
  - `@SerialName("additional_repositories") val additionalRepositories: List<AppRepository> = emptyList()`
- Produces `@Serializable data class AppRepository` with `repository`, `branch`, `gitProvider`, `status`, `primary`, `path`, `folder`, `error`.
- Produces on `ConversationMeta`:
  - `val repoProvider: String? = null`
  - `val repoFullName: String? = null`
  - `val repoBranch: String? = null`
  - `val repoStatus: String? = null`
  - `val hasRepository: Boolean get() = !repoFullName.isNullOrBlank()`
- Produces `@Composable internal fun RepoBadge(provider: String?, fullName: String?, branch: String?, onBrand: Boolean, modifier: Modifier)`.
- Produces `ChatHeaderState.repoProvider`, `repoFullName`, `repoBranch`.

- [ ] **Step 1: Extend the fake API and write the failing repository-mapping tests**

In `FakeAgentApi`, add:
```kotlin
@Volatile var repositoryByConversation: Map<String, String?> = emptyMap()
```
When it emits each search item, include:
```json
"selected_repository": null,
"selected_branch": null,
"git_provider": null,
"repositories": []
```
or, when the map has a value:
```json
"selected_repository": "rollinkxx/Openhands-AI",
"selected_branch": "main",
"git_provider": "github",
"repositories": [{
  "repository": "rollinkxx/Openhands-AI",
  "branch": "main",
  "git_provider": "github",
  "status": "cloned",
  "primary": true
}]
```

Add to `ConversationRepositoryTest`:
```kotlin
@Test
fun `a conversation records its GitHub repository from the server list`() {
    api.serverConversations = listOf("c-1")
    api.repositoryByConversation = mapOf("c-1" to "rollinkxx/Openhands-AI")
    repo.showList()

    await("repo mapped") {
        repo.state.value.conversations.firstOrNull { it.id == "c-1" }?.repoFullName != null
    }
    val meta = repo.state.value.conversations.first { it.id == "c-1" }
    assertEquals("github", meta.repoProvider)
    assertEquals("rollinkxx/Openhands-AI", meta.repoFullName)
    assertEquals("main", meta.repoBranch)
    assertEquals("cloned", meta.repoStatus)
    assertTrue(meta.hasRepository)
}

@Test
fun `a conversation without a repository has no repo data`() {
    api.serverConversations = listOf("c-1")
    repo.showList()
    await("c-1 listed") { repo.state.value.conversations.any { it.id == "c-1" } }

    val meta = repo.state.value.conversations.first { it.id == "c-1" }
    assertNull(meta.repoFullName)
    assertFalse(meta.hasRepository)
}

@Test
fun `clearing the repository on the server clears the local badge`() {
    api.serverConversations = listOf("c-1")
    api.repositoryByConversation = mapOf("c-1" to "rollinkxx/Openhands-AI")
    repo.showList()
    await("repo mapped") { !repo.state.value.conversations.first { it.id == "c-1" }.repoFullName.isNullOrBlank() }

    api.repositoryByConversation = emptyMap()
    repo.showList()
    await("repo cleared") { repo.state.value.conversations.first { it.id == "c-1" }.repoFullName == null }
}
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: FAIL — `AppConversation` cannot parse the repo fields and `ConversationMeta` has no repo fields.

- [ ] **Step 3: Map the API payload into conversation metadata**

- Add `AppRepository` and the new `AppConversation` fields to `Dtos.kt`.
- Add the four repo fields to `ConversationMeta`.
- In `mergeServerRow`, choose the primary repository:
  ```text
  primary = repositories.firstOrNull { it.primary } ?: repositories.firstOrNull()
  fullName = selectedRepository?.takeIf { isNotBlank } ?: primary?.repository
  provider = gitProvider ?: primary?.gitProvider
  branch = selectedBranch ?: primary?.branch
  status = primary?.status
  ```
- Normalize provider to lowercase and blank to null.
- Assign the fields directly, not with `?: base.*`; a server `null` must clear the badge.
- Keep `additionalRepositories` in the DTO for future use; do not add a second API call.

- [ ] **Step 4: Run the mapping tests to verify they pass**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationRepositoryTest'`
Expected: PASS; connected, disconnected, and cleared cases all behave.

- [ ] **Step 5: Write the failing UI tests for list and chat header**

Add to `ConversationListLiveTest`:
```kotlin
compose.onNodeWithTag("repo-chip-c-1", useUnmergedTree = true)
    .assertTextContains("Openhands-AI", substring = true)
compose.onNodeWithTag("repo-chip-c-2", useUnmergedTree = true)
    .assertDoesNotExist()
```
Use a state where `c-1` has `repoProvider = "github"`, `repoFullName = "rollinkxx/Openhands-AI"`,
`repoBranch = "main"`; `c-2` has no repo.

Add a `ChatTopBar` test in `ChatScreenRenderTest` (or a focused `ChatTopBarTest`):
```kotlin
compose.onNodeWithTag("repo-chip-header", useUnmergedTree = true)
    .assertTextContains("Openhands-AI", substring = true)
```
For the no-repo header, assert the muted `Tanpa repo` text exists and has
`contentDescription = "Tidak terhubung ke repo"`.

- [ ] **Step 6: Run the UI tests to verify they fail**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationListLiveTest' --tests 'dev.rollink.chat.ChatScreenRenderTest'`
Expected: FAIL — the chip and header tags do not exist.

- [ ] **Step 7: Implement `RepoBadge` and wire it into the list and header**

- Create `RepoBadge.kt`:
  - Label provider: `github` → `R.string.repo_badge_github` (“GitHub”), other non-blank → `R.string.repo_badge_repo` (“Repo”).
  - Short name: `fullName.substringAfterLast('/')`; full name stays in semantics.
  - `contentDescription = stringResource(R.string.cd_repo_connected, label, fullName)`.
  - Colors: brand tint on list surface; `textOnBrand` tint when `onBrand=true`.
  - If `fullName` is blank, render nothing on list rows.
- In `ConversationRow`, pass repo fields to `ConversationRowPreview` and render
  `RepoBadge(...).testTag("repo-chip-${meta.id}")` before the preview text when present.
- In `ChatHeaderState` add the three repo fields; pass them from `ChatScreen` using
  `activeMeta`. In `ChatTopBar`, render `RepoBadge(..., onBrand = true)` in the title row
  with `testTag("repo-chip-header")` when connected.
- When the active conversation has no repo, render a muted `Tanpa repo` label with
  `contentDescription = stringResource(R.string.cd_repo_none)` in the header.
- Add strings:
  ```xml
  <string name="repo_badge_github">GitHub</string>
  <string name="repo_badge_repo">Repo</string>
  <string name="cd_repo_connected">Terhubung ke %1$s: %2$s</string>
  <string name="cd_repo_none">Tidak terhubung ke repo</string>
  ```
- Do not add a new network request; this data comes from the existing list payload.

- [ ] **Step 8: Run the UI tests to verify they pass**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationListLiveTest' --tests 'dev.rollink.chat.ChatScreenRenderTest'`
Expected: PASS; list row and chat header show the correct repo state.

- [ ] **Step 9: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/data/Dtos.kt \
        app/src/main/java/dev/rollink/chat/domain/Model.kt \
        app/src/main/java/dev/rollink/chat/data/ConversationRepository.kt \
        app/src/main/java/dev/rollink/chat/ui/components/RepoBadge.kt \
        app/src/main/java/dev/rollink/chat/ui/ConversationListScreen.kt \
        app/src/main/java/dev/rollink/chat/ui/components/ChatHeaderState.kt \
        app/src/main/java/dev/rollink/chat/ui/components/ChatTopBar.kt \
        app/src/main/java/dev/rollink/chat/ui/ChatScreen.kt \
        app/src/main/res/values/strings.xml \
        app/src/test/java/dev/rollink/chat/ConversationRepositoryTest.kt \
        app/src/test/java/dev/rollink/chat/ConversationListLiveTest.kt \
        app/src/test/java/dev/rollink/chat/ChatScreenRenderTest.kt
git commit -m "feat(list): show GitHub repository connectivity per conversation"
```

---

### Task 10: Defer F10 polish to 0.6.8

**Files:**
- Modify: `docs/BACKLOG.md`

**Interfaces:**
- No production code changes in 0.6.7.
- F10 remains a tracked follow-up, not a release blocker.

- [ ] **Step 1: Record the deferred items**

Add one row per item to `docs/BACKLOG.md`:
- Pulse header “Diperbarui” does not age while the list is idle.
- `PulseStatsRow` can clip on narrow screens/large font scale.
- Attachment-only agent replies do not produce preview/unread.
- `setBackgroundEnabled` direct profile write is already covered by Task 1; do not list it twice.

- [ ] **Step 2: Verify no release-blocking F10 item remains**

Run: `grep -n "Diperbarui\|PulseStatsRow\|attachment-only" docs/BACKLOG.md`
Expected: the three follow-up rows are present with a 0.6.8 target.

- [ ] **Step 3: Commit**

```bash
git add docs/BACKLOG.md
git commit -m "docs(backlog): defer non-blocking pulse polish"
```

---

### Task 11: Verification, PR, and 0.6.7 release

**Files:**
- Modify: `app/build.gradle.kts` (versionCode 39, versionName 0.6.7)
- Create: `docs/QA-RELEASE-0.6.7.md`
- Modify: `README.md`, `docs/BACKLOG.md`, `docs/SMOKE-TEST.md`
- Modify: `.openhands/memory/MEMORY.md`, `.openhands/memory/2026-11-24.md`

**Interfaces:**
- Release tag: `agentic-ai-v0.6.7`.
- APK asset: `agentic-ai-0.6.7.apk`.
- QA doc records test counts, coverage, lint, APK size, SHA-256, signature, and bytes-identical download.

- [ ] **Step 1: Run full verification**

Run: `./scripts/verify.sh`
Expected: unit tests pass, lint 0 errors, ktlint/detekt green, Kover >= 75%, SBOM green, release APK builds.

- [ ] **Step 2: Bump version and write QA evidence**

Set `versionCode = 39`, `versionName = "0.6.7"`. Create `docs/QA-RELEASE-0.6.7.md` with:
- commit SHA,
- test count and failures,
- lint count,
- Kover line/branch,
- APK size and SHA-256,
- `apksigner verify` v2 result,
- `zipalign -c 4` result,
- download verification.

- [ ] **Step 3: Update user-facing docs**

Update README download link/hash only after the release asset exists. Update BACKLOG: mark F1–F9 fixed; add attachment-only agent reply as a follow-up. Update SMOKE-TEST with a session-switch and unread-persistence check.

- [ ] **Step 4: Commit, push, open PR, and merge after CI**

Create `/tmp/pr-0.6.7.md` with the audit findings table, fix summary, test evidence,
and rollback note. Then:

```bash
git add -A
git commit -m "chore(release): prepare 0.6.7 audit fixes"
git push -u origin fix/0.6.7-audit
GH_TOKEN="$GITHUB_TOKEN" gh pr create --repo rollinkxx/Openhands-AI \
  --base main --head fix/0.6.7-audit \
  --title "fix(pulse): 0.6.7 audit fixes" \
  --body-file /tmp/pr-0.6.7.md
```

Wait until every required check is green. Then merge with a merge commit, switch to
`main`, and fast-forward:

```bash
GH_TOKEN="$GITHUB_TOKEN" gh pr merge --repo rollinkxx/Openhands-AI --merge fix/0.6.7-audit
git switch main
git pull --ff-only origin main
```

- [ ] **Step 5: Publish and verify the release**

Create `/tmp/release-0.6.7.md` with the changelog, known limitations, APK hash, and
verification command. Then build from `main`:

```bash
./gradlew --no-daemon assembleRelease
cp app/build/outputs/apk/release/app-release.apk /tmp/agentic-ai-0.6.7.apk
sha256sum /tmp/agentic-ai-0.6.7.apk
GH_TOKEN="$GITHUB_TOKEN" gh release create agentic-ai-v0.6.7 \
  /tmp/agentic-ai-0.6.7.apk --repo rollinkxx/Openhands-AI --target main \
  --title "Agentic AI 0.6.7 — Audit fixes" --notes-file /tmp/release-0.6.7.md
GH_TOKEN="$GITHUB_TOKEN" gh release download agentic-ai-v0.6.7 \
  --repo rollinkxx/Openhands-AI --pattern 'agentic-ai-0.6.7.apk' \
  --output /tmp/agentic-ai-0.6.7-downloaded.apk
cmp /tmp/agentic-ai-0.6.7.apk /tmp/agentic-ai-0.6.7-downloaded.apk
```

Expected: CI green, tag points to the merge commit, downloaded asset byte-identical.

- [ ] **Step 6: Commit post-release docs**

Update README with the 0.6.7 link/hash, set QA status to released, update memory with the release URL and SHA. Commit and push.

---

## Self-Review

- Spec coverage: F1 → Task 1; F2 → Task 2; F3 → Task 3; F4 → Task 5; F5 → Task 6; F6 → Tasks 3/4; F7 → Task 4; F8 → Task 7; F9 → Task 8; F10 → Task 10; F11 → Task 9. Release → Task 11.
- Review Focus: session switch (Task 1), >5 own messages (Task 3), clock skew (Tasks 3/4), pagination/duplicate/empty (Task 7), paused + needs/error (Task 6).
- Type consistency: `SessionIdentity`, `SummaryUpdate`, `pulseCursorForTest`, `isPulseRunningForTest`, `pulseStateLabelRes` are defined before their consumers.
- No code bodies are prescribed beyond decisions the implementer cannot infer; tests carry exact expected values.
