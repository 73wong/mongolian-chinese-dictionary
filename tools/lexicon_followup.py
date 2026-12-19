"""Compare a fresh audit_lexicon TSV with previously screened leads, locally.

python3 -B tools/lexicon_followup.py DIR/leads.tsv --cache PREVIOUS/cache.json --output DIR/delta [--scope PREVIOUS/scope.json]

Only matching evidence can reuse a disposition. Never mark a lead as verified
or write app assets. All deferred cases stay visible in their own file.
"""
import argparse
from collections import defaultdict
from contextlib import closing
import csv
from hashlib import sha256
import json
from pathlib import Path
import re

from audit_lexicon import DICT_DB, TOLI_DB, connect, spellings
from lexicon_triage import gloss_parts, synonym_clues


def definition(row):
    return row.get('resolved_definition') or row['definition']


def digest(obj):
    return sha256(json.dumps(obj, ensure_ascii=False, sort_keys=True,
                             separators=(',', ':')).encode()).hexdigest()


def sense_ids(lead):
    groups = [lead['current_sense_ids'], *re.findall(r'#([0-9,]+)', lead['candidates_with_ids'])]
    return sorted({int(n) for group in groups for n in group.split(',') if n})


def summarize(text):
    """Separate numbered meanings from sentence examples and embedded idioms."""
    parts = gloss_parts(text)
    leads = [re.split(r'[:;]| - ', part, maxsplit=1)[0].strip() for part in parts]
    figurative = [s.split('[шилжсэн]', 1)[1].strip() for s in leads if '[шилжсэн]' in s]
    return parts, leads, figurative


def evidence(lead, rows, index, gloss):
    eid = lead['id']
    row = rows[eid]
    words = spellings(row.get('pronunciation_extra') or '')
    related = sorted({j for w in words for j in index.get(w, ()) if j != eid})
    ids = sense_ids(lead)
    current = lead['current_sense_ids']
    parts, leads, figurative = summarize(gloss[int(current)][1]) if current.isdigit() else ([], [], [])
    dependencies = set(related)
    def lookup(word):
        matches = index.get(word, ())
        dependencies.update(matches)
        if eid in matches:
            return []
        return [definition(rows[j]) for j in matches]

    clues = synonym_clues(definition(row), parts, lookup)
    status = '同形分义' if related else '独立转义' if figurative else '多义比对'
    if not parts:
        status = '核对词头'
    elif not figurative and any('[шилжсэн]' in p for p in parts):
        status = '搭配内转义'
    # Include full local entries and full source text, not just visible snippets.
    stamp = digest([1, lead, row, [rows[j] for j in sorted(dependencies)],
                    [(n, gloss[n]) for n in ids]])
    brief = ' | '.join(s[:72] for s in (figurative or leads)[:4])
    return dict(key=stamp, category=status, ids=ids, related=related,
                matches=clues, brief=brief, count=len(parts))


def load_inputs(path, database=DICT_DB, source=TOLI_DB, scope=None):
    with path.open(encoding='utf-8-sig', newline='') as f:
        leads = list(csv.DictReader(f, delimiter='\t'))
    if scope is not None:
        leads = [r for r in leads if r['id'] in scope]
    if len({r['id'] for r in leads}) != len(leads):
        raise ValueError('Duplicate lead ID')
    with closing(connect(database)) as db:
        rows = {i: json.loads(p) for i, p in db.execute('SELECT id,payload FROM entries')}
    if scope is not None and scope - rows.keys():
        raise ValueError('Unknown scope ID. Check for removed or merged entries.')
    index = defaultdict(list)
    for eid, row in rows.items():
        for word in spellings(row.get('pronunciation_extra') or ''):
            index[word].append(eid)
    needed = {n for lead in leads for n in sense_ids(lead)}
    with closing(connect(source)) as db:
        gloss = {n: (w, t or '') for n, w, t in db.execute('SELECT id,word,text FROM gloss')
                 if n in needed}
    if needed - gloss.keys():
        raise ValueError('Missing external sense IDs. Regenerate the audit.')
    for lead in leads:
        r = rows[lead['id']]
        expected = [r['mongolian'], r['transliteration'],
                    (r.get('pronunciation_extra') or '').strip().replace('\n', ' / '),
                    definition(r)[:80].replace('\n', ' ')]
        if expected != [lead[k] for k in ('mongolian','transliteration','current','definition')]:
            raise ValueError('Stale lead. Rebuild audit for ' + lead['id'])
    return leads, rows, index, gloss


def load_evidence(path, database=DICT_DB, source=TOLI_DB, scope=None):
    leads, rows, index, gloss = load_inputs(path, database, source, scope)
    return {r['id']: (r, evidence(r, rows, index, gloss)) for r in leads}


def route(ev, cached):
    if cached and ev['key'] == cached['key']:
        if cached['status'] in ('kept', 'deferred') and cached.get('reason'):
            return cached['status']
    return 'next'


def compare(leads, cache, output):
    output.mkdir(exist_ok=True, parents=True)
    groups = defaultdict(list)
    for eid, (lead, ev) in leads.items():
        previous = cache.get(eid)
        target = route(ev, previous)
        reason = (previous['reason'] if target != 'next' else
                  '证据变化' if previous else '未缓存')
        groups[target].append([eid, ev['key'], lead['flags'], ev['category'],
                               lead['transliteration'], lead['current'], lead['definition'],
                               ','.join(map(str, ev['ids'])), ev['brief'],
                               ' | '.join(ev['matches']), reason])
    for name in ('next', 'kept', 'deferred'):
        with (output / (name+'.tsv')).open('w', encoding='utf-8-sig', newline='') as f:
            writer = csv.writer(f, delimiter='\t')
            writer.writerow(['id','key','flags','category','tr','current','zh','ids',
                             'snippet','shared_terms','reason'])
            writer.writerows(groups[name])
    stats = {name:len(items) for name, items in groups.items()}
    stats['no_longer_flagged'] = len(cache.keys() - leads.keys())
    (output/'summary.json').write_text(json.dumps(stats, indent=2)+'\n')
    return stats


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('leads', type=Path)
    parser.add_argument('--cache', type=Path)
    parser.add_argument('--scope', type=Path, help='JSON array of stable dictionary IDs')
    parser.add_argument('--output', required=True, type=Path)
    args = parser.parse_args()
    cache = json.loads(args.cache.read_text(encoding='utf-8')) if args.cache else {}
    scope = None
    if args.scope:
        ids = json.loads(args.scope.read_text(encoding='utf-8'))
        if not isinstance(ids, list) or not ids or len(ids) != len(set(ids)):
            parser.error('Expected a non-empty array of unique IDs')
        scope = set(ids)
        cache = {k:v for k,v in cache.items() if k in scope}
    print(compare(load_evidence(args.leads, scope=scope), cache, args.output))
