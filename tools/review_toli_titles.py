"""Join an external title directory to the existing Ugei queue. No network or app writes."""
import argparse
from collections import Counter, defaultdict
import csv
import re

from audit_pairs import PUBLIC, load_pairs, match
from lexicon_index import digest, nfc
from review_dictionary import rows
from review_ugei import base_form, head, pending_queue

TITLE_SHA = '698f59ddfda44869cf694e236f95b1403d9fe58b2059a3e9e51f0ab5e45d2c57'
TITLE = re.compile(r'([А-ЯЁӨҮ]+)(?: ([IVX]+))?')
DETAIL = 'https://mongoltoli.mn/dictionary/detail/'


def directory(records):
    index, seen = defaultdict(list), set()
    for key, raw in records:
        if not re.fullmatch('[1-9][0-9]*', key) or key in seen:
            raise ValueError('Bad directory ID ' + key)
        seen.add(key)
        result = TITLE.fullmatch(nfc(raw))
        if result:
            index[result[1].lower()].append((key, result[2] or ''))
    return index


def proposals(queue, data):
    bases = defaultdict(list)
    by_id = {}
    for row in data:
        bases[head(row)].append(row)
        by_id[row['id']] = row
    seen = set()
    for item in queue:
        group = item['批次']
        if group == '暂缓' and item['提示或暂缓原因'] != '整词证据不足':
            continue
        ident = item['词条ID']
        row = by_id[ident]
        if (head(row) != nfc(item['传统蒙古文']) or row['transliteration'] != item['转写']
                or ident in seen or group not in ('003', '004', '暂缓')):
            raise ValueError('Invalid review ID ' + ident)
        seen.add(ident)
        word, _, reason = base_form(row, bases)
        if reason or not word or (group != '暂缓' and word != item['候选']):
            raise ValueError('Recheck the source or spelling for ' + ident)
        yield group, item['序号'], row, word


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--ilcaa', action='store_true', help='Include noncommercial comparison data')
    args = parser.parse_args()
    path = PUBLIC / 'word-list.csv'
    if digest(path) != TITLE_SHA:
        raise ValueError('Check the title directory version')
    with path.open(encoding='utf-8-sig', newline='') as stream:
        titles = directory(csv.reader(stream))
    print('title IDs', sum(map(len, titles.values())), 'spellings', len(titles))
    pairs = load_pairs(args.ilcaa, cc0=True)
    results = []
    data = rows()
    for group, num, row, word in proposals(pending_queue(data), data):
        trad = head(row)
        forms = pairs.get(trad.split()[0], {})
        hits = titles.get(word, [])
        results.append([group, num, row['id'], trad, word, len(hits),
                        match(forms, word[:-3]), ' '.join(sorted(forms.get(word[:-3], ()))),
                        match(pairs.get(trad, {}), word), row['definition'][:65],
                        ' | '.join((sense + ' ' + DETAIL + key).strip() for key, sense in hits)])
    leads = [r for r in results if r[0] == '暂缓' and r[5]]
    for group in ('003', '004', '暂缓'):
        group_rows = [r for r in results if r[0] == group]
        print(group, len(group_rows), 'one ID', sum(r[5] == 1 for r in group_rows),
              'multiple IDs', sum(r[5] > 1 for r in group_rows))
    print('leads', len(leads), 'stems', dict(Counter(r[6] for r in leads)))
    for name, records in [('title-check', results), ('title-leads', leads)]:
        with (PUBLIC / (name + '.csv')).open('w', encoding='utf-8-sig', newline='') as stream:
            writer = csv.writer(stream)
            writer.writerow(['group','no','id','traditional','candidate','title_count','stem_status',
                             'stem_sources','pair_status','local_sense','unverified_urls'])
            writer.writerows(records)


if __name__ == '__main__':
    main()
