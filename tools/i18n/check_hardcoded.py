#!/usr/bin/env python3
"""Stop new hardcoded Cyrillic strings from entering the Kotlin sources.

The 3.x releases translated every resource file, but ~460 Russian string
literals are still written directly in Kotlin. Those strings ignore the language
picker. Extracting all of them is a per-screen job; this script makes sure the
debt does not grow while that work continues.

Usage:
    python tools/i18n/check_hardcoded.py            # report
    python tools/i18n/check_hardcoded.py --strict   # exit 1 on a regression
    python tools/i18n/check_hardcoded.py --update   # rewrite the baseline

The baseline is a per-file count. A file may keep its existing strings, but it
must not add one. Moving a string to `res/values/strings.xml` lowers the count,
and `--update` records the improvement.
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "app/src/main/java"
BASELINE = Path(__file__).resolve().parent / "hardcoded_baseline.json"

STRING_LITERAL = re.compile(r'"(?:\\.|[^"\\])*"')
CYRILLIC = re.compile(r"[А-Яа-яЁё]")


def counts() -> dict[str, int]:
    result: dict[str, int] = {}
    for path in sorted(SRC.rglob("*.kt")):
        text = path.read_text(encoding="utf-8", errors="ignore")
        # Drop comments: documentation that mentions a Russian word is fine.
        text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
        text = re.sub(r"(?m)^\s*//.*$", "", text)
        found = sum(
            1
            for literal in STRING_LITERAL.findall(text)
            if CYRILLIC.search(literal)
        )
        if found:
            result[str(path.relative_to(ROOT))] = found
    return result


def main(argv: list[str]) -> int:
    current = counts()
    total = sum(current.values())

    if "--update" in argv:
        BASELINE.write_text(json.dumps(current, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print(f"baseline updated: {len(current)} files, {total} hardcoded strings")
        return 0

    baseline = json.loads(BASELINE.read_text(encoding="utf-8")) if BASELINE.exists() else {}
    regressions: list[tuple[str, int, int]] = []
    for path, value in current.items():
        allowed = baseline.get(path, 0)
        if value > allowed:
            regressions.append((path, allowed, value))

    removed = sum(max(0, baseline.get(p, 0) - current.get(p, 0)) for p in baseline)

    for path, allowed, value in regressions:
        print(f"  ! {path}: {value} hardcoded strings (baseline {allowed})")

    print(
        f"hardcoded Cyrillic strings: {total} in {len(current)} files "
        f"(baseline {sum(baseline.values())})"
    )
    if removed:
        print(f"improvement: {removed} string(s) extracted since the baseline")
    if regressions:
        print("\nMove new text to res/values/strings.xml, or run --update if the string must stay.")
        return 1 if "--strict" in argv else 0
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
