"""Group unreviewed multi-ID pairs offline. Leaves the mining snapshot and workstation untouched."""
from collections import Counter
import csv
import json
import sqlite3

from mine_two_word import OUT_TSV, TOLI_DB, load_dictionary
from review_dictionary import OUT

DEST = OUT_TSV.with_name('multi-title-review.tsv')


def partition(records, entries, db, excluded):
    by_id = {r['id']: r for r in entries}
    heads = Counter(r['mongolian'] for r in entries)
    candidates = []
    seen = set()
    for item in records:
        ident = item['id']
        row = by_id[ident]
        if (ident in excluded or row.get('pronunciation_extra') or int(item['freq'])
                or int(item['toli_hits']) < 2):
            continue
        if (ident in seen or row['mongolian'] != item['mongolian']
                or row['transliteration'] != item['transliteration']
                or row['definition'] != item['orig_def']):
            raise ValueError('Stale or duplicate candidate: ' + ident)
        seen.add(ident)
        if ('-' in row['transliteration'] or '\u202f' in row['mongolian']
                or len(row['mongolian'].split()) != 2 or len(item['cyrillic'].split()) != 2):
            raise ValueError('Unexpected phrase: ' + ident)
        candidates.append(item)
    forms = Counter(item['cyrillic'] for item in candidates)
    for item in candidates:
        word = item['cyrillic']
        hits = db.execute('SELECT id,text FROM gloss WHERE word=? ORDER BY id', (word,)).fetchall()
        if len(hits) != int(item['toli_hits']) or int(item['toli_id']) not in {i for i,_ in hits}:
            raise ValueError('Recheck snapshot: ' + word)
        same = len({text for _,text in hits}) == 1
        group = 'same' if same else 'different'
        if heads[item['mongolian']] > 1 or forms[word] > 1:
            group = 'ambiguous'
        yield (group, item['id'], item['page'], item['mongolian'], item['transliteration'],
               word, ' '.join(str(i) for i,_ in hits), item['orig_def'])


def excluded_ids(folder):
    # Keep historical IDs without publishing workstation drafts or notes.
    excluded = set(json.loads((folder / 'reviewed-ids.json').read_text()))
    for pattern in ('workstation-decisions*.json', 'held-*.json'):
        for path in folder.glob(pattern):
            items = json.loads(path.read_text())
            excluded.update(items if isinstance(items, dict) else (r['id'] for r in items))
    return excluded


if __name__ == '__main__':
    excluded = excluded_ids(OUT)
    with OUT_TSV.open(encoding='utf-8-sig', newline='') as f, sqlite3.connect(
            TOLI_DB.resolve().as_uri() + '?mode=ro', uri=True) as db:
        result = list(partition(csv.DictReader(f, delimiter='\t'), load_dictionary(), db, excluded))
    with DEST.open('w', encoding='utf-8', newline='') as f:
        writer = csv.writer(f, delimiter='\t', lineterminator='\n')
        writer.writerow(['group', 'id', 'page', 'mongolian', 'transliteration',
                         'cyrillic', 'toli_ids', 'orig_def'])
        writer.writerows(result)
    print(DEST, dict(Counter(r[0] for r in result)))
