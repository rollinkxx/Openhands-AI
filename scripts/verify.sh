#!/usr/bin/env bash
# Gate verifikasi lokal: tes, lint, build debug+release ter-sign, cek ukuran & tanda tangan.
set -euo pipefail

export JAVA_HOME="${JAVA_HOME:-/workspace/toolchain/jdk21}"
export ANDROID_HOME="${ANDROID_HOME:-/workspace/toolchain/android-sdk}"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/build-tools/35.0.0:$ANDROID_HOME/platform-tools:$PATH"

cd "$(dirname "$0")/.."

echo "== 1/6 unit + Robolectric tests =="
./gradlew --no-daemon testDebugUnitTest

echo "== 2/6 style (ktlint + detekt) =="
./gradlew --no-daemon ktlintCheck detekt

echo "== 3/6 lint (debug, fatal on error) =="
./gradlew --no-daemon lintDebug

echo "== 4/6 coverage + SBOM =="
./gradlew --no-daemon koverXmlReportDebug koverVerifyDebug cyclonedxBom

echo "== 5/6 builds =="
./gradlew --no-daemon assembleDebug assembleRelease

echo "== 6/6 artefak =="
DEBUG_APK=app/build/outputs/apk/debug/app-debug.apk
RELEASE_APK=app/build/outputs/apk/release/app-release.apk
for apk in "$DEBUG_APK" "$RELEASE_APK"; do
  [ -f "$apk" ] || { echo "MISSING: $apk"; exit 1; }
  awk -v f="$apk" -v b="$(stat -c%s "$apk")" 'BEGIN { printf "%-52s %7.2f MB\n", f, b/1048576 }'
done
apksigner verify "$RELEASE_APK"
apksigner verify "$DEBUG_APK" >/dev/null
zipalign -c 4 "$RELEASE_APK"
sha256sum "$RELEASE_APK"

echo "== hasil tes =="
grep -ho 'tests="[0-9]*" skipped="[0-9]*" failures="[0-9]*" errors="[0-9]*"' \
  app/build/test-results/testDebugUnitTest/*.xml 2>/dev/null || echo "tidak ada XML hasil tes"

echo "== lint =="
grep -E "^[0-9]+ errors, [0-9]+ warnings" app/build/reports/lint-results-debug.txt || true

echo "OK"
