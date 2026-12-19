"""Offline review packets. No labels or asset writes during screening."""
import argparse
import csv
import json
import re
from collections import Counter, defaultdict
from pathlib import Path

import lexicon_followup as lf

HEADER = "短ID 转写 西里尔文 汉译 | #详解号和节选。≠候选，≈同形，…需展开。只作初筛。"
POINTER = re.compile(r'(〔[^〕]+〕)[→＝]?\s*([ᠠ-᡿᠎]+)\s*\((?:本段:)?(\d+[abc]?)\)')
DAMAGE = re.compile(r'[■□�\ue000-\uf8ff]|[綀-緿]{3,}|〕子，')


def dump(path, obj):
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')


def read(path):
    return json.loads(path.read_text(encoding='utf-8'))


def clip(text, limit):
    text = ' '.join(text.split())
    return text if len(text) <= limit else text[:limit]+'…'


def pointer_target(row, candidates):
    """Propose only a unique exact peer. Conflicting pages, homographs and chains abstain."""
    match = POINTER.fullmatch(lf.definition(row))
    if not match or not row.get('pronunciation_extra'):
        return None
    pos, head, page = match.groups()
    peers = [r for r in candidates if r['mongolian'] == head
             and re.fullmatch(page + (r'[abc]?' if page.isdigit() else ''), r.get('source_page',''))
             and lf.definition(r).startswith(pos)]
    if len(peers) != 1:
        return None
    peer = peers[0]
    if (peer['id'] == row['id'] or peer.get('pronunciation_extra') != row['pronunciation_extra']
            or re.search('[⇒→＝]', peer['definition']) or POINTER.fullmatch(lf.definition(peer))
            or DAMAGE.search(lf.definition(peer))):
        return None
    return peer['id']


def classify(lead, row, ev):
    flags = set(lead['flags'].split(','))
    text = lf.definition(row)
    if DAMAGE.search(text) or flags & {'encoding','numbering','separator'}:
        return '字形编号'
    if POINTER.fullmatch(text) or re.search('[⇒→＝]', text):
        return '参见'
    if flags & {'different','missing_candidate'}:
        return '拼写'
    if 'sense_gap' not in flags:
        return '标题'
    return ev['category']


ORDER = ['字形编号','参见','拼写','独立转义','多义比对','搭配内转义','同形分义','标题','核对词头']


def screen(path, database, scope=None, cache=None, source=lf.TOLI_DB):
    leads, rows, index, gloss = lf.load_inputs(path, database, source, scope)
    if scope is not None and cache is None and len(leads) != len(scope):
        raise ValueError('Cold scope does not match supplied leads. Check the database snapshot.')
    by_head = defaultdict(list)
    for row in rows.values():
        by_head[row['mongolian']].append(row)
    items = {}
    for lead in leads:
        eid = lead['id']
        row = rows[eid]
        ev = lf.evidence(lead, rows, index, gloss)
        target = None
        match = POINTER.fullmatch(lf.definition(row))
        if match:
            peers = by_head[match[2]]
            target = pointer_target(row, peers)
            # Include even same-page alternatives with unrelated Cyrillic forms.
            ev['key'] = lf.digest([ev['key'], peers])
        prior = (cache or {}).get(eid)
        state = lf.route(ev, prior)
        items[eid] = dict(lead=lead, ev=ev, state=state, group=classify(lead,row,ev),
                          target=target, reason=prior['reason'] if state!='next' else '')
    return items, rows, gloss


def short_ids(items):
    ids = [i.removeprefix('entry-') for i in items]
    width = 4
    while len({i[:width] for i in ids}) < len(ids):
        width += 1
        if width > 36:
            raise ValueError('Ambiguous short IDs')
    return {i:i.removeprefix('entry-')[:width] for i in items}


def packet(code, item, row, rows, gloss):
    lead, ev = item['lead'], item['ev']
    sensitive = item['group'] in ORDER[:3]
    text = lf.definition(row)
    fields = [code, row['transliteration'], lead['current'] or '∅', clip(text, 90 if sensitive else 28)]
    if sensitive:
        fields += [row['mongolian'], row.get('pronunciation','').replace('\n','/')]
    if lead['zh_title_leads']:
        fields.append('题'+lead['zh_title_leads'])
    if item['target']:
        fields.append('参'+clip(lf.definition(rows[item['target']]),36))
    if ev['related']:
        fields.append('≈'+'、'.join(clip(lf.definition(rows[j]),10) for j in ev['related'][:2])
                      + ('…' if len(ev['related'])>2 else ''))
    hints = []
    current = set(lead['current_sense_ids'].split(','))
    for n in ev['ids']:
        w, raw = gloss[n]
        _, heads, fig = lf.summarize(raw)
        if len(ev['ids']) == 1 and fig and not sensitive:
            snippet = '转' + clip(' / '.join(fig), 54)
        else:
            snippet = clip(' / '.join(heads), 48 if len(ev['ids'])>1 else 84)
        hints.append(('' if str(n) in current else '≠'+w)+'#'+str(n)+' '+snippet)
    return ' '.join(' '.join(fields).split()) + (' | '+' | '.join(hints) if hints else '')


def expand(eid, item, rows, gloss):
    ev = item['ev']
    return dict(id=eid, key=ev['key'], group=item['group'], row=rows[eid], lead=item['lead'],
                related=[rows[j] for j in ev['related']], synonyms=ev['matches'],
                senses={str(n):gloss[n] for n in ev['ids']}, target=item['target'])


def excerpt(detail, delta=False):
    """Expand just this row, without serializing bookkeeping, links or unrelated examples."""
    row = detail['row']
    sensitive = detail['group'] in ORDER[:3]
    definition = lf.definition(row)
    fields = [detail['code']]
    if not delta or not sensitive:
        fields.extend([row['mongolian'], row.get('pronunciation','').replace('\n','/')])
    if not delta:
        fields.extend([row['transliteration'], detail['lead']['current']])
    if not delta or len(' '.join(definition.split())) > (90 if sensitive else 28):
        fields.append(definition)
    lines = [' '.join(fields)]
    only = len(detail['senses']) == 1
    for n, (word, text) in detail['senses'].items():
        _, heads, fig = lf.summarize(text)
        raw = ' / '.join(heads)
        if delta:
            if only and fig and not sensitive:
                if len(' / '.join(fig)) <= 54:
                    raw = ' / '.join(h for h in heads if not h.startswith('[шилжсэн]') or h.count('[шилжсэн]')>1)
            elif len(raw) <= (84 if only else 48):
                continue
            if not raw:
                continue
        lines.append('#'+str(n)+' '+word+' '+raw)
    for peer in detail['related']:
        lines.append('≈'+peer['mongolian']+' '+peer['transliteration']+' '+lf.definition(peer))
    lines.extend(detail['synonyms'])
    return '\n'.join(lines)+'\n'


def record(folder, decisions, cache):
    """Only explicit dispositions tied to full IDs and evidence hashes can leave the queue."""
    with (folder/'index.tsv').open(encoding='utf-8', newline='') as f:
        index = {r['id']:r for r in csv.DictReader(f, delimiter='\t')}
    ledger = read(cache) if cache.exists() else {}
    seen = set()
    for d in decisions:
        eid = d['id']
        if (eid in seen or eid not in index or d['key'] != index[eid]['key']
                or d['status'] not in ('kept','deferred') or not d['reason'].strip()):
            raise ValueError('Invalid, stale or repeated decision for '+eid)
        seen.add(eid)
        ledger[eid] = {k:d[k] for k in ('key','status','reason')}
    if not seen:
        raise ValueError('No decisions')
    tmp = cache.with_suffix('.json.tmp')
    dump(tmp,ledger)
    tmp.replace(cache)
    return len(seen)


def export(folder, data, scores=None, batch_size=24):
    items, rows, gloss = data
    codes = short_ids(items)
    ranks = scores or {}
    order = sorted(items,key=lambda i:(ORDER.index(items[i]['group']),-ranks.get(i,0),i))
    folder.mkdir(exist_ok=True, parents=True)
    queue = [i for i in order if items[i]['state']=='next']
    lines = [packet(codes[i],items[i],rows[i],rows,gloss) for i in queue]
    # A single file avoids stale numbered packets when a queue shrinks.
    packets = [HEADER+'\n'+'\n'.join(lines[j:j+batch_size])+'\n' for j in range(0,len(lines),batch_size)]
    (folder/'queue.txt').write_text(''.join(packets),encoding='utf-8')
    with (folder/'index.tsv').open('w',encoding='utf-8',newline='') as f:
        w = csv.writer(f,delimiter='\t')
        w.writerow(['code','id','key','state','group','proposal','reason'])
        for i in order:
            it = items[i]
            w.writerow([codes[i],i,it['ev']['key'],it['state'],it['group'],it['target'],it['reason']])
    with (folder/'detail.jsonl').open('w',encoding='utf-8') as f:
        for i in order:
            f.write(json.dumps(dict(code=codes[i],**expand(i,items[i],rows,gloss)),ensure_ascii=False)+'\n')
    stats = dict(total=len(items),routes=dict(Counter(it['state'] for it in items.values())),
                 groups=dict(Counter(items[i]['group'] for i in queue)),packets=len(packets))
    dump(folder/'summary.json',stats)
    return queue, packets, stats


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folder',type=Path)
    parser.add_argument('--leads',type=Path)
    parser.add_argument('--database',type=Path,default=lf.DICT_DB)
    parser.add_argument('--scope',type=Path)
    parser.add_argument('--model',type=Path,help='Optional local E5 folder, changes order only')
    parser.add_argument('--cache',type=Path)
    parser.add_argument('--show',nargs='+')
    parser.add_argument('--delta',action='store_true',help='Only context not already shown in the same packet')
    parser.add_argument('--raw',action='store_true',help='Include sources and unabridged glosses with --show')
    parser.add_argument('--record',type=Path,help='JSON decisions to merge into --cache')
    parser.add_argument('--page',type=int)
    a = parser.parse_args()
    if sum(x is not None for x in (a.show,a.record,a.leads,a.page)) != 1:
        parser.error('Select exactly one action')
    if a.record:
        if not a.cache:
            parser.error('--record needs --cache')
        print(record(a.folder, read(a.record), a.cache))
    elif a.show:
        wanted = set(a.show)
        with (a.folder/'detail.jsonl').open(encoding='utf-8') as f:
            for line in f:
                obj = json.loads(line)
                if obj['code'] in wanted:
                    print(line if a.raw else excerpt(obj,a.delta),end='')
                    wanted.remove(obj['code'])
        if wanted:
            parser.error('Unknown code(s) '+str(wanted))
    elif a.page is not None:
        text = (a.folder/'queue.txt').read_text(encoding='utf-8')
        pages = text.split(HEADER+'\n')[1:]
        if not 1 <= a.page <= len(pages):
            parser.error('Page outside queue')
        print(HEADER+'\n'+pages[a.page-1],end='')
    elif a.leads:
        ids = read(a.scope) if a.scope else None
        if ids is not None and (not isinstance(ids,list) or not ids or len(ids)!=len(set(ids))):
            parser.error('Expected a nonempty array of unique IDs')
        data = screen(a.leads,a.database,set(ids) if ids else None,read(a.cache) if a.cache else None)
        scores = None
        if a.model:
            from lexicon_semantic import rank
            scores = rank(data, a.model)
        print(export(a.folder,data,scores)[2])
    else:
        parser.error('Choose --leads, --page or --show')


if __name__ == '__main__':
    main()
