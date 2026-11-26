# Accessibility audit and startup profile (2026-11-26)

Everything below was measured on this tree, not assumed. The checks that can be automated are
tests, so they fail the build when they regress.

## What the audit found and what changed

| Finding | Evidence | Fix |
| --- | --- | --- |
| `TextAction` buttons were 38dp tall | padding 10dp + 14sp line | `heightIn(min = 48.dp)` and centred content |
| Message bubbles were 43–45.5dp tall although they are tappable for selection | `AccessibilityTest` bounds check | `heightIn(min = 48.dp)` on the clickable bubble |
| The composer's editable node was 19dp tall (only the surrounding pill was 48dp) | `AccessibilityTest` bounds check | field gets `heightIn(min = 48.dp)`; the 12dp inset moved into the decoration box |
| Every tappable element carries a label | semantics walk over the chat screen | already true; now enforced by a test |
| The chat screen survives a 200% font scale | Compose test with `Density(fontScale = 2f)` | no clipping found |

Guarded by `app/src/test/java/dev/rollink/chat/AccessibilityTest.kt`:

- `every tappable element carries text or a content description`
- `every tappable target is at least 48dp in both directions`
- `the chat screen survives a 200 percent font scale`

These tests walk the real semantics tree, so a new icon button without a
`contentDescription`, or a shrink-wrapped button, fails CI.

## Still manual

- TalkBack pass on a real device: reading order of the transcript, the selection sheet and the
  memory preview are not asserted by any test.
- Contrast ratios: the palette is hand-tuned; `LightPalette`/`DarkPalette` have not been
  measured against WCAG AA (4.5:1 body, 3:1 large text) with a tool.

Both are recorded in `docs/BACKLOG.md` instead of being quietly assumed to be fine.

## Baseline profile

`app/src/main/baseline-prof.txt` lists the 57 top-level app classes as hot. AGP compiles it into
`assets/dexopt/baseline.prof` (4,120 bytes) and `assets/dexopt/baseline.profm` (536 bytes) inside
the release APK, and `androidx.profileinstaller` installs it on first run (Android 12+ also picks
it up through the Play Store cloud profiles).

Verify the APK really carries it:

```
python3 - <<'PY'
import zipfile
with zipfile.ZipFile("app/build/outputs/apk/release/app-release.apk") as z:
    print([n for n in z.namelist() if "dexopt" in n])
PY
```

Regenerate after the startup path changes materially:

```
./gradlew assembleRelease
python3 scripts/generate_baseline_profile.py > app/src/main/baseline-prof.txt
```

The generator reads `app/build/tmp/kotlin-classes/release`, so the rules always match what R8
sees. Class rules carry no flags: ART rejects `HSPL...;` for a class rule (it did, loudly).

### Upgrading to a measured profile

A macrobenchmark-generated profile records the methods the app actually calls during startup and
beats a class-level list. It needs a `com.android.test` module with `BaselineProfileRule` and an
emulator with API 28+ (no Play Store image), which is why it is not part of the default CI job:

1. Add a `:baselineprofile` module with `com.android.test`, `androidx.benchmark.macro.junit4`
   and `androidx.baselineprofile` plugins.
2. Write a `BaselineProfileRule.collect` test that drives cold start, opening the conversation
   list and sending a message.
3. `./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest`
4. Copy the generated `app/src/release/generated/baselineProfiles/baseline-prof.txt` over
   `app/src/main/baseline-prof.txt` and commit it.

Until that exists, the class-level profile is the honest floor: it AOT-compiles the app's own
code without claiming a measured win that was never measured.
