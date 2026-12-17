#!/usr/bin/env python3
"""Build a unified, offline bilingual lexicon index for zero-token sense auditing.

Combines open-license local datasets into collection/lexicon/bilingual-index.sqlite:
  1. Mongolian Wikipedia official SQL dumps (mnwiki-latest-{page,langlinks,redirect}.sql.gz)
     -> direct mn <-> zh, en, ru title alignment (including main-namespace redirects).
  2. Wiktionary Kaikki Mongolian JSONL (collection/lexicon/kaikki-mn.jsonl)
     -> structured POS, English glosses, tags, and Traditional Mongolian forms.

Read-only audit aid: never modifies raw dictionary.json or app assets.
"""
import argparse
import gzip
import json
from pathlib import Path
import re
import sqlite3
import tempfile
import unicodedata

ROOT = Path(__file__).resolve().parents[1]
LEXICON_DIR = ROOT / 'collection/lexicon'
MNWIKI_DIR = LEXICON_DIR / 'mnwiki'
KAIKKI_PATH = LEXICON_DIR / 'kaikki-mn.jsonl'
DEFAULT_OUT = LEXICON_DIR / 'bilingual-index.sqlite'

DISAMBIG_RE = re.compile(r'\s*\([^()]*\)\s*$')


def normalize_mn(text: str) -> str:
    s = unicodedata.normalize('NFC', (text or '').replace('_', ' ').strip())
    s = re.sub(r'\s+', ' ', s)
    return s.casefold()


def strip_disambig(title: str) -> str:
    return DISAMBIG_RE.sub('', title).strip()


def iter_mysql_tuples(text: str):
    """Stream tuples from a MySQL VALUES fragment `(...),(...);` or single-line `(...),`."""
    i = 0
    n = len(text)
    while i < n:
        while i < n and text[i] != '(':
            i += 1
        if i >= n:
            break
        i += 1  # skip '('
        row = []
        while i < n:
            ch = text[i]
            if ch == "'":
                i += 1
                buf = []
                while i < n:
                    c = text[i]
                    if c == '\\' and i + 1 < n:
                        nxt = text[i + 1]
                        if nxt == 'n':
                            buf.append('\n')
                        elif nxt == 'r':
                            buf.append('\r')
                        elif nxt == 't':
                            buf.append('\t')
                        else:
                            buf.append(nxt)
                        i += 2
                    elif c == "'":
                        i += 1
                        break
                    else:
                        buf.append(c)
                        i += 1
                row.append(''.join(buf))
            else:
                start = i
                while i < n and text[i] not in ',)':
                    i += 1
                raw = text[start:i].strip()
                if raw == 'NULL':
                    row.append(None)
                else:
                    try:
                        row.append(int(raw))
                    except ValueError:
                        row.append(raw)
            if i < n and text[i] == ',':
                i += 1
                continue
            if i < n and text[i] == ')':
                i += 1
                break
        yield row
        if i < n and text[i] == ',':
            i += 1
        elif i < n and text[i] == ';':
            break


def iter_mysql_table_rows(fh, table_name: str):
    """Yield parsed tuple rows for `INSERT INTO `table_name` VALUES ...` across single/multi-line dumps."""
    prefix = f'INSERT INTO `{table_name}`'
    in_insert = False
    for line in fh:
        if not in_insert:
            if not line.startswith(prefix):
                continue
            idx = line.find('VALUES')
            if idx == -1:
                continue
            rest = line[idx + len('VALUES'):].strip()
            in_insert = True
            if rest:
                yield from iter_mysql_tuples(rest)
                if rest.endswith(';'):
                    in_insert = False
        else:
            stripped = line.strip()
            if stripped.startswith('('):
                yield from iter_mysql_tuples(stripped)
            if stripped.endswith(';'):
                in_insert = False


def load_mnwiki_dumps(mnwiki_dir: Path):
    """Parse page, redirect, and langlinks dumps for main-namespace articles."""
    page_gz = mnwiki_dir / 'mnwiki-latest-page.sql.gz'
    lang_gz = mnwiki_dir / 'mnwiki-latest-langlinks.sql.gz'
    redir_gz = mnwiki_dir / 'mnwiki-latest-redirect.sql.gz'

    pages = {}          # page_id -> (title_spaces, is_redirect)
    title_to_id = {}    # raw_title_with_underscores -> page_id

    if page_gz.exists():
        with gzip.open(page_gz, 'rt', encoding='utf-8', errors='replace') as fh:
            for row in iter_mysql_table_rows(fh, 'page'):
                if len(row) < 4:
                    continue
                pid, ns, title, is_redir = row[0], row[1], row[2], row[3]
                if ns != 0 or not isinstance(title, str):
                    continue
                clean_title = unicodedata.normalize('NFC', title.replace('_', ' ').strip())
                pages[pid] = (clean_title, bool(is_redir))
                if not is_redir:
                    title_to_id[title] = pid

    redirects = {}      # rd_from_id -> target_title_with_underscores
    if redir_gz.exists():
        with gzip.open(redir_gz, 'rt', encoding='utf-8', errors='replace') as fh:
            for row in iter_mysql_table_rows(fh, 'redirect'):
                if len(row) < 3:
                    continue
                rd_from, rd_ns, rd_title = row[0], row[1], row[2]
                if rd_ns == 0 and rd_from in pages and isinstance(rd_title, str):
                    redirects[rd_from] = rd_title

    lang_map = {}       # page_id -> {'zh': ..., 'en': ..., 'ru': ...}
    wanted_langs = {'zh', 'en', 'ru'}
    if lang_gz.exists():
        with gzip.open(lang_gz, 'rt', encoding='utf-8', errors='replace') as fh:
            for row in iter_mysql_table_rows(fh, 'langlinks'):
                if len(row) < 3:
                    continue
                ll_from, ll_lang, ll_title = row[0], row[1], row[2]
                if ll_from in pages and ll_lang in wanted_langs and isinstance(ll_title, str):
                    lang_map.setdefault(ll_from, {})[ll_lang] = unicodedata.normalize('NFC', ll_title.strip())

    rows = []
    for pid, (mn_title, is_redir) in pages.items():
        target_mn = ''
        links = lang_map.get(pid, {})
        if is_redir:
            target_raw = redirects.get(pid)
            if target_raw and target_raw in title_to_id:
                target_pid = title_to_id[target_raw]
                target_mn = pages[target_pid][0]
                if not links:
                    links = lang_map.get(target_pid, {})
        zh = links.get('zh', '')
        en = links.get('en', '')
        ru = links.get('ru', '')
        if not (zh or en or ru):
            continue
        base_mn = strip_disambig(mn_title)
        rows.append((
            normalize_mn(base_mn),
            mn_title,
            zh,
            en,
            ru,
            1 if is_redir else 0,
            target_mn,
        ))
    return rows


def load_kaikki_jsonl(kaikki_path: Path):
    """Parse structured Wiktionary Mongolian entries from kaikki-mn.jsonl."""
    rows = []
    if not kaikki_path.exists():
        return rows
    with kaikki_path.open('r', encoding='utf-8') as fh:
        for line in fh:
            line = line.strip()
            if not line:
                continue
            d = json.loads(line)
            word = unicodedata.normalize('NFC', (d.get('word') or '').strip())
            if not word:
                continue
            pos = (d.get('pos') or '').strip()
            glosses = []
            tags = set()
            for sense in d.get('senses') or []:
                for g in sense.get('glosses') or []:
                    g = g.strip()
                    if g and g not in glosses:
                        glosses.append(g)
                for t in sense.get('tags') or []:
                    tags.add(t)
            if not glosses:
                continue
            trad_forms = []
            for f in d.get('forms') or []:
                form_str = (f.get('form') or '').strip()
                if any('\u1800' <= ch <= '\u18af' for ch in form_str) and form_str not in trad_forms:
                    trad_forms.append(form_str)
            rows.append((
                normalize_mn(word),
                word,
                pos,
                json.dumps(glosses, ensure_ascii=False),
                json.dumps(sorted(tags), ensure_ascii=False),
                json.dumps(trad_forms, ensure_ascii=False),
            ))
    return rows


def build_index(mnwiki_dir: Path, kaikki_path: Path, out_path: Path):
    wiki_rows = load_mnwiki_dumps(mnwiki_dir)
    kaikki_rows = load_kaikki_jsonl(kaikki_path)

    out_path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=out_path.parent, suffix='.sqlite', delete=False) as tmp:
        tmp_path = Path(tmp.name)

    try:
        conn = sqlite3.connect(tmp_path)
        conn.executescript('''
            CREATE TABLE wiki_links (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                mn_norm TEXT NOT NULL,
                mn_title TEXT NOT NULL,
                zh_title TEXT NOT NULL,
                en_title TEXT NOT NULL,
                ru_title TEXT NOT NULL,
                is_redirect INTEGER NOT NULL,
                target_mn TEXT NOT NULL
            );
            CREATE INDEX idx_wiki_mn_norm ON wiki_links(mn_norm);

            CREATE TABLE kaikki_senses (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                word_norm TEXT NOT NULL,
                word TEXT NOT NULL,
                pos TEXT NOT NULL,
                glosses_json TEXT NOT NULL,
                tags_json TEXT NOT NULL,
                trad_forms_json TEXT NOT NULL
            );
            CREATE INDEX idx_kaikki_word_norm ON kaikki_senses(word_norm);

            CREATE TABLE meta (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            );
        ''')
        conn.executemany(
            'INSERT INTO wiki_links (mn_norm, mn_title, zh_title, en_title, ru_title, is_redirect, target_mn) VALUES (?,?,?,?,?,?,?)',
            wiki_rows,
        )
        conn.executemany(
            'INSERT INTO kaikki_senses (word_norm, word, pos, glosses_json, tags_json, trad_forms_json) VALUES (?,?,?,?,?,?)',
            kaikki_rows,
        )
        zh_cnt = sum(1 for r in wiki_rows if r[2])
        en_cnt = sum(1 for r in wiki_rows if r[3])
        ru_cnt = sum(1 for r in wiki_rows if r[4])
        conn.executemany(
            'INSERT INTO meta (key, value) VALUES (?, ?)',
            [
                ('wiki_total', str(len(wiki_rows))),
                ('wiki_zh', str(zh_cnt)),
                ('wiki_en', str(en_cnt)),
                ('wiki_ru', str(ru_cnt)),
                ('kaikki_total', str(len(kaikki_rows))),
            ],
        )
        conn.commit()
        conn.close()
        tmp_path.replace(out_path)
    except Exception:
        if tmp_path.exists():
            tmp_path.unlink()
        raise

    return {
        'wiki_total': len(wiki_rows),
        'wiki_zh': zh_cnt,
        'wiki_en': en_cnt,
        'wiki_ru': ru_cnt,
        'kaikki_total': len(kaikki_rows),
        'out_path': str(out_path),
    }


def main():
    ap = argparse.ArgumentParser(description='Build unified offline bilingual SQLite index.')
    ap.add_argument('--mnwiki-dir', type=Path, default=MNWIKI_DIR)
    ap.add_argument('--kaikki', type=Path, default=KAIKKI_PATH)
    ap.add_argument('--out', type=Path, default=DEFAULT_OUT)
    args = ap.parse_args()
    stats = build_index(args.mnwiki_dir, args.kaikki, args.out)
    print(json.dumps(stats, ensure_ascii=False, indent=2))


if __name__ == '__main__':
    main()
