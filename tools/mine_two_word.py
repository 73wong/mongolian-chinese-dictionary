#!/usr/bin/env python3
"""Offline discovery and frequency ranking of uninflected two-word Cyrillic candidates.

Reads only compiled dictionary.db and local review-only toli-glosses.sqlite.
Outputs a review-only TSV under collection/lexicon/ (git-ignored) and prints summary stats.
"""
import argparse
from collections import Counter, defaultdict
import csv
import json
from pathlib import Path
import re
import sqlite3
import unicodedata

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'app/src/main/assets'
TOLI_DB = ROOT / 'collection/lexicon/public-pairs/toli-glosses.sqlite'
OUT_TSV = ROOT / 'collection/lexicon/two-word-candidates.tsv'
OPTIONAL = '(᠊ᠨ)'
CYR_WORD = re.compile(r'^[а-яёөү]+$')


def load_dictionary():
    with sqlite3.connect((ASSETS / 'dictionary.db').resolve().as_uri() + '?mode=ro', uri=True) as db:
        return [json.loads(x) for x, in db.execute('SELECT payload FROM entries ORDER BY pos')]


def mine(limit=0):
    rows = load_dictionary()
    # 1. Single-word traditional -> unambiguous Khalkha Cyrillic map
    word_map = defaultdict(set)
    for r in rows:
        mn = unicodedata.normalize('NFC', r['mongolian'])
        cyr = (r.get('pronunciation_extra') or '').strip()
        if not cyr or ' ' in mn or '\u202f' in mn:
            continue
        stem = mn[:-len(OPTIONAL)] if mn.endswith(OPTIONAL) else mn
        c = cyr.split('\n')[0].strip()
        if mn.endswith(OPTIONAL):
            c = re.sub(r'\((н|ан|эн|өн|амин)\)$', '', c)
        if CYR_WORD.fullmatch(c):
            word_map[stem].add(c)

    # 2. Bigram frequency in original definitions & examples
    bigram_freq = Counter()
    for r in rows:
        for span in re.findall(r'[ᠠ-ᡂ᠋-᠎ ]+', r.get('definition', '')):
            words = span.split()
            bigram_freq.update(a + ' ' + b for a, b in zip(words, words[1:]))

    # 3. Exact 2-word Toli headwords
    toli_two = defaultdict(list)
    with sqlite3.connect(TOLI_DB.resolve().as_uri() + '?mode=ro', uri=True) as tdb:
        for hid, word, title, text in tdb.execute(
            "SELECT id, word, title, substr(text, 1, 200) FROM gloss WHERE word LIKE '% %' ORDER BY id"
        ):
            if len(word.split()) == 2:
                toli_two[word].append((hid, title, text))

    # 4. Find missing-Cyrillic uninflected 2-word entries matching Toli headwords
    results = []
    for r in rows:
        if (r.get('pronunciation_extra') or '').strip():
            continue
        mn = unicodedata.normalize('NFC', r['mongolian'])
        tr = r.get('transliteration', '')
        if '\u202f' in mn or '-' in tr:
            continue
        parts = mn.split()
        if len(parts) != 2 or parts[1] == 'ᠦᠭᠡᠢ':
            continue
        defn = r.get('definition', '')
        if re.search(r'[→⇒＝]', defn[:10]) or re.search(r'〈[方旧口]〉', defn[:10]):
            continue
        p1 = parts[0]
        p2 = parts[1][:-len(OPTIONAL)] if parts[1].endswith(OPTIONAL) else parts[1]
        c1s, c2s = word_map.get(p1, set()), word_map.get(p2, set())
        if len(c1s) != 1 or len(c2s) != 1:
            continue
        phrase = next(iter(c1s)) + ' ' + next(iter(c2s))
        hits = toli_two.get(phrase)
        if not hits:
            continue
        results.append({
            'freq': bigram_freq[mn],
            'id': r['id'],
            'page': r.get('source_page', ''),
            'mongolian': mn,
            'transliteration': tr,
            'cyrillic': phrase,
            'toli_id': hits[0][0],
            'toli_hits': len(hits),
            'orig_def': defn,
            'toli_gloss': hits[0][2],
        })

    results.sort(key=lambda x: (-x['freq'], x['toli_hits'], x['cyrillic'], x['id']))
    OUT_TSV.parent.mkdir(parents=True, exist_ok=True)
    cols = ['freq', 'id', 'page', 'mongolian', 'transliteration', 'cyrillic', 'toli_id', 'toli_hits', 'orig_def', 'toli_gloss']
    with OUT_TSV.open('w', encoding='utf-8', newline='') as f:
        w = csv.DictWriter(f, fieldnames=cols, delimiter='\t', lineterminator='\n')
        w.writeheader()
        w.writerows(results)
    print(f'Mined {len(results)} exact uninflected 2-word candidates -> {OUT_TSV}')
    for idx, row in enumerate(results[:limit], 1):
        print(f'{idx:2d}. [f={row["freq"]:2d}] {row["cyrillic"]:22s} | {row["mongolian"]} ({row["transliteration"]}) | {row["orig_def"][:46]} || TOLI[{row["toli_id"]}]: {row["toli_gloss"][:56]}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--top', type=int, default=40, help='Number of top-ranked candidates to preview')
    args = parser.parse_args()
    mine(args.top)
