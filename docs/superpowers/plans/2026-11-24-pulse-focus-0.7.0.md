# Pulse Focus 0.7.0 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Raise the product score from 7.4/10 to about 8.2/10 with first-run onboarding, Pulse filters, a Pulse brief sheet, and a distinctive Pulse visual language, then ship 0.7.0 as a verified APK.

**Architecture:** Keep the existing single-activity Compose architecture. Add one pure domain file for brief/filter decisions, one onboarding composable, one brief sheet composable, and extend the existing list/header with callbacks. No new API, permission, telemetry, or dependency.

**Tech Stack:** Kotlin, Jetpack Compose (BOM 2024.12.01), Material 3, Robolectric, JUnit4, Gradle, existing six-gate `scripts/verify.sh`.

**Spec:** `docs/superpowers/specs/2026-11-24-pulse-focus-0.7.0-design.md`

## Global Constraints

- Version: `versionName = "0.7.0"`, `versionCode = 40`.
- All user-visible text comes from `app/src/main/res/values/strings.xml`.
- Every new tappable target is at least 48dp and has a label.
- No new dependencies, permissions, network calls, or telemetry.
- No hardcoded UI strings; `HardcodedStringTest` must pass.
- `scripts/verify.sh` must pass all six gates before release.
- Do not claim physical-device or push-notification coverage that was not run.

## Review Focus

- A user at 200% font scale must still reach **Lanjut/Mulai** on onboarding.
- A filter with zero matches must always offer a way back to **Semua**.
- A stale or missing timestamp must not crash the oldest-waiting calculation.
- Error conversations must appear in **Perlu Anda**, not only in the generic list.
- Opening a brief row must close the sheet and open the exact conversation.

---

### Task 1: Pure Pulse brief and filter decisions

**Files:**
- Create: `app/src/main/java/dev/rollink/chat/domain/PulseBrief.kt`
- Test: `app/src/test/java/dev/rollink/chat/domain/PulseBriefTest.kt`

**Interfaces:**
- Produces: `enum class ConversationFilter { ALL, NEEDS_ATTENTION, WORKING }`
- Produces: `data class PulseBrief(val counts: PulseCounts, val needsAttention: List<ConversationMeta>, val working: List<ConversationMeta>, val oldestWaiting: ConversationMeta?)`
- Produces: `fun pulseBrief(conversations: List<ConversationMeta>): PulseBrief`
- Produces: `fun filterByConversationFilter(conversations: List<ConversationMeta>, filter: ConversationFilter): List<ConversationMeta>`
- Produces: `fun waitingSince(meta: ConversationMeta): Long`

- [ ] **Step 1: Write the failing test**

Create `PulseBriefTest.kt` with tests named:
- `errors count as attention and sort after the oldest waiting`
- `working conversations stay out of the attention list`
- `unknown timestamps sort last`
- `filter keeps only the requested pulse state`
- `brief counts every pulse state`

Assert exact titles/ids and `oldestWaiting?.id`.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.domain.PulseBriefTest'`
Expected: FAIL because `PulseBrief` is unresolved.

- [ ] **Step 3: Implement the domain file**

Use `pulseState` and `pulseCounts`. Attention is `NEEDS_YOU` or `ERROR`. Sort attention by `waitingSince` ascending; unknown timestamps return `Long.MAX_VALUE`. Working is `WORKING` only. Filter returns the same predicate.

- [ ] **Step 4: Run test to verify it passes**

Run the same command. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/domain/PulseBrief.kt app/src/test/java/dev/rollink/chat/domain/PulseBriefTest.kt
git commit -m "feat(pulse): add brief and filter decisions"
```

---

### Task 2: Persist first-run onboarding state

**Files:**
- Modify: `app/src/main/java/dev/rollink/chat/data/AppPrefs.kt`
- Test: `app/src/test/java/dev/rollink/chat/AppPrefsTest.kt`

**Interfaces:**
- Produces: `AppPrefs.onboardingSeen: Boolean` (default `false`).

- [ ] **Step 1: Write failing tests**

Add to `AppPrefsTest`:
- `onboarding is unseen by default`
- `onboarding seen state persists`

Use a distinct prefs name per test.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.AppPrefsTest'`
Expected: FAIL because `onboardingSeen` is unresolved.

- [ ] **Step 3: Implement the preference**

Add a `Boolean` getter/setter backed by `KEY_ONBOARDING = "onboarding_seen"`, default `false`.

- [ ] **Step 4: Run test to verify it passes**

Run the same command. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/data/AppPrefs.kt app/src/test/java/dev/rollink/chat/AppPrefsTest.kt
git commit -m "feat(onboarding): persist first-run state"
```

---

### Task 3: Three-card onboarding before login

**Files:**
- Create: `app/src/main/java/dev/rollink/chat/ui/OnboardingScreen.kt`
- Modify: `app/src/main/java/dev/rollink/chat/MainActivity.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/dev/rollink/chat/OnboardingTest.kt`

**Interfaces:**
- Consumes: `AppPrefs.onboardingSeen`
- Produces: `@Composable fun OnboardingScreen(onDone: () -> Unit, modifier: Modifier = Modifier)`
- Tags: `onboarding-screen`, `onboarding-next`, `onboarding-skip`, `onboarding-back`, `onboarding-page-0/1/2`.

- [ ] **Step 1: Write failing UI tests**

`OnboardingTest` renders `OnboardingScreen` in `RollinkTheme` and asserts:
- first page title and `onboarding-skip` exist;
- next moves to page 2, back returns to page 1;
- last page button is `Mulai` and calls `onDone` once;
- skip calls `onDone` once;
- at 200% font scale the CTA still exists and is clickable.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.OnboardingTest'`
Expected: FAIL because `OnboardingScreen` is unresolved.

- [ ] **Step 3: Implement onboarding**

Build a `Column` with a top brand row and **Lewati**, a weighted scrollable content area with `Crossfade`, a three-dot indicator, and a fixed bottom `PrimaryButton`. Add `BackHandler` for pages > 0. Use `Canvas` for decorative art with `clearAndSetSemantics {}`. Add all strings.

- [ ] **Step 4: Wire `MainActivity`**

In `Root`, read `AppPrefs` with `remember`, keep `onboardingSeen` in `rememberSaveable`, and in `Phase.AUTH` show `OnboardingScreen` when unseen, otherwise `AuthScreen`. Persist before switching.

- [ ] **Step 5: Run tests**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.OnboardingTest' --tests 'dev.rollink.chat.AppLaunchTest'`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/ui/OnboardingScreen.kt app/src/main/java/dev/rollink/chat/MainActivity.kt app/src/main/res/values/strings.xml app/src/test/java/dev/rollink/chat/OnboardingTest.kt
git commit -m "feat(onboarding): explain the product before login"
```

---

### Task 4: Pulse filters and branded header

**Files:**
- Modify: `app/src/main/java/dev/rollink/chat/ui/Palette.kt`
- Modify: `app/src/main/java/dev/rollink/chat/ui/AgentPulse.kt`
- Modify: `app/src/main/java/dev/rollink/chat/ui/ConversationListScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/dev/rollink/chat/ConversationListLiveTest.kt`
- Test: `app/src/test/java/dev/rollink/chat/domain/PaletteTest.kt`

**Interfaces:**
- Consumes: `ConversationFilter`, `filterByConversationFilter`, `PulseBrief`
- Produces: `AgentPulseHeader(conversations, lastSyncAt, nowMs, onOpenBrief)`
- Produces: `PulseFilterBar(selected, counts, onSelect)`
- Tags: `pulse-filter-all`, `pulse-filter-needs`, `pulse-filter-working`, `pulse-filter-empty`.

- [ ] **Step 1: Write failing tests**

Add to `ConversationListLiveTest`:
- two conversations (`waiting_for_confirmation` and `running`) render three filter chips with counts;
- clicking `pulse-filter-needs` hides the working row and shows the waiting row;
- clicking `pulse-filter-working` shows only the working row;
- an error conversation appears under `pulse-section-needs-you`;
- header exposes a click action labelled `Buka ringkasan Agent Pulse`.

Add to `PaletteTest`: `brand` and `brandDeep` both meet 4.5:1 against `textOnBrand` in light and dark.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.ConversationListLiveTest' --tests 'dev.rollink.chat.domain.PaletteTest'`
Expected: FAIL for missing chips/callback.

- [ ] **Step 3: Implement palette and header**

Add `brandDeep` to `Palette`, light `#006B5A`, dark `#111B21`. Render the header with `Brush.horizontalGradient(brand, brandDeep)`, `textOnBrand`, translucent stat chips, a gentle animated working dot, and a **Buka ringkasan →** hint. Make the whole card clickable with `onClickLabel`.

- [ ] **Step 4: Implement filter bar and list filtering**

Add `ConversationFilter` state to `ConversationListScreen`; compute counts from query-filtered conversations; render `PulseFilterBar`; pass the filtered list to `ConversationListBody`. Include `ERROR` in the **Perlu Anda** section. Show a filter-empty message with a **Tampilkan semua percakapan** action.

- [ ] **Step 5: Run tests**

Run the same focused command. Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/ui/Palette.kt app/src/main/java/dev/rollink/chat/ui/AgentPulse.kt app/src/main/java/dev/rollink/chat/ui/ConversationListScreen.kt app/src/main/res/values/strings.xml app/src/test/java/dev/rollink/chat/ConversationListLiveTest.kt app/src/test/java/dev/rollink/chat/domain/PaletteTest.kt
git commit -m "feat(pulse): add focus filters and branded header"
```

---

### Task 5: Pulse brief sheet

**Files:**
- Create: `app/src/main/java/dev/rollink/chat/ui/PulseBriefSheet.kt`
- Modify: `app/src/main/java/dev/rollink/chat/ui/ConversationListScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/dev/rollink/chat/PulseBriefSheetTest.kt`

**Interfaces:**
- Consumes: `PulseBrief`, `ConversationFilter`, `waitingSince`, `elapsedSince`
- Produces: `@Composable fun PulseBriefSheet(brief, lastSyncAt, nowMs, onOpen, onFilter, onDismiss)`
- Tags: `pulse-brief-sheet`, `pulse-brief-oldest`, `pulse-brief-attention`, `pulse-brief-working`, `pulse-brief-filter`.

- [ ] **Step 1: Write failing UI tests**

Render the sheet with one waiting, one error, and one working conversation. Assert:
- the hero says two decisions wait;
- the oldest card shows the waiting title;
- both attention rows are listed;
- clicking a row calls `onOpen` with its id;
- `pulse-brief-filter` calls `onFilter(NEEDS_ATTENTION)`;
- an empty brief shows `Semua tenang`.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.PulseBriefSheetTest'`
Expected: FAIL because `PulseBriefSheet` is unresolved.

- [ ] **Step 3: Implement the sheet**

Use a custom `Dialog` with `usePlatformDefaultWidth = false`, a scrim, and a bottom panel with rounded top corners, `BoxWithConstraints` max height 90%, and vertical scroll. Add a drag handle, title, close action, hero, oldest card, attention rows, working rows, and the filter action. All rows use 48dp minimum and labels.

- [ ] **Step 4: Wire the list**

Keep `briefOpen` state in `ConversationListScreen`; pass `onOpenBrief` to the header; render `PulseBriefSheet` with `pulseBrief(queryFiltered)`; close before opening a conversation or applying a filter.

- [ ] **Step 5: Run tests**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.PulseBriefSheetTest' --tests 'dev.rollink.chat.ConversationListLiveTest'`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/dev/rollink/chat/ui/PulseBriefSheet.kt app/src/main/java/dev/rollink/chat/ui/ConversationListScreen.kt app/src/main/res/values/strings.xml app/src/test/java/dev/rollink/chat/PulseBriefSheetTest.kt
git commit -m "feat(pulse): add actionable brief sheet"
```

---

### Task 6: Accessibility and polish regression

**Files:**
- Modify: `app/src/test/java/dev/rollink/chat/AccessibilityTest.kt`
- Modify: `app/src/test/java/dev/rollink/chat/OnboardingTest.kt`
- Modify: `app/src/main/java/dev/rollink/chat/ui/OnboardingScreen.kt` or list files only if tests find a real defect.

**Interfaces:**
- Consumes: all new composables and tags.

- [ ] **Step 1: Add failing accessibility coverage**

Add tests that render `ConversationListScreen` with a waiting row and assert:
- every tappable node in the list has a label;
- every tappable target is at least 48dp;
- filter chips expose `selected`;
- the header has the brief click label.

Add an onboarding test at 200% font scale that asserts `onboarding-next` is at least 48dp and reachable.

- [ ] **Step 2: Run tests to verify they fail or expose defects**

Run: `./gradlew --no-daemon testDebugUnitTest --tests 'dev.rollink.chat.AccessibilityTest' --tests 'dev.rollink.chat.OnboardingTest'`
Expected: FAIL for any unlabeled/small target; otherwise PASS and proceed.

- [ ] **Step 3: Fix only real defects**

Adjust padding/min height/semantics. Do not weaken assertions.

- [ ] **Step 4: Run tests to verify they pass**

Run the same command. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/test/java/dev/rollink/chat/AccessibilityTest.kt app/src/test/java/dev/rollink/chat/OnboardingTest.kt app/src/main/java/dev/rollink/chat/ui/OnboardingScreen.kt app/src/main/java/dev/rollink/chat/ui/ConversationListScreen.kt
git commit -m "test(a11y): cover pulse controls and onboarding"
```

---

### Task 7: Version, docs, verification, release

**Files:**
- Modify: `app/build.gradle.kts`
- Modify: `README.md`
- Modify: `docs/SMOKE-TEST.md`
- Create: `docs/QA-RELEASE-0.7.0.md`
- Modify: `docs/BACKLOG.md` only if a deferred item changes.

- [ ] **Step 1: Bump version**

Set `versionCode = 40`, `versionName = "0.7.0"`.

- [ ] **Step 2: Update docs**

README: version, download link placeholder, feature history. QA doc: findings, gate table, APK section. Smoke test: onboarding, filters, brief, 200% font, error-in-attention.

- [ ] **Step 3: Run full verification**

Run: `./scripts/verify.sh` with `JAVA_HOME=/workspace/toolchain/jdk21` and `ANDROID_HOME=/workspace/toolchain/android-sdk`.
Expected: six gates green; record exact test count, lint warnings, coverage, APK size and SHA-256.

- [ ] **Step 4: Update QA numbers and README hash**

Replace placeholders with measured values. Run `apksigner verify --verbose` and `zipalign -c 4`.

- [ ] **Step 5: Commit, push, PR, CI, merge, tag, release**

Create branch `feat/0.7.0-pulse-focus`, commit, push, open a non-draft PR, wait for CI, merge, tag `agentic-ai-v0.7.0`, upload `agentic-ai-0.7.0.apk`, re-download and compare bytes, then update QA/README release evidence.

- [ ] **Step 6: Update project memory**

Record the release, exact evidence, and any new pitfalls in `.openhands/memory/`.
