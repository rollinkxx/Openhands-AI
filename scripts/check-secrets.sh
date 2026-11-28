#!/usr/bin/env bash
# Fast, deterministic secret gate for CI. It is not a replacement for a full scanner;
# it blocks the common credential shapes and signing files from entering the repo.
set -euo pipefail

cd "$(dirname "$0")/.."

fail=0

tracked_secrets="$(git ls-files | grep -Ei '(^|/)(keystore|keystore\.properties|local\.properties|\.env|.*\.jks|.*\.p12|.*\.pem|.*\.key)$' || true)"
if [ -n "$tracked_secrets" ]; then
  echo "Secret-bearing files are tracked:" >&2
  echo "$tracked_secrets" >&2
  fail=1
fi

pattern='(ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|sk-[A-Za-z0-9]{20,}|AKIA[0-9A-Z]{16}|BEGIN (RSA|EC|OPENSSH) PRIVATE KEY)'
if git grep -nEI "$pattern" -- . \
  ':!docs' ':!README.md' ':!.openhands' \
  ':!app/src/test/java/dev/rollink/chat/util/RedactTest.kt'; then
  echo "Credential-shaped literal found in tracked source." >&2
  fail=1
fi

if [ "$fail" -ne 0 ]; then
  exit 1
fi
echo "secret gate: clean"
