"""Recheck cited Mongolian Wiktionary pages offline. Never modifies the dictionary."""
import argparse
import bz2
from collections import Counter
import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
REVIEW = ROOT / 'data/review'


def check_pages(path, candidates):
    words = {item['cyrillic'] for item in candidates}
    if not words or '' in words:
        raise ValueError('Missing spelling')
    pattern = re.compile(r'(?<![\w-])(?:' + '|'.join(map(re.escape, sorted(words))) + r')(?![\w-])')
    hits = {w: set() for w in words}
    titles = set()
    with bz2.open(path) as stream:
        events = ET.iterparse(stream, events=('start', 'end'))
        _, root = next(events)
        for event, page in events:
            if event != 'end' or not page.tag.endswith('}page'):
                continue
            if page.findtext('{*}ns') == '0' and page.find('{*}redirect') is None:
                title = page.findtext('{*}title')
                if title in words:
                    titles.add(title)
                for word in set(pattern.findall(page.findtext('{*}revision/{*}text') or '')):
                    if word != title:
                        hits[word].add(title)
            root.clear()
    return titles, hits


def check_citations(candidates, report, titles, hits):
    lines = [line for line in report.splitlines() if re.match(r'^\| [0-9]+ \|', line)]
    if len(lines) != len(candidates):
        raise ValueError('Review row count changed')
    levels = Counter()
    for i, (row, line) in enumerate(zip(candidates, lines), 1):
        cols = [s.strip() for s in line.strip('|').split('|')]
        word = row['cyrillic']
        if cols[:3] != [str(i), row['mongolian'], word] or row['id'] not in line:
            raise ValueError(f'Anchor changed in row {i}')
        sources = re.findall(r'https://mn.wiktionary.org/wiki/([^)]+)', line)
        if not sources or not all((title == word and title in titles) or title in hits[word]
                                  for title in sources):
            raise ValueError(f'Check Wiktionary references in row {i}')
        levels[cols[3]] += 1
    return levels


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('dump', nargs='?', type=Path, default=ROOT/'verification/mnwiktionary-pages.xml.bz2')
    args = parser.parse_args()
    candidates = json.loads((REVIEW/'cyrillic-004.json').read_text())
    titles, hits = check_pages(args.dump, candidates)
    print(f'{len(candidates)} IDs, {len(hits)} forms, {len(titles)} titles, '
          f'{sum(bool(pages) for pages in hits.values())} in other articles')
    print(check_citations(candidates, (REVIEW/'review-004-senses.md').read_text(), titles, hits))


if __name__ == '__main__':
    main()
