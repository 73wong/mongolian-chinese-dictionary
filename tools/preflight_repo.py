#!/usr/bin/env python3
"""Pre-release and pre-commit hygiene checks for the public main repository.

Verifies:
1. No tracked file matches blocked internal/secret/binary artifact paths.
2. No markdown links inside README.md or docs/**/*.md point to missing targets.
3. No leftover deprecated Study activity/UI symbol references exist in code or guides.
"""

from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

BLOCKED_PATH_PATTERNS = [
    re.compile(r"(?:^|/)(?:ANTIGRAVITY_HANDOFF|HANDOFF.*|CLAUDE|AGENTS)\.md$", re.I),
    re.compile(r"^docs/mongoltoli-request\.md$"),
    re.compile(r"^(?:collection|verification|automation|promo|release|scans|raw-scans|ocr|correspondence|secrets)/"),
    re.compile(r"^data/review/"),
    re.compile(r"^data/reference-audit\.json$"),
    re.compile(r"\.(?:jks|keystore|p12|pfx|key|pem|apk|aab|apks|sqlite|sqlite3|mp4|mov)$", re.I),
    re.compile(r"(?:^|/)(?:key\.properties|signing\.properties|\.env(?:\..*)?|hosts\.json)$"),
    re.compile(r"(?:^|/)(?:workstation-|decisions-|optional-n-review).*\.(?:json|html)$"),
    re.compile(r"^app/src/main/assets/(?:dictionary\.json|dictionary\.db|audio/)"),
]

DEPRECATED_STUDY_RE = re.compile(
    r"\b(?:StudyActivity|StudyStore|StudyRecordsView|AppNavigation|WordFamilies|WordAudioView|studyOnly)\b"
)


def check_tracked_paths(paths: list[str]) -> list[str]:
    errors = []
    for p in paths:
        for pat in BLOCKED_PATH_PATTERNS:
            if pat.search(p):
                errors.append(f"Blocked tracked path matches {pat.pattern}: {p}")
    return errors


def check_markdown_links() -> list[str]:
    errors = []
    md_files = [ROOT / "README.md"] + sorted((ROOT / "docs").rglob("*.md"))
    link_re = re.compile(r"!?\[[^\]]*\]\(([^)]+)\)")
    for md in md_files:
        if not md.exists():
            continue
        text = md.read_text(encoding="utf-8")
        for m in link_re.finditer(text):
            target = m.group(1).strip().split("#", 1)[0]
            if not target or target.startswith(("http://", "https://", "mailto:")):
                continue
            resolved = (md.parent / target).resolve()
            if not resolved.exists():
                errors.append(f"Broken link in {md.relative_to(ROOT)}: {m.group(1)}")
    return errors


def check_study_symbols() -> list[str]:
    errors = []
    scan_dirs = [ROOT / "app/src/main/java", ROOT / "app/src/androidTest", ROOT / "docs", ROOT / "tools"]
    for base in scan_dirs:
        if not base.exists():
            continue
        for p in sorted(base.rglob("*")):
            if not p.is_file() or p.name == "preflight_repo.py":
                continue
            if p.suffix not in (".java", ".xml", ".md", ".sh", ".py"):
                continue
            txt = p.read_text(encoding="utf-8", errors="ignore")
            if DEPRECATED_STUDY_RE.search(txt):
                errors.append(f"Deprecated Study symbol found in {p.relative_to(ROOT)}")
    return errors


def main() -> int:
    tracked = [
        p for p in subprocess.check_output(["git", "ls-files"], cwd=ROOT, text=True).splitlines()
        if (ROOT / p).exists()
    ]
    # Include untracked non-ignored files so pre-commit catches accidental additions too
    untracked = subprocess.check_output(
        ["git", "ls-files", "--others", "--exclude-standard"], cwd=ROOT, text=True
    ).splitlines()

    errors = []
    errors.extend(check_tracked_paths(tracked + untracked))
    errors.extend(check_markdown_links())
    errors.extend(check_study_symbols())

    if errors:
        for e in errors:
            print(f"[PREFLIGHT FAIL] {e}", file=sys.stderr)
        return 1
    print(f"[PREFLIGHT OK] checked {len(tracked)} tracked + {len(untracked)} untracked files, markdown links clean, zero Study refs.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
