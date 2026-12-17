"""Compare linked Mongoltoli head fields offline. Never fetch pages or modify app data."""
import argparse
from collections import Counter
import csv
import json
from pathlib import Path
import re

from lexicon_index import CACHE, CYR, REVIEW, ROOT, nfc

LOCAL = CACHE / 'mongoltoli'
LINKS = REVIEW / 'mongoltoli-links.tsv'
COLUMNS = ['source_id', 'word', 'sense', 'traditional', 'roman']
SENSE = re.compile(r'(?:I|II|III|IV|V|VI|VII|VIII|IX|X)?')
HEAD = re.compile(r'[᠋-᠎ᠠ-ᡂ]+(?:[ \u202f][᠋-᠎ᠠ-ᡂ]+)*')
SUFFIX = ' ᠦᠭᠡᠢ'
TITLE = re.compile(r'([А-ЯЁӨҮ]+)(?:\s+([IVX]+))?\s+Image')


def extract(text):
    """One rendered detail page. Keep the heading and script block before neighbours."""
    lines = []
    for line in text.splitlines():
        line = line.strip()
        if line.lstrip('# ').upper() == 'ХӨРШ ҮГ':
            break
        if line:
            lines.append(line)
    titles = [(i, TITLE.fullmatch(line)) for i, line in enumerate(lines) if TITLE.fullmatch(line)]
    if len(titles) != 1:
        raise ValueError('Missing or ambiguous main heading')
    i, title = titles[0]
    scripts = [j for j in range(i + 1, len(lines)) if HEAD.fullmatch(lines[j])]
    if len(scripts) != 1 or scripts[0] + 1 >= len(lines):
        raise ValueError('Missing or ambiguous traditional field')
    j = scripts[0]
    return title[1].lower(), title[2] or '', lines[j], lines[j + 1]


def stage(folder):
    """Read only linked numeric filenames. Keep the last checked TSV intact."""
    table = []
    for key in sorted({link['source_id'] for link, _, _ in targets()}):
        page = folder / (key + '.txt')
        if page.is_file():
            try:
                table.append([key, *extract(page.read_text(encoding='utf-8-sig'))])
            except ValueError as exc:
                raise ValueError(f'{page.name}: {exc}') from exc
    if not table:
        raise ValueError('No matching text files')
    LOCAL.mkdir(parents=True, exist_ok=True)
    output = LOCAL / 'heads.next.tsv'
    with output.open('w', encoding='utf-8', newline='') as stream:
        writer = csv.writer(stream, delimiter='\t', lineterminator='\n')
        writer.writerow(COLUMNS)
        writer.writerows(table)
    print(output.name, len(load_heads(output)), 'records')


def records(path, columns):
    with path.open(encoding='utf-8-sig', newline='') as stream:
        reader = csv.DictReader(stream, delimiter='\t')
        if reader.fieldnames != columns:
            raise ValueError(f'Unexpected columns in {path.name}')
        for row in reader:
            if (None in row or None in row.values()
                    or not re.fullmatch('[1-9][0-9]*', row['source_id'])
                    or not SENSE.fullmatch(row['sense'])):
                raise ValueError(f'Invalid record on line {reader.line_num}')
            yield row


def load_heads(path):
    heads = {}
    for row in records(path, COLUMNS):
        key = row['source_id']
        if key in heads:
            raise ValueError('Duplicate dictionary ID ' + key)
        if (not CYR.fullmatch(row['word']) or not HEAD.fullmatch(row['traditional'])
                or not re.fullmatch(r'[a-zA-ZöüÖÜǰčšγɣχŋāēīōū]+(?:[ -][a-zA-ZöüÖÜǰčšγɣχŋāēīōū]+)*',
                                   nfc(row['roman']))):
            raise ValueError('Incomplete or unsupported head fields for ' + key)
        heads[key] = row
    return heads


def compare(item, sense, remote):
    if not remote:
        return 'missing', ''
    if sense and sense != remote['sense']:
        return 'sense_conflict', ''
    local, other = nfc(item['mongolian']), nfc(remote['traditional'])
    if '\u202f' in other:
        return 'separator_hold', ''
    if remote['word'].lower() != item['cyrillic'].lower():
        status = 'spelling_conflict' if local == other else 'both_differ'
    elif local == other:
        status = 'exact'
    elif local.endswith(SUFFIX) and other == local[:-1] + 'ᠶ':
        status = 'suffix_variant'
    else:
        status = 'script_diff'
    # Display comparison only. Never derive a Cyrillic spelling or normalize a head.
    raw = re.sub(r'\(n\) /[12]$', '', item['transliteration'])
    roman = raw.translate(str.maketrans('GUOjcS_', 'γüöǰčš-'))
    target = re.sub(r'-ügei$', ' ügei', nfc(remote['roman']))
    return status, 'aligned' if roman == target else 'review'


def targets():
    books = {}
    seen = set()
    for link in records(LINKS, ['batch', 'id', 'source_id', 'sense']):
        batch, key = link['batch'], link['id']
        if batch not in ('003', '004', 'released') or key in seen:
            raise ValueError('Invalid or duplicate review target ' + key)
        seen.add(key)
        if batch not in books:
            path = (ROOT / 'app/src/main/assets/cyrillic-additions.json' if batch == 'released'
                    else REVIEW / f'cyrillic-{batch}.json')
            books[batch] = {x['id']: (i, x) for i, x in enumerate(json.loads(path.read_text()), 1)}
        number, item = books[batch][key]
        trad = item['mongolian']
        if (not HEAD.fullmatch(trad) or '\u202f' in trad or '-' in item['transliteration']
                or (batch == 'released' and ' ' in trad)
                or (batch != 'released' and not re.fullmatch('[᠋-᠎ᠠ-ᡂ]+ ᠦᠭᠡᠢ', trad))):
            raise ValueError('Unexpected structure ' + key)
        yield link, number, item


def run(heads):
    lines = []
    for link, number, item in targets():
        key = link['source_id']
        row = heads.get(key, {})
        status, roman = compare(item, link['sense'], row)
        lines.append([link['batch'], number, item['id'], key, status, roman, item['cyrillic'],
                      item['mongolian'], item['transliteration'], link['sense'],
                      *[row.get(c, '') for c in COLUMNS[1:]],
                      'https://mongoltoli.mn/dictionary/detail/' + key])
    LOCAL.mkdir(parents=True, exist_ok=True)
    for name, subset in [('comparison', lines), ('missing', [r for r in lines if r[4] == 'missing'])]:
        with (LOCAL / (name + '.tsv')).open('w', encoding='utf-8-sig', newline='') as stream:
            writer = csv.writer(stream, delimiter='\t')
            writer.writerow(['batch', 'no', 'id', 'source_id', 'status', 'roman_check', 'candidate',
                             'local_trad', 'local_roman', 'expected_sense', *COLUMNS[1:], 'url'])
            writer.writerows(subset)
    print(json.dumps(dict(total=len(lines), status=Counter(r[4] for r in lines),
                          roman=Counter(r[5] for r in lines if r[5]))))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    actions = parser.add_mutually_exclusive_group()
    actions.add_argument('--heads', type=Path, default=LOCAL / 'heads.tsv')
    actions.add_argument('--extract', type=Path, help='Stage fields from local rendered detail texts')
    actions.add_argument('--list-only', action='store_true', help='Print linked targets without a snapshot')
    args = parser.parse_args()
    if args.extract:
        stage(args.extract)
    elif args.list_only:
        for link, number, item in targets():
            print(link['batch'], number, link['source_id'], item['cyrillic'], link['sense'], sep='\t')
    else:
        run(load_heads(args.heads))
