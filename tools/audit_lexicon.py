"""Offline triage of the compiled Toli dictionary. Never changes app assets.

Run python3 -B tools/audit_lexicon.py after rebuilding dictionary.db.
The TSV contains leads, not approval decisions. Look up the listed sense IDs
locally before using a candidate. Never infer a translation from a title alone.
"""
import argparse
from collections import Counter, defaultdict
from contextlib import closing
import csv
from itertools import product
import json
from pathlib import Path
import re
import sqlite3

from audit_pairs import load_pairs
from build_dictionary_db import OPTIONAL_N
from mine_sense_gaps import (BILINGUAL_DB, DICT_DB, TOLI_DB, clean_zh_title,
                             count_im_senses, count_toli_senses, norm_mn)
from review_dictionary import OUT, ROOT

NUMBERS = '①②③④⑤⑥⑦⑧⑨⑩⑪⑫⑬⑭⑮⑯⑰⑱⑲⑳'


def connect(path):
    return sqlite3.connect(path.resolve().as_uri() + '?mode=ro', uri=True)


def skip(row, held):
    if row['id'] in held:
        return 'held'
    tr = row['transliteration']
    if '-' in tr or '\u202f' in tr or '\u202f' in row['mongolian']:
        return 'case_or_hyphen'
    return ''


def heads(head):
    # Only expand the explicitly marked suffix. Keep FVS, MVS and bare n intact.
    if head.endswith(OPTIONAL_N):
        stem = head[:-len(OPTIONAL_N)]
        return stem, stem + 'ᠨ'
    return (head,)


def spellings(raw):
    variants = set()
    for line in raw.splitlines():
        word = norm_mn(line)
        if word:
            variants.add(word)
            match = re.fullmatch(r'([а-яёөү]+)\(([а-яёөү]+)\)', word)
            if match:
                variants.update((match[1], match[1] + match[2]))
    return variants


def format_flags(text):
    flags = []
    # A pointer to another word's ② does not number this word's meanings.
    body = re.sub('（同 [^）]+）|[（(][^()（）]*[）)]', '', text)
    blocks = re.split('〔[^〕]+〕', body)
    sequence = ''.join(re.findall('[①-⑳]', body))
    if (len(sequence) > 1 and NUMBERS.startswith(sequence)) or re.search('[→⇒＝]', body):
        blocks = []
    for block in blocks:
        numbers = ''.join(re.findall('[①-⑳]', block))
        if numbers and (numbers == '①' or numbers != NUMBERS[:len(numbers)]):
            flags.append('numbering')
            break
    if re.search(r'，。|，，|、、|。。|，\s+[②-⑳]', text):
        flags.append('separator')
    if re.search(r'[�\ue000-\uf8ff]|[綀-緿]{3,}', text):
        flags.append('encoding')
    return flags


def alternatives(head, pairs, titles):
    # Require the complete expression to exist as a title. No inflection guesses.
    parts = head.split(' ')
    if len(parts) == 1:
        return {w.lower() for h in heads(head) for w in pairs.get(h, {}) if w.lower() in titles}
    if len(parts) == 2:
        return {s for a, b in product(*(pairs.get(p, {}) for p in parts))
                if (s := a.lower() + ' ' + b.lower()) in titles}
    return set()


def audit(database, output):
    held = {r['id'] for r in json.loads((OUT/'held-033.json').read_text())}
    reviewed = set(json.loads((OUT/'reviewed-ids.json').read_text()))
    pairs = load_pairs(True, True)
    titles = defaultdict(list)
    senses = {}
    with closing(connect(TOLI_DB)) as db:
        for tid, word, gloss in db.execute('SELECT id, word, text FROM gloss ORDER BY id'):
            titles[norm_mn(word)].append(tid)
            senses[tid] = count_toli_senses(gloss or '')
    zh = defaultdict(set)
    with closing(connect(BILINGUAL_DB)) as db:
        for word, title in db.execute('SELECT mn_norm,zh_title FROM wiki_links WHERE is_redirect=0 AND zh_title!=""'):
            core = clean_zh_title(title)
            if re.fullmatch('[一-鿿]{2,6}', core):
                zh[word].add(core)
    with closing(connect(database)) as db:
        rows = [json.loads(p) for p, in db.execute('SELECT payload FROM entries ORDER BY pos')]
    # Local roots may suggest a phrase only. They cannot independently validate
    # a single word or attest the meaning of a compound.
    roots = defaultdict(set)
    for head, words in pairs.items():
        roots[head].update(words)
    for row in rows:
        head = row['mongolian']
        if skip(row, held) or ' ' in head:
            continue
        for word in spellings(row.get('pronunciation_extra') or ''):
            if re.fullmatch('[а-яёөү]+', word):
                for h in heads(head):
                    roots[h].add(word)
    stats = Counter(total=len(rows))
    output.mkdir(parents=True, exist_ok=True)
    with (output/'leads.tsv').open('w', newline='', encoding='utf-8-sig') as stream:
        writer = csv.writer(stream, delimiter='\t')
        writer.writerow(['id','mongolian','transliteration','current','definition','flags',
                         'current_sense_ids','candidates_with_ids','zh_title_leads'])
        for row in rows:
            raw = (row.get('pronunciation_extra') or '').strip()
            stats['with_cyrillic'] += bool(raw)
            reason = skip(row, held)
            if reason:
                stats[reason] += 1
                continue
            stats['screened'] += 1
            h = row['mongolian']
            text = row.get('resolved_definition') or row['definition']
            variants = spellings(raw)
            exact = sorted(w for w in variants if w in titles)
            # Unmatched title ≠ incorrect spelling. Do not treat partial hits
            # or several homonyms as approval.
            stats['title_hit'] += bool(exact)
            stats['missing'] += not raw
            ids = [tid for w in exact for tid in titles[w]]
            stats['multiple_title_matches'] += len(ids) > 1
            flags = format_flags(text)
            candidates = set()
            leads = set()
            if row['id'] not in reviewed:
                if ' ' not in h or not raw:
                    candidates = alternatives(h, roots if ' ' in h else pairs, titles)
                    if candidates & variants:
                        candidates.clear()
                    elif candidates:
                        flags.append('different' if raw else 'missing_candidate')
                if len(ids) == 1 and len(text) <= 21 and senses[ids[0]] > count_im_senses(text):
                    flags.append('sense_gap')
                leads = {t for w in exact for t in zh.get(w, ()) if t not in text}
                if leads:
                    flags.append('zh_title')
            if not flags:
                continue
            stats.update(flags)
            stats['leads'] += 1
            def fmt(w):
                return w + ' #' + ','.join(map(str,titles[w]))
            writer.writerow([row['id'],h,row['transliteration'],raw.replace('\n',' / '),
                             text[:80].replace('\n',' '),','.join(flags),','.join(map(str,ids)),
                             ' | '.join(map(fmt,sorted(candidates))),','.join(sorted(leads))])
    (output/'stats.json').write_text(json.dumps(stats, indent=2, sort_keys=True)+'\n')
    print(json.dumps(stats, sort_keys=True))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--database', type=Path, default=DICT_DB)
    parser.add_argument('--output', type=Path, default=ROOT/'verification'/'lexicon-audit')
    args = parser.parse_args()
    audit(args.database, args.output)
