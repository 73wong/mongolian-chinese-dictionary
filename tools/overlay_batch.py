#!/usr/bin/env python3
"""Unified, transactional batch overlay engine for dictionary assets and review archives."""
from __future__ import annotations

from contextlib import closing
from dataclasses import dataclass
import csv
import glob
import json
import os
from pathlib import Path
import re
import sqlite3
import tempfile
from typing import Iterable, Optional

from audit_lexicon import format_flags
import check_asset_limits as cal

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'app/src/main/assets'
REVIEW = ROOT / 'data/review'

_MONG_TOKENS = re.compile(r'[\u1800-\u18AF\u202f]+')
_STRUCT_MARKS = re.compile(r'[①-⑳：；◇]')
_BROKEN_PARENS = re.compile(r'\(\)|（）')
_BAD_GLOSS_CYR = re.compile(r'[а-яёөүА-ЯЁӨҮ]{2,}')
_VALID_CYR = re.compile(r"^[А-Яа-яЁёӨөҮү0-9]+(?:[- ][А-Яа-яЁёӨөҮү0-9]+)*(?:\n[А-Яа-яЁёӨөҮү0-9]+(?:[- ][А-Яа-яЁёӨөҮү0-9]+)*)*$")


@dataclass(frozen=True)
class DefinitionEdit:
    id: str
    definition: str
    note: str
    source: str = ''
    allow_mongolian_edit: bool = False
    allow_structure_edit: bool = False
    allow_cyrillic_in_gloss: bool = False


@dataclass(frozen=True)
class CyrillicEdit:
    id: str
    to: str
    note: str
    source: str = ''
    expected_from: Optional[str] = None


@dataclass(frozen=True)
class HeadwordEdit:
    id: str
    mongolian: str
    transliteration: str
    note: str = ''
    source: str = ''
    confirmed_by: str = ''
    confirmed_date: str = ''
    transliteration_aliases: Optional[str] = None


@dataclass(frozen=True)
class PronunciationEdit:
    id: str
    to: str
    reason: str
    expected_from: Optional[str] = None


def dump_json_bytes(obj) -> bytes:
    return (json.dumps(obj, ensure_ascii=False, indent=2) + '\n').encode('utf-8')


def atomic_write(path: Path, data: bytes) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(dir=path.parent, prefix='.tmp-' + path.name + '-')
    tmp = Path(tmp_name)
    try:
        with os.fdopen(fd, 'wb') as stream:
            stream.write(data)
        os.replace(tmp, path)
    except Exception:
        tmp.unlink(missing_ok=True)
        raise


def display_definition(row: dict) -> str:
    return row.get('resolved_definition') or row.get('definition', '')


def validate_definition(old: str, new: str, *, allow_mongolian_edit=False, allow_structure_edit=False, allow_cyrillic_in_gloss=False) -> list[str]:
    errors = []
    if not new or not new.strip():
        errors.append('empty definition')
    if _BROKEN_PARENS.search(new):
        errors.append('empty parentheses')
    old_flags = set(format_flags(old))
    new_flags = [f for f in format_flags(new) if f == 'encoding' or f not in old_flags]
    if new_flags:
        errors.append('format flags: ' + ','.join(new_flags))
    if not allow_structure_edit and _STRUCT_MARKS.findall(old) != _STRUCT_MARKS.findall(new):
        errors.append('changed structural markers (①-⑳：；◇)')
    if not allow_mongolian_edit and _MONG_TOKENS.findall(old) != _MONG_TOKENS.findall(new):
        errors.append('changed traditional Mongolian spans')
    if not allow_cyrillic_in_gloss and _BAD_GLOSS_CYR.search(new) and not _BAD_GLOSS_CYR.search(old):
        errors.append('unexpected Cyrillic text leaked into Chinese definition')
    return errors


class OverlayBatchSession:
    """Load current DB + overlay assets, stage validated edits, preflight check, and write atomically."""

    def __init__(self, *, assets_dir: Path = ASSETS, review_dir: Path = REVIEW, db_path: Optional[Path] = None):
        self.assets_dir = Path(assets_dir)
        self.review_dir = Path(review_dir)
        self.db_path = Path(db_path) if db_path else self.assets_dir / 'dictionary.db'

        self.raw_rows = json.loads((self.assets_dir / 'dictionary.json').read_text(encoding='utf-8'))
        for r in self._load_json_list(self.assets_dir / 'supplemental-entries.json'):
            self.raw_rows.append(r)
        self.raw_by_id = {r['id']: r for r in self.raw_rows}

        with closing(sqlite3.connect(self.db_path.resolve().as_uri() + '?mode=ro&immutable=1', uri=True)) as db:
            self.eff_by_id = {i: json.loads(p) for i, p in db.execute('SELECT id, payload FROM entries')}

        self.def_corr = self._load_json_list(self.assets_dir / 'definition-corrections.json')
        self.cyr_corr = self._load_json_list(self.assets_dir / 'cyrillic-corrections.json')
        self.cyr_add = self._load_json_list(self.assets_dir / 'cyrillic-additions.json')
        self.hw_corr = self._load_json_list(self.assets_dir / 'headword-corrections.json')
        self.pron_corr = self._load_json_list(self.assets_dir / 'pronunciation-corrections.json')
        self.cyr_add_ids = {c['id'] for c in self.cyr_add}

    @staticmethod
    def _load_json_list(path: Path) -> list:
        return json.loads(path.read_text(encoding='utf-8')) if path.is_file() else []

    def cyrillic_origin(self, entry_id: str) -> str:
        raw = self.raw_by_id.get(entry_id)
        if raw and (raw.get('pronunciation_extra') or '').strip():
            return 'base'
        if entry_id in self.cyr_add_ids:
            return 'add'
        return 'none'

    def apply_definitions(
        self,
        edits: Iterable[DefinitionEdit],
        *,
        batch_archive: Optional[Path] = None,
        sync_review_archives: bool = True,
        out_dir: Optional[Path] = None,
        dry_run: bool = False,
        allow_critical: bool = False,
    ) -> dict:
        by_id = {item['id']: item for item in self.def_corr}
        seen_ids = set()
        changes = []
        changed_map = {}

        for edit in edits:
            if edit.id in seen_ids:
                raise ValueError(f'Duplicate edit ID in batch: {edit.id}')
            seen_ids.add(edit.id)
            row = self.eff_by_id.get(edit.id)
            raw = self.raw_by_id.get(edit.id)
            if not row or not raw:
                raise ValueError(f'Unknown entry ID: {edit.id}')
            old = display_definition(row)
            if edit.definition == old:
                continue
            errs = validate_definition(
                old, edit.definition,
                allow_mongolian_edit=edit.allow_mongolian_edit,
                allow_structure_edit=edit.allow_structure_edit,
                allow_cyrillic_in_gloss=edit.allow_cyrillic_in_gloss,
            )
            if errs:
                raise ValueError(f'{edit.id} ({row["transliteration"]}): ' + '; '.join(errs))

            item = by_id.get(edit.id)
            if item is None:
                item = {
                    'id': edit.id,
                    'mongolian': raw['mongolian'],
                    'transliteration': raw['transliteration'],
                    'original': raw['definition'],
                    'definition': edit.definition,
                    'note': edit.note,
                }
                if edit.source:
                    item['source'] = edit.source
                self.def_corr.append(item)
                by_id[edit.id] = item
            else:
                if item.get('transliteration') != raw['transliteration'] or item.get('original') != raw['definition']:
                    raise ValueError(f'Overlay anchor mismatch for {edit.id}')
                if item.get('definition') != old:
                    raise ValueError(f'Existing overlay definition diverges from DB for {edit.id}')
                item['definition'] = edit.definition
                item['note'] = (item.get('note', '') + ('；' if item.get('note') else '') + edit.note) if edit.note else item.get('note', '')
                if edit.source and not item.get('source'):
                    item['source'] = edit.source
            changed_map[edit.id] = item
            changes.append([edit.id, row['mongolian'], row['transliteration'], old, edit.definition, edit.note])

        staged_assets: dict[Path, bytes] = {}
        def_path = self.assets_dir / 'definition-corrections.json'
        def_bytes = dump_json_bytes(self.def_corr)
        report = cal.check_candidate_write(
            'definition-corrections.json', def_bytes,
            assets_dir=self.assets_dir, allow_critical=allow_critical,
        )
        if changed_map:
            staged_assets[def_path] = def_bytes

        # Stage safe JSON-level synchronization of prior data/review/definition-*.json archives.
        staged_reviews: dict[Path, bytes] = {}
        if sync_review_archives and changed_map and self.review_dir.is_dir():
            for path in sorted(self.review_dir.glob('definition-*.json')):
                if batch_archive and path.resolve() == batch_archive.resolve():
                    continue
                items = json.loads(path.read_text(encoding='utf-8'))
                if not isinstance(items, list):
                    continue
                touched = False
                for rec in items:
                    if isinstance(rec, dict) and rec.get('id') in changed_map:
                        updated = changed_map[rec['id']]
                        rec['definition'] = updated['definition']
                        if 'note' in updated:
                            rec['note'] = updated['note']
                        touched = True
                if touched:
                    staged_reviews[path] = dump_json_bytes(items)

        if batch_archive and changed_map:
            staged_reviews[Path(batch_archive)] = dump_json_bytes([changed_map[c[0]] for c in changes])

        if not dry_run:
            if out_dir:
                before_dir = Path(out_dir) / 'before'
                before_dir.mkdir(parents=True, exist_ok=True)
                for p in list(staged_assets) + list(staged_reviews):
                    if p.is_file() and not (before_dir / p.name).exists():
                        atomic_write(before_dir / p.name, p.read_bytes())
                with (Path(out_dir) / 'changes.csv').open('w', encoding='utf-8-sig', newline='') as fp:
                    writer = csv.writer(fp)
                    writer.writerow(['ID', '传统蒙古文', '转写', '原释义', '新释义', '说明'])
                    writer.writerows(changes)
            for p, data in {**staged_assets, **staged_reviews}.items():
                atomic_write(p, data)

        return {
            'changed': len(changes),
            'bytes': len(def_bytes),
            'preflight': report.status,
            'synced_archives': [p.name for p in staged_reviews],
            'dry_run': dry_run,
        }

    def apply_cyrillic(
        self,
        edits: Iterable[CyrillicEdit],
        *,
        corr_archive: Optional[Path] = None,
        add_archive: Optional[Path] = None,
        out_dir: Optional[Path] = None,
        dry_run: bool = False,
        allow_critical: bool = False,
    ) -> dict:
        seen = set()
        new_corr = []
        new_add = []
        in_place_add: dict[str, tuple[str, str]] = {}
        changes = []

        for edit in edits:
            if edit.id in seen:
                raise ValueError(f'Duplicate edit ID: {edit.id}')
            seen.add(edit.id)
            if not _VALID_CYR.fullmatch(edit.to):
                raise ValueError(f'Invalid Khalkha Cyrillic for {edit.id}: {edit.to!r}')
            row = self.eff_by_id.get(edit.id)
            raw = self.raw_by_id.get(edit.id)
            if not row or not raw:
                raise ValueError(f'Unknown entry ID: {edit.id}')
            cur = (row.get('pronunciation_extra') or '').strip()
            if edit.expected_from is not None and cur != edit.expected_from:
                raise ValueError(f'Expected {edit.expected_from!r}, found {cur!r} for {edit.id}')
            if cur == edit.to:
                continue

            origin = self.cyrillic_origin(edit.id)
            if origin == 'none':
                rec = {
                    'id': edit.id,
                    'mongolian': raw['mongolian'],
                    'transliteration': raw['transliteration'],
                    'cyrillic': edit.to,
                    'source': edit.source,
                }
                if edit.note:
                    rec['note'] = edit.note
                new_add.append(rec)
                self.cyr_add.append({k: v for k, v in rec.items() if k != 'note'})
                self.cyr_add_ids.add(edit.id)
            elif origin == 'base':
                rec = {
                    'id': edit.id,
                    'mongolian': raw['mongolian'],
                    'transliteration': raw['transliteration'],
                    'from': cur,
                    'to': edit.to,
                    'source': edit.source,
                    'note': edit.note,
                }
                new_corr.append(rec)
                self.cyr_corr.append(rec)
            else:
                in_place_add[edit.id] = (cur, edit.to)
            changes.append([edit.id, origin, row['mongolian'], row['transliteration'], cur, edit.to, edit.note])

        if in_place_add:
            updated_adds = 0
            for c in self.cyr_add:
                if c['id'] in in_place_add and c['cyrillic'] == in_place_add[c['id']][0]:
                    c['cyrillic'] = in_place_add[c['id']][1]
                    updated_adds += 1
            if updated_adds < len(in_place_add):
                raise ValueError('Failed to match all in-place cyrillic-additions entries')

        staged_assets: dict[Path, bytes] = {}
        staged_reviews: dict[Path, bytes] = {}
        if new_corr:
            b = dump_json_bytes(self.cyr_corr)
            cal.check_candidate_write('cyrillic-corrections.json', b, assets_dir=self.assets_dir, allow_critical=allow_critical)
            staged_assets[self.assets_dir / 'cyrillic-corrections.json'] = b
            if corr_archive:
                staged_reviews[Path(corr_archive)] = dump_json_bytes(new_corr)
        if new_add or in_place_add:
            b = dump_json_bytes(self.cyr_add)
            cal.check_candidate_write('cyrillic-additions.json', b, assets_dir=self.assets_dir, allow_critical=allow_critical)
            staged_assets[self.assets_dir / 'cyrillic-additions.json'] = b
            if new_add and add_archive:
                staged_reviews[Path(add_archive)] = dump_json_bytes(new_add)
            if in_place_add and self.review_dir.is_dir():
                for path in sorted(self.review_dir.glob('cyrillic-[0-9]*.json')):
                    items = json.loads(path.read_text(encoding='utf-8'))
                    touched = False
                    for rec in items:
                        eid = rec.get('id')
                        if eid in in_place_add and rec.get('cyrillic') == in_place_add[eid][0]:
                            rec['cyrillic'] = in_place_add[eid][1]
                            touched = True
                    if touched:
                        staged_reviews[path] = dump_json_bytes(items)

        if not dry_run:
            if out_dir:
                before_dir = Path(out_dir) / 'before'
                before_dir.mkdir(parents=True, exist_ok=True)
                for p in list(staged_assets) + list(staged_reviews):
                    if p.is_file() and not (before_dir / p.name).exists():
                        atomic_write(before_dir / p.name, p.read_bytes())
                with (Path(out_dir) / 'cyrillic-changes.csv').open('w', encoding='utf-8-sig', newline='') as fp:
                    writer = csv.writer(fp)
                    writer.writerow(['ID', '来源', '传统蒙古文', '转写', '原拼写', '新拼写', '说明'])
                    writer.writerows(changes)
            for p, data in {**staged_assets, **staged_reviews}.items():
                atomic_write(p, data)

        return {
            'changed': len(changes),
            'new_corrections': len(new_corr),
            'in_place_additions': len(in_place_add),
            'new_additions': len(new_add),
            'synced_archives': [p.name for p in staged_reviews],
            'dry_run': dry_run,
        }

    def apply_headwords_and_pronunciations(
        self,
        hw_edits: Iterable[HeadwordEdit] = (),
        pron_edits: Iterable[PronunciationEdit] = (),
        *,
        hw_archive: Optional[Path] = None,
        pron_archive: Optional[Path] = None,
        append_archive: bool = False,
        sync_definition_overlays: bool = True,
        out_dir: Optional[Path] = None,
        dry_run: bool = False,
        allow_critical: bool = False,
    ) -> dict:
        hw_by_id = {item['id']: item for item in self.hw_corr}
        pron_by_id = {item['id']: item for item in self.pron_corr}
        new_hw = []
        new_pron = []
        changed_tr: dict[str, str] = {}
        hw_changes = []
        pron_changes = []
        seen_hw = set()
        seen_pron = set()

        for edit in hw_edits:
            if edit.id in seen_hw:
                raise ValueError(f'Duplicate headword edit ID: {edit.id}')
            seen_hw.add(edit.id)
            row = self.eff_by_id.get(edit.id)
            raw = self.raw_by_id.get(edit.id)
            if not row or not raw:
                raise ValueError(f'Unknown entry ID: {edit.id}')
            cur_m, cur_t = row['mongolian'], row['transliteration']
            if cur_m == edit.mongolian and cur_t == edit.transliteration:
                continue
            item = hw_by_id.get(edit.id)
            if item is None:
                rec = {
                    'id': edit.id,
                    'original_mongolian': raw['mongolian'],
                    'original_transliteration': raw['transliteration'],
                    'mongolian': edit.mongolian,
                    'transliteration': edit.transliteration,
                }
                if edit.transliteration_aliases:
                    rec['transliteration_aliases'] = edit.transliteration_aliases
                if edit.confirmed_by:
                    rec['confirmed_by'] = edit.confirmed_by
                if edit.confirmed_date:
                    rec['confirmed_date'] = edit.confirmed_date
                if edit.source:
                    rec['source'] = edit.source
                if edit.note:
                    rec['note'] = edit.note
                self.hw_corr.append(rec)
                hw_by_id[edit.id] = rec
            else:
                if item.get('original_mongolian') != raw['mongolian'] or item.get('original_transliteration') != raw['transliteration']:
                    raise ValueError(f'Headword anchor mismatch for {edit.id}')
                item['mongolian'] = edit.mongolian
                item['transliteration'] = edit.transliteration
                if edit.transliteration_aliases:
                    item['transliteration_aliases'] = edit.transliteration_aliases
                else:
                    item.pop('transliteration_aliases', None)
                if edit.note:
                    item['note'] = edit.note
                rec = item
            new_hw.append(rec)
            if edit.transliteration != cur_t:
                changed_tr[edit.id] = edit.transliteration
            hw_changes.append([edit.id, cur_m, cur_t, edit.mongolian, edit.transliteration, edit.note])

        for edit in pron_edits:
            if edit.id in seen_pron:
                raise ValueError(f'Duplicate pronunciation edit ID: {edit.id}')
            seen_pron.add(edit.id)
            row = self.eff_by_id.get(edit.id)
            raw = self.raw_by_id.get(edit.id)
            if not row or not raw:
                raise ValueError(f'Unknown entry ID: {edit.id}')
            cur_ipa = row.get('pronunciation') or ''
            if edit.expected_from is not None and cur_ipa != edit.expected_from:
                raise ValueError(f'Expected IPA {edit.expected_from!r}, found {cur_ipa!r} for {edit.id}')
            if cur_ipa == edit.to:
                continue
            item = pron_by_id.get(edit.id)
            if item is None:
                rec = {
                    'id': edit.id,
                    'transliteration': raw['transliteration'],
                    'from': raw.get('pronunciation') or '',
                    'to': edit.to,
                    'reason': edit.reason,
                }
                self.pron_corr.append(rec)
                pron_by_id[edit.id] = rec
            else:
                if item.get('transliteration') != raw['transliteration'] or item.get('from') != (raw.get('pronunciation') or ''):
                    raise ValueError(f'Pronunciation anchor mismatch for {edit.id}')
                item['to'] = edit.to
                item['reason'] = edit.reason
                rec = item
            new_pron.append(rec)
            pron_changes.append([edit.id, raw['transliteration'], cur_ipa, edit.to, edit.reason])

        def merge_archive_bytes(archive_path: Path, recs: list[dict]) -> bytes:
            if not append_archive or not archive_path.is_file():
                return dump_json_bytes(recs)
            existing = json.loads(archive_path.read_text(encoding='utf-8'))
            by_id = {x['id']: i for i, x in enumerate(existing) if isinstance(x, dict) and 'id' in x}
            for rec in recs:
                if rec['id'] in by_id:
                    existing[by_id[rec['id']]] = rec
                else:
                    by_id[rec['id']] = len(existing)
                    existing.append(rec)
            return dump_json_bytes(existing)

        def sync_tr_records(records: list, mapping: dict[str, str]) -> bool:
            touched = False
            for rec in records:
                if isinstance(rec, dict) and rec.get('id') in mapping and rec.get('transliteration') != mapping[rec['id']]:
                    rec['transliteration'] = mapping[rec['id']]
                    touched = True
            return touched

        staged_assets: dict[Path, bytes] = {}
        staged_reviews: dict[Path, bytes] = {}
        if new_hw:
            b = dump_json_bytes(self.hw_corr)
            cal.check_candidate_write('headword-corrections.json', b, assets_dir=self.assets_dir, allow_critical=allow_critical)
            staged_assets[self.assets_dir / 'headword-corrections.json'] = b
            if hw_archive:
                staged_reviews[Path(hw_archive)] = merge_archive_bytes(Path(hw_archive), new_hw)
        if new_pron:
            b = dump_json_bytes(self.pron_corr)
            cal.check_candidate_write('pronunciation-corrections.json', b, assets_dir=self.assets_dir, allow_critical=allow_critical)
            staged_assets[self.assets_dir / 'pronunciation-corrections.json'] = b
            if pron_archive:
                staged_reviews[Path(pron_archive)] = merge_archive_bytes(Path(pron_archive), new_pron)

        # Keep downstream overlays and review archives aligned so archives and review_dictionary.py stay conflict-free.
        if sync_definition_overlays and changed_tr:
            downstream = (
                (self.def_corr, 'definition-corrections.json', 'definition-*.json'),
                (self.cyr_corr, 'cyrillic-corrections.json', 'cyrillic-corrections-*.json'),
                (self.cyr_add, 'cyrillic-additions.json', 'cyrillic-[0-9]*.json'),
            )
            for records, asset_name, review_glob in downstream:
                if sync_tr_records(records, changed_tr):
                    b = dump_json_bytes(records)
                    cal.check_candidate_write(asset_name, b, assets_dir=self.assets_dir, allow_critical=allow_critical)
                    staged_assets[self.assets_dir / asset_name] = b
                if self.review_dir.is_dir():
                    for path in sorted(self.review_dir.glob(review_glob)):
                        items = json.loads(path.read_text(encoding='utf-8'))
                        if isinstance(items, list) and sync_tr_records(items, changed_tr):
                            staged_reviews[path] = dump_json_bytes(items)

        if not dry_run:
            if out_dir:
                before_dir = Path(out_dir) / 'before'
                before_dir.mkdir(parents=True, exist_ok=True)
                for p in list(staged_assets) + list(staged_reviews):
                    if p.is_file() and not (before_dir / p.name).exists():
                        atomic_write(before_dir / p.name, p.read_bytes())
                if hw_changes:
                    with (Path(out_dir) / 'headword-changes.csv').open('w', encoding='utf-8-sig', newline='') as fp:
                        w = csv.writer(fp)
                        w.writerow(['ID', '原蒙文', '原转写', '新蒙文', '新转写', '说明'])
                        w.writerows(hw_changes)
                if pron_changes:
                    with (Path(out_dir) / 'pronunciation-changes.csv').open('w', encoding='utf-8-sig', newline='') as fp:
                        w = csv.writer(fp)
                        w.writerow(['ID', '原转写', '原音标', '新音标', '原因'])
                        w.writerows(pron_changes)
            for p, data in {**staged_assets, **staged_reviews}.items():
                atomic_write(p, data)

        return {
            'headwords': len(hw_changes),
            'pronunciations': len(pron_changes),
            'synced_archives': [p.name for p in staged_reviews],
            'dry_run': dry_run,
        }
