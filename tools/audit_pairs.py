"""Offline, traditional-first comparison. No writes to the app or the review batches."""
import argparse
from collections import Counter, defaultdict
import csv
import json
import re
import sqlite3

from lexicon_index import CACHE, CYR, DB, FILES, MONG, REVIEW, SCHEMA, digest, nfc
from review_dictionary import ASSETS, rows
from review_ugei import pending_queue

ILCAA = CACHE / 'ilcaa-20260325.html'
ILCAA_SHA = '8fd33bcfa7d184b2bf25d86fc8d9323ce282702f49571897a92e9074845928fd'
PUBLIC = CACHE / 'public-pairs'
PUBLIC_SHA = {
    'eck': '2de2a388f2432ad12e6769cf4acdbf218075963c82cbdf0ea3b346269712dc75',
    'mazaalai': 'e8914ab8c1bee32a937c2bc9d7e86801cb1cc27c473f9fe997166fb39829a2d5',
}


def public_pairs(name):
    path = PUBLIC / (name + '.csv')
    if digest(path) != PUBLIC_SHA[name]:
        raise ValueError('Review changed source before use: ' + name)
    with path.open(encoding='utf-8-sig', newline='') as stream:
        reader = csv.reader(stream, delimiter='\t' if name == 'eck' else ',', quoting=csv.QUOTE_NONE)
        next(reader)
        for row in reader:
            if name == 'eck':
                # Exclude labelled stems, punctuation, biblical and proper names.
                if row[3] in ('@10', '@90') or row[4] or row[5]:
                    continue
                word = row[1]
            else:
                # The comma punctuation entry has an unescaped comma.
                if len(row) != 4:
                    continue
                word = row[0]
            yield nfc(row[2]), nfc(word)


def university_pairs(path):
    # Fixed downloadable edition. Never pair neighbouring entries or other languages.
    if digest(path) != ILCAA_SHA:
        raise ValueError('Unexpected ILCAA edition or file content')
    records = 0
    for line in path.read_text(encoding='utf8').splitlines():
        if '<div id="mon">' not in line:
            continue
        records += 1
        scripts = re.findall(r'<span lang="mn">([^<]*)</span>', line)
        words = re.findall(r'<em>\s*Cyrl\.\s*</em>\s*<b>([^<]*)</b>', line)
        if len(scripts) != 1 or len(words) != 1:
            raise ValueError('Unexpected comparative dictionary fields')
        yield nfc(scripts[0]), nfc(words[0])
    if records != 921:
        raise ValueError('Incomplete comparative dictionary')


def reverse_pairs(path):
    # These are forms on traditional-script pages, not independent Cyrillic titles.
    with path.open(encoding='utf8') as data:
        for line in data:
            rec = json.loads(line)
            if rec['lang_code'] != 'mn':
                raise ValueError('Unexpected language')
            trad = nfc(rec['word'])
            if MONG.fullmatch(trad):
                for form in rec.get('forms', []):
                    if form.get('tags') == ['Cyrillic']:
                        yield trad, nfc(form['form'])


def eligible(trad, transliteration):
    return bool(MONG.fullmatch(trad) and trad.count(' ') <= 1
                and '-' not in transliteration and '\u202f' not in transliteration)


def sources(university, cc0=False):
    with sqlite3.connect(DB.as_uri() + '?mode=ro', uri=True) as db:
        for name in ('mnwiktionary', 'kaikki'):
            sig = db.execute('SELECT signature FROM snapshots WHERE source=?', (name,)).fetchone()
            if sig != (SCHEMA + ':' + digest(FILES[name]),):
                raise ValueError('Rebuild with python3 tools/lexicon_index.py build')
            yield name, db.execute("SELECT trad,word FROM heads WHERE source=? AND trad<>''", (name,))
    yield 'kaikki_reverse', reverse_pairs(FILES['kaikki'])
    if university:
        yield 'ilcaa', university_pairs(ILCAA)
    if cc0:
        for name in PUBLIC_SHA:
            yield name, public_pairs(name)


def load_pairs(university, cc0=False):
    index = defaultdict(lambda: defaultdict(set))
    for name, pairs in sources(university, cc0):
        valid = {(t, w) for t, w in pairs if eligible(t, '') and CYR.fullmatch(w)}
        print(name, len(valid))
        for t, w in valid:
            index[t][w].add(name)
    print('distinct', sum(map(len, index.values())))
    return index


def match(forms, expected):
    if not forms:
        return 'no_anchor'
    if not expected:
        return 'lead' if len(forms) == 1 else 'ambiguous'
    if expected not in forms:
        if any(re.fullmatch(re.escape(word) + r'\([а-яёөү]+\)', expected)
               or expected.splitlines()[-1] == word for word in forms):
            return 'notation'
        return 'different'
    return 'same' if len(forms) == 1 else 'same_plus_other'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--ilcaa', action='store_true', help='Include local CC BY-NC comparison edition')
    parser.add_argument('--cc0', action='store_true', help='Also compare the Eck and Mazaalai snapshots')
    args = parser.parse_args()
    index = load_pairs(args.ilcaa, args.cc0)
    dest = PUBLIC if args.cc0 else CACHE
    data = rows()
    by_id = {r['id']: r for r in data}
    counts = Counter(nfc(r['mongolian']) for r in data)
    stats = defaultdict(Counter)
    lines = []
    stems = []

    def compare(group, row, expected, reason=''):
        trad = nfc(row['mongolian'])
        if not eligible(trad, row['transliteration']):
            stats[group]['excluded'] += 1
            return
        forms = index.get(trad, {})
        status = match(forms, expected)
        stats[group][status] += 1
        flags = [reason] if reason else []
        if counts[trad] > 1:
            flags.append('重名')
        if re.search('[→⇒＝]', row['definition'][:10]):
            flags.append('参见')
        for word, names in sorted(forms.items()):
            lines.append([group, row['id'], trad, expected, word, status, ','.join(sorted(names)),
                          ' '.join(flags), row['definition'][:55]])

    queue = {r['词条ID']: r for r in pending_queue(data)}
    for rec in json.loads((ASSETS / 'cyrillic-additions.json').read_text()):
        row = by_id[rec['id']]
        if nfc(row['mongolian']) != nfc(rec['mongolian']):
            raise ValueError('Stale overlay ID ' + rec['id'])
        compare('released', row, nfc(rec['cyrillic']))
    for row in data:
        ident = row['id']
        existing = row.get('pronunciation_extra') or ''
        if ident in queue:
            item = queue.pop(ident)
            if existing or nfc(item['传统蒙古文']) != nfc(row['mongolian']):
                raise ValueError('Stale Ugei review row ' + ident)
            group, word = item['批次'], item['候选']
            compare(group, row, word, item['提示或暂缓原因'])
            if word:
                trad = nfc(row['mongolian'])
                if (not re.fullmatch('[᠋-᠎ᠠ-ᡂ]+ ᠦᠭᠡᠢ', trad) or not word.endswith('гүй')
                        or not re.fullmatch(r'[^\s-]+ Ugei', row['transliteration'])):
                    raise ValueError('Unexpected Ugei candidate ' + ident)
                base = trad.split()[0]
                forms = index.get(base, {})
                status = match(forms, word[:-3])
                stats['stem'][status] += 1
                stems.append([group,item['序号'],ident,base,word[:-3],status,
                              ' '.join(sorted(forms.get(word[:-3], ()))),
                              ' '.join(sorted(set(forms) - {word[:-3]})),word,
                              match(index.get(trad, {}), word)])
        elif not existing:
            compare('missing', row, '')
        if CYR.fullmatch(existing):
            compare('existing', row, existing)
    if queue:
        raise ValueError('Unknown Ugei review IDs')
    for group, counter in stats.items():
        print(group, dict(counter))
    priority = [r for r in lines if r[0] in ('missing', '暂缓')
                or (r[0] == 'released' and r[5] in ('different', 'same_plus_other'))]
    for name, items in [('pair-review', lines), ('pair-priority', priority)]:
        with (dest / (name + '.csv')).open('w', encoding='utf-8-sig', newline='') as stream:
            writer = csv.writer(stream)
            writer.writerow(['group','id','traditional','expected','observed','status','sources','flags','local_sense'])
            writer.writerows(items)
    with (dest / 'stem-review.csv').open('w', encoding='utf-8-sig', newline='') as stream:
        writer = csv.writer(stream)
        writer.writerow(['group','no','id','base','expected_base','status','sources','other','word','whole_status'])
        writer.writerows(stems)


if __name__ == '__main__':
    main()
