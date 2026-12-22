#!/usr/bin/env python3
"""Preflight asset size, delta, and streaming-reader checks for batch and release runs."""
from __future__ import annotations
import argparse
from dataclasses import dataclass
import json
from pathlib import Path
import re
import subprocess
import sys
from typing import Optional

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'app/src/main/assets'
JAVA_DIRS = (
    ROOT / 'app/src/main/java/org/example/mongoldictionary',
    ROOT / 'app/src/androidTest/java/org/example/mongoldictionary',
)

# Streaming JsonReader arrays have no fixed byte-buffer limit; fixed reads keep explicit caps.
ASSET_SPECS = {
    'dictionary.json': {'limit': None, 'reader': 'DictionaryStore.loadUncached (JsonReader)'},
    'supplemental-entries.json': {'limit': None, 'reader': 'ReferenceDefinitions.streamArray (JsonReader)'},
    'headword-corrections.json': {'limit': None, 'reader': 'ReferenceDefinitions.streamArray (JsonReader)'},
    'pronunciation-corrections.json': {'limit': None, 'reader': 'ReferenceDefinitions.streamArray (JsonReader)'},
    'cyrillic-additions.json': {'limit': None, 'reader': 'ReferenceDefinitions.streamArray (JsonReader)'},
    'cyrillic-corrections.json': {'limit': None, 'reader': 'ReferenceDefinitions.streamArray (JsonReader)'},
    'reference-resolutions.json': {'limit': None, 'reader': 'ReferenceDefinitions.streamArray (JsonReader)'},
    'definition-corrections.json': {'limit': None, 'reader': 'ReferenceDefinitions.streamArray (JsonReader)'},
    'optional-n-forms.json': {'limit': 1024 * 1024, 'reader': 'OptionalNForms.apply'},
    'ui-en.json': {'limit': 200_000, 'reader': 'UiText.ensureEnglish'},
    'input-guide.json': {'limit': 200_000, 'reader': 'InputGuideActivity.loadGuide'},
    'dictionary-db-version.txt': {'limit': 1024, 'reader': 'IndexedDictionary.open/imported'},
}

EXTERNAL_LIMITS = {
    'DictionaryStore.preview (ZIP entry)': 20 * 1024 * 1024,
    'DictionaryStore.preview (ZIP total)': 64 * 1024 * 1024,
    'StudyStore (study-v1.json)': 10 * 1024 * 1024,
}


@dataclass(frozen=True)
class AssetReport:
    name: str
    limit: Optional[int]
    reader: str
    current_bytes: int
    previous_bytes: Optional[int]
    delta_bytes: Optional[int]
    remaining_bytes: Optional[int]
    pct_used: Optional[float]
    status: str  # STREAMING | OK | WARN | CRITICAL | BLOCKED


def _eval_expr(expr: str) -> int:
    cleaned = expr.replace(' ', '')
    if not re.fullmatch(r'[0-9_*]+', cleaned):
        raise ValueError(f'Unsupported limit expression: {expr}')
    total = 1
    for part in cleaned.split('*'):
        total *= int(part)
    return total


def scan_java_asset_caps(java_dirs=JAVA_DIRS) -> list[dict]:
    """Scan main & androidTest sources for DictionaryStore.read(stream, limit) asset reads."""
    open_rx = re.compile(r'(?:\bassets|getAssets\(\))\.open\(\s*"([^"]+)"\s*\)')
    read_rx = re.compile(r'DictionaryStore\.read\([^,]+,\s*([0-9_* ]+)\s*\)')
    caps = []
    for folder in java_dirs:
        if not folder.is_dir():
            continue
        for path in sorted(folder.rglob('*.java')):
            text = path.read_text(encoding='utf-8')
            lines = text.splitlines()
            for idx, line in enumerate(lines, 1):
                m_read = read_rx.search(line)
                if not m_read:
                    continue
                window = '\n'.join(lines[max(0, idx - 3):idx + 1])
                m_asset = open_rx.search(window)
                asset = m_asset.group(1) if m_asset else None
                if asset and not asset.endswith('test'):
                    caps.append({
                        'file': str(path.relative_to(ROOT)),
                        'line': idx,
                        'asset': asset,
                        'limit': _eval_expr(m_read.group(1)),
                    })
    return caps


def verify_java_caps(java_dirs=JAVA_DIRS) -> list[str]:
    """Assert streaming assets have no fixed read caps and tracked limits match Java code."""
    errors = []
    found = scan_java_asset_caps(java_dirs)
    for item in found:
        spec = ASSET_SPECS.get(item['asset'])
        if spec is None:
            errors.append(f"Untracked bundled asset cap: {item['asset']} ({item['limit']} B) at {item['file']}:{item['line']}")
        elif spec['limit'] is None:
            errors.append(f"Streaming asset still has fixed byte cap: {item['asset']} ({item['limit']} B) at {item['file']}:{item['line']}")
        elif spec['limit'] != item['limit']:
            errors.append(f"Limit mismatch for {item['asset']}: spec={spec['limit']} java={item['limit']} at {item['file']}:{item['line']}")
    return errors


def git_blob_sizes(ref: str = 'HEAD', root: Path = ROOT) -> dict[str, int]:
    """Return committed byte sizes of app/src/main/assets/* at ref, or empty if unavailable."""
    try:
        out = subprocess.check_output(
            ['git', 'ls-tree', '-l', f'{ref}:app/src/main/assets'],
            cwd=root, stderr=subprocess.DEVNULL, text=True,
        )
    except (subprocess.CalledProcessError, FileNotFoundError):
        return {}
    sizes = {}
    for line in out.splitlines():
        parts = line.split()
        if len(parts) >= 5 and parts[3].isdigit():
            sizes[parts[4]] = int(parts[3])
    return sizes


def classify(limit: int | None, cur: int, delta: int | None, *, warn_pct=80.0, critical_pct=90.0) -> tuple[str, int | None, float | None]:
    if limit is None:
        return 'STREAMING', None, None
    rem = limit - cur
    pct = (cur / limit) * 100.0
    if cur > limit:
        return 'BLOCKED', rem, pct
    if pct >= critical_pct or (delta is not None and delta > 0 and rem < delta):
        return 'CRITICAL', rem, pct
    if pct >= warn_pct:
        return 'WARN', rem, pct
    return 'OK', rem, pct


def inspect_assets(
    assets_dir: Path = ASSETS,
    *,
    baseline_sizes: dict[str, int] | None = None,
    baseline_ref: str | None = 'HEAD',
    candidates: dict[str, Path] | None = None,
    warn_pct: float = 80.0,
    critical_pct: float = 90.0,
) -> list[AssetReport]:
    if baseline_sizes is None:
        baseline_sizes = git_blob_sizes(baseline_ref, ROOT) if baseline_ref else {}
    reports = []
    for name, spec in ASSET_SPECS.items():
        path = (candidates or {}).get(name, assets_dir / name)
        if not path.is_file():
            continue
        cur = path.stat().st_size
        prev = baseline_sizes.get(name)
        delta = (cur - prev) if prev is not None else None
        status, rem, pct = classify(spec['limit'], cur, delta, warn_pct=warn_pct, critical_pct=critical_pct)
        reports.append(AssetReport(
            name=name, limit=spec['limit'], reader=spec['reader'],
            current_bytes=cur, previous_bytes=prev, delta_bytes=delta,
            remaining_bytes=rem, pct_used=pct, status=status,
        ))
    return reports


def check_candidate_write(
    asset_name: str,
    raw_bytes: bytes,
    *,
    assets_dir: Path = ASSETS,
    baseline_sizes: dict[str, int] | None = None,
    allow_critical: bool = False,
) -> AssetReport:
    """Validate final serialized UTF-8 byte size BEFORE writing a bundled asset file."""
    spec = ASSET_SPECS.get(asset_name)
    if spec is None:
        raise ValueError(f'Unknown asset: {asset_name}')
    if baseline_sizes is None:
        existing = assets_dir / asset_name
        prev = existing.stat().st_size if existing.is_file() else 0
    else:
        prev = baseline_sizes.get(asset_name, 0)
    cur = len(raw_bytes)
    delta = cur - prev
    status, rem, pct = classify(spec['limit'], cur, delta)
    report = AssetReport(
        name=asset_name, limit=spec['limit'], reader=spec['reader'],
        current_bytes=cur, previous_bytes=prev, delta_bytes=delta,
        remaining_bytes=rem, pct_used=pct, status=status,
    )
    if status == 'BLOCKED':
        raise ValueError(f'{asset_name}: {cur:,} B exceeds hard cap {spec["limit"]:,} B; write blocked')
    if status == 'CRITICAL' and not allow_critical:
        raise ValueError(f'{asset_name}: {cur:,} B ({pct:.1f}%) leaves {rem:,} B vs +{delta:,} B delta; migrate reader before expanding')
    return report


def format_line(r: AssetReport) -> str:
    delta_s = 'n/a' if r.delta_bytes is None else f'{r.delta_bytes:+,}'
    if r.limit is None:
        return f'[{r.status}] {r.name}: {r.current_bytes:,} B (delta {delta_s} B) | {r.reader}'
    return (f'[{r.status}] {r.name}: {r.current_bytes:,} / {r.limit:,} B '
            f'({r.pct_used:.1f}%, rem {r.remaining_bytes:,} B, delta {delta_s} B) | {r.reader}')


def preflight_summary(
    assets_dir: Path = ASSETS,
    *,
    candidates: dict[str, Path] | None = None,
    verify_java: bool = True,
    show_all: bool = False,
) -> tuple[list[AssetReport], list[str], list[str]]:
    errors = verify_java_caps() if verify_java else []
    reports = inspect_assets(assets_dir, candidates=candidates)
    for r in reports:
        if r.status == 'BLOCKED':
            errors.append(format_line(r))
    lines = []
    for r in reports:
        changed = r.delta_bytes not in (None, 0)
        flagged = r.status in ('WARN', 'CRITICAL', 'BLOCKED')
        if show_all or flagged or changed:
            lines.append(format_line(r))
    return reports, errors, lines or ['Preflight OK: no capacity warnings or asset size deltas.']


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--all', action='store_true', help='Print full table including unchanged assets')
    parser.add_argument('--strict', action='store_true', help='Fail on CRITICAL (>=90% or remaining < delta) as well as BLOCKED')
    parser.add_argument('--verify-java', action='store_true', help='Verify fixed byte caps in Java match ASSET_SPECS')
    parser.add_argument('--candidate', action='append', default=[], metavar='ASSET=PATH',
                        help='Check a staged serialized file before overwriting app/src/main/assets/')
    parser.add_argument('--report', type=Path, help='Save full JSON report locally')
    args = parser.parse_args(argv)

    candidates = {}
    for spec in args.candidate:
        if '=' not in spec:
            parser.error(f'Expected ASSET=PATH, got {spec}')
        name, path = spec.split('=', 1)
        if name not in ASSET_SPECS:
            parser.error(f'Unknown asset {name}')
        candidates[name] = Path(path)

    reports = inspect_assets(ASSETS, candidates=candidates or None)
    java_errors = verify_java_caps() if args.verify_java else []
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        payload = {
            'assets': [r.__dict__ for r in reports],
            'external_limits': EXTERNAL_LIMITS,
            'java_cap_errors': java_errors,
        }
        args.report.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

    exit_code = 0
    for err in java_errors:
        print('ERROR:', err, file=sys.stderr)
        exit_code = 2
    printed = False
    for r in reports:
        if r.status == 'BLOCKED':
            exit_code = 2
        elif args.strict and r.status == 'CRITICAL':
            exit_code = max(exit_code, 1)
        changed = r.delta_bytes not in (None, 0)
        flagged = r.status in ('WARN', 'CRITICAL', 'BLOCKED')
        if args.all or changed or flagged or r.name in candidates:
            print(format_line(r))
            printed = True
    if not printed and not java_errors:
        print('Preflight OK: no capacity warnings or asset size deltas.')
    return exit_code


if __name__ == '__main__':
    raise SystemExit(main())
