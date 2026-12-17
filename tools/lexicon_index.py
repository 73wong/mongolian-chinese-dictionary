"""Local evidence index. Reads snapshots only. Never edits app assets or review decisions."""
import argparse
import bz2
from collections import Counter
import csv
import hashlib
import json
from pathlib import Path
import re
import sqlite3
from time import monotonic
import unicodedata
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / 'collection/lexicon'
REVIEW = ROOT / 'data/review'
DB = CACHE / 'evidence.sqlite'
FILES = {'mnwiktionary': ROOT/'verification/mnwiktionary-pages.xml.bz2',
         'mnwiki': ROOT/'verification/mnwiki-pages.xml.bz2',
         'kaikki': CACHE/'kaikki-mn.jsonl'}
TOKEN = re.compile(r'(?<![\w-])[а-яёөү]+(?![\w-])')
CYR = re.compile(r'[А-Яа-яЁёӨөҮү]+')
MONG = re.compile(r'[᠋-᠎ᠠ-ᡂ]+(?: [᠋-᠎ᠠ-ᡂ]+)*')
SCHEMA = 'v3'


def nfc(text):
    return unicodedata.normalize('NFC', text.strip())


def digest(path):
    h = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1024*1024), b''):
            h.update(block)
    return h.hexdigest()


def pages(path, source):
    with bz2.open(path) as f:
        events = ET.iterparse(f, events=('start', 'end'))
        _, root = next(events)
        if not root.tag.endswith('}mediawiki'):
            raise ValueError('Expected MediaWiki export')
        for event, element in events:
            if event != 'end':
                continue
            if element.tag.endswith('}siteinfo') and element.findtext('{*}dbname') != source:
                raise ValueError('Wrong wiki')
            if element.tag.endswith('}page'):
                if element.findtext('{*}ns') == '0' and element.find('{*}redirect') is None:
                    yield nfc(element.findtext('{*}title')), element.findtext('{*}revision/{*}text') or ''
                root.clear()


def pairs(path):
    with path.open(encoding='utf8') as data:
        for line in data:
            r = json.loads(line)
            if r['lang_code'] != 'mn':
                raise ValueError('Expected Mongolian JSONL')
            yield nfc(r['word']), {nfc(x['form']) for x in r.get('forms', [])
                                   if x.get('tags') == ['Mongolian']}


def national_forms(raw):
    """Only national-script head fields, never examples or inflection tables."""
    sections = re.split(r'(?m)^=+[ \t]*([^=\n]+?)[ \t]*=+[ \t]*$', raw)
    for heading, body in zip(sections[1::2], sections[2::2]):
        if heading not in ('Үндэсний бичиг', 'Монгол бичгээр'):
            continue
        for value in re.findall(r'\{\{MongolUnicode\|([^{}]+)\}\}', body):
            form = nfc(re.sub(r'(?:<br\s*/?>\s*)+$', '', value.strip(), flags=re.I))
            if MONG.fullmatch(form):
                yield form


def import_snapshot(db, source, path):
    signature = SCHEMA + ':' + digest(path)
    if db.execute('SELECT 1 FROM snapshots WHERE source=? AND signature=?',
                  (source,signature)).fetchone():
        return 'cached'
    entries = set()
    counts = Counter()
    sample = {}
    total = 0
    if source == 'kaikki':
        for word, forms in pairs(path):
            total += 1
            if CYR.fullmatch(word):
                entries.add((word,''))
                entries.update((word,form) for form in forms if MONG.fullmatch(form))
    else:
        for title, raw in pages(path,source):
            total += 1
            if source == 'mnwiktionary' and CYR.fullmatch(title):
                entries.add((title,''))
                entries.update((title, form) for form in national_forms(raw))
            text = re.sub(r'<!--.*?-->|<ref\b[^>]*>.*?</ref>|https?://\S+', ' ', raw, flags=re.S)
            for word in set(TOKEN.findall(text.lower())):
                if source == 'mnwiktionary' and title == word:
                    continue
                counts[word] += 1
                if source == 'mnwiktionary':
                    sample.setdefault(word,title)
    if not total or (source == 'mnwiki' and not counts) or (source != 'mnwiki' and not entries):
        raise ValueError('Empty or unrecognized snapshot: ' + source)
    with db:
        db.execute('DELETE FROM heads WHERE source=?',(source,))
        db.execute('DELETE FROM mentions WHERE source=?',(source,))
        db.executemany('INSERT INTO heads VALUES(?,?,?)', ((source,w,h) for w,h in sorted(entries)))
        db.executemany('INSERT INTO mentions VALUES(?,?,?,?)',
                       ((source,w,counts[w],sample.get(w,'')) for w in sorted(counts)))
        db.execute('INSERT OR REPLACE INTO snapshots VALUES(?,?,?)',(source,signature,total))
    return dict(records=total, titles=sum(not h for _,h in entries),
                pairs=sum(bool(h) for _,h in entries), tokens=len(counts))


def initialize(db):
    db.executescript("""
        CREATE TABLE IF NOT EXISTS snapshots(source TEXT PRIMARY KEY, signature TEXT, records INTEGER);
        CREATE TABLE IF NOT EXISTS heads(source TEXT, word TEXT, trad TEXT,
            PRIMARY KEY(source,word,trad)) WITHOUT ROWID;
        CREATE INDEX IF NOT EXISTS trad_idx ON heads(trad) WHERE trad<>'';
        CREATE TABLE IF NOT EXISTS mentions(source TEXT, word TEXT, pages INTEGER, example TEXT,
            PRIMARY KEY(source,word)) WITHOUT ROWID;
    """)


def evidence(db, word, trad):
    titles, same, other = [], [], []
    for source in ('mnwiktionary','kaikki'):
        forms = [h for h, in db.execute('SELECT trad FROM heads WHERE source=? AND word=?',(source,word))]
        if forms:
            titles.append(source)
        if trad in forms:
            same.append(source)
        other.extend(f'{source}:{h}' for h in forms if h and h != trad)
        alternatives = db.execute("SELECT word FROM heads WHERE source=? AND trad<>'' AND trad=? AND word<>?",
                                  (source,trad,word))
        other.extend(f'{source}:{w}' for w, in alternatives)
    def count(source):
        return db.execute('SELECT pages,example FROM mentions WHERE source=? AND word=?',
                          (source,word.lower())).fetchone() or (0,'')
    n, title = count('mnwiktionary')
    return [' '.join(titles),' '.join(same),' '.join(other),n,title,count('mnwiki')[0]]


def audit(db, groups):
    available = {s for s, in db.execute('SELECT source FROM snapshots WHERE signature LIKE ?', (SCHEMA+':%',))}
    if set(FILES) != available:
        raise ValueError('Build the three indexes before comparing')
    results, memo, seen = [], {}, set()
    reviews = {(r['id'], r['mongolian'], r['cyrillic']):r
               for r in json.loads((REVIEW/'lexicon-checks.json').read_text())}
    for group in groups:
        if not re.fullmatch('[0-9]{3}', group):
            raise ValueError('Use a three-digit review batch number')
        for i,row in enumerate(json.loads((REVIEW/f'cyrillic-{group}.json').read_text()),1):
            word, trad = nfc(row['cyrillic']), nfc(row['mongolian'])
            if not CYR.fullmatch(word) or not re.fullmatch('[᠋-᠎ᠠ-ᡂ]+ ᠦᠭᠡᠢ', trad) or '-' in row['transliteration']:
                raise ValueError('Only uninflected two-unit Ugei review batches are supported')
            if row['id'] in seen:
                raise ValueError('Duplicate ID: '+row['id'])
            seen.add(row['id'])
            if (word,trad) not in memo:
                memo[word,trad] = evidence(db,word,trad)
            details = row.get('source','')
            if not details.startswith('https://mongoltoli.mn/'):
                details = ''
            note = reviews.get((row['id'],trad,word),{})
            results.append([group,i,row['id'],trad,word,*memo[word,trad],details,
                            *(note.get(k,'') for k in ('date','status','url','note'))])
    columns = ['batch','no','id','traditional','candidate','head_sources','exact_pairs',
               'other_forms','mnwikt_pages','example_title','mnwiki_pages','prior_dictionary_link',
               'checked_on','lookup_result','lookup_url','lookup_note']
    dest = CACHE/('check-'+'-'.join(groups)+'.csv')
    priority = [r for r in results if r[7] or not (r[5] or r[8] or r[11])]
    for path, items in [(dest, results), (dest.with_suffix('.priority.csv'), priority)]:
        with path.open('w',encoding='utf-8-sig',newline='') as stream:
            writer = csv.writer(stream)
            writer.writerow(columns)
            writer.writerows(items)
    return dict(entries=len(results), spellings=len({r[4] for r in results}),
                head=sum(bool(r[5]) for r in results), paired=sum(bool(r[6]) for r in results),
                other_form=sum(bool(r[7]) for r in results),
                mention_only=sum(not r[5] and bool(r[8]) for r in results),
                neither=sum(not r[5] and not r[8] for r in results), priority=len(priority),
                not_yet_checked=sum(not r[12] for r in priority), file=dest.name)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action',choices=['build','check'])
    parser.add_argument('groups',nargs='*',default=['003','004'])
    args = parser.parse_args()
    CACHE.mkdir(parents=True,exist_ok=True)
    start = monotonic()
    with sqlite3.connect(DB) as db:
        if args.action == 'build':
            initialize(db)
            for name,path in FILES.items():
                print(name,import_snapshot(db,name,path),flush=True)
        else:
            print(json.dumps(audit(db,args.groups)))
    print(f'{monotonic()-start:.3f}s')


if __name__=='__main__':
    main()
