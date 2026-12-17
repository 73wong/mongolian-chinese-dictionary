"""Build and query a local, review-only index of the pinned Mongolian dictionary CSV."""
import argparse
import csv
from pathlib import Path
import re
import sqlite3
import tempfile

from lexicon_index import CACHE, digest, nfc

FOLDER = CACHE / 'public-pairs'
SOURCE = FOLDER / 'mongolian_dictionary.csv'
INDEX = FOLDER / 'toli-glosses.sqlite'
SHA = '143fe805b2b2814cf2e7f45f075db802d122650c8eeb2e7302be32526485f2d2'
DETAIL = 'https://mongoltoli.mn/dictionary/detail/'
HOMONYM = re.compile(r'(?<=[А-ЯӨҮЁа-яөүё])\s*[IVX]+$')


def key(title):
    return HOMONYM.sub('', nfc(title)).casefold()


def records(stream):
    reader = csv.reader(stream)
    if next(reader, None) != ['ID', 'Үг', 'Тайлбар', 'URL']:
        raise ValueError('Unexpected snapshot columns')
    for num, title, gloss, url in reader:
        if not re.fullmatch('[1-9][0-9]*', num) or url != DETAIL + num or not key(title):
            raise ValueError(f'Invalid record at line {reader.line_num}')
        if gloss.strip():
            yield int(num), key(title), title.strip(), ' '.join(gloss.split())


def build(source=SOURCE, target=INDEX, expected=SHA):
    if digest(source) != expected:
        raise ValueError('Snapshot SHA-256 mismatch')
    with tempfile.TemporaryDirectory(dir=target.parent) as folder:
        tmp = Path(folder) / 'lookup.sqlite'
        db = sqlite3.connect(tmp)
        try:
            with db, source.open(encoding='utf-8-sig', newline='') as stream:
                db.execute('CREATE TABLE snapshot(sha TEXT NOT NULL)')
                db.execute('INSERT INTO snapshot VALUES (?)', (expected,))
                db.execute('CREATE TABLE gloss(id INTEGER PRIMARY KEY, word TEXT, title TEXT, text TEXT)')
                db.executemany('INSERT INTO gloss VALUES (?,?,?,?)', records(stream))
                db.execute('CREATE INDEX by_word ON gloss(word)')
                count = db.execute('SELECT count(*) FROM gloss').fetchone()[0]
                if not count:
                    raise ValueError('Empty snapshot')
        finally:
            db.close()
        tmp.replace(target)
    return count


def lookup(queries, limit=90, path=INDEX, expected=SHA):
    db = sqlite3.connect(path.resolve().as_uri() + '?mode=ro', uri=True)
    try:
        if db.execute('SELECT sha FROM snapshot').fetchall() != [(expected,)]:
            raise ValueError('Rebuild local index for the current snapshot')
        for term in dict.fromkeys(queries):
            by_id = term.isascii() and term.isdigit()
            column = 'id' if by_id else 'word'
            query = f'SELECT id,title,substr(text,1,?) FROM gloss WHERE {column}=? ORDER BY id'
            hits = list(db.execute(query, (limit, term if by_id else key(term))))
            yield term, hits
    finally:
        db.close()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--build', action='store_true', help='Index the local CSV once')
    parser.add_argument('--chars', type=int, default=90, help='Characters per preview, 0 for titles only')
    parser.add_argument('terms', nargs='*', help='IDs or exact Cyrillic words and phrases')
    args = parser.parse_args()
    if not 0 <= args.chars <= 500 or not (args.build or args.terms):
        parser.error('Supply --build or lookup terms, with --chars between 0 and 500')
    if args.build:
        print('Indexed', build())
    if args.terms:
        for term, hits in lookup(args.terms, args.chars):
            if not hits:
                print(term, '-', sep='\t')
            for hit in hits:
                print(*hit, sep='\t')
