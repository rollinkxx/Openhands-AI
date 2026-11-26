#!/usr/bin/env python3
"""Writes app/src/main/baseline-prof.txt from the release compilation output.

Run after `./gradlew assembleRelease`:

    python3 scripts/generate_baseline_profile.py > app/src/main/baseline-prof.txt

Class-level rules are used on purpose: they are stable across refactors, and a wrong method
signature in a hand-written rule silently compiles to nothing. Class rules take no flags
(ART rejects them), so the class is simply listed. Only top-level app classes are listed;
synthetic lambda classes and Compose singletons change with every edit.
"""

from pathlib import Path

CLASSES = Path("app/build/tmp/kotlin-classes/release")
SKIP_SUFFIXES = ("WhenMappings",)

HEADER = """# Baseline profile for the app module.
#
# Generated from the release compilation output (app/build/tmp/kotlin-classes/release) so the
# class names are exactly what R8 sees. Class-level rules mark every method of a class hot,
# which is what ART needs to AOT-compile it at install time. Platform and Compose runtime
# classes are already covered by the profile shipped with the OS.
#
# Regenerate (see docs/ACCESSIBILITY.md):
#   ./gradlew assembleRelease
#   python3 scripts/generate_baseline_profile.py > app/src/main/baseline-prof.txt
"""


def app_classes() -> list[str]:
    names = []
    for file in CLASSES.rglob("*.class"):
        internal = file.relative_to(CLASSES).as_posix()[:-len(".class")]
        simple = internal.rsplit("/", 1)[-1]
        if "$" in simple or simple.startswith("ComposableSingletons"):
            continue
        if simple.endswith(SKIP_SUFFIXES):
            continue
        names.append(internal)
    return sorted(names)


def main() -> None:
    names = app_classes()
    if not names:
        raise SystemExit(f"no classes under {CLASSES}; run ./gradlew assembleRelease first")
    print(HEADER, end="")
    for name in names:
        print(f"L{name};")


if __name__ == "__main__":
    main()
