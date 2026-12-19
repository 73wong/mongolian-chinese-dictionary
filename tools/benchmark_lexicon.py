"""Replay a historical audit, freezing all predictions before reading outcomes."""
import argparse
import csv
from hashlib import sha256
import io
import os
from pathlib import Path
import time

from lexicon_packets import read, dump, screen, export, expand, excerpt, short_ids
import lexicon_followup as lf


def check(test, message):
    if not test:
        raise ValueError(message)


def table(path):
    with path.open(encoding='utf-8-sig', newline='') as f:
        return list(csv.DictReader(f))


def token_counter(file):
    import tiktoken
    import shutil
    # Install a verified local vocab in the runtime cache. No download at benchmark time.
    expected = '446a9538cb6c348e3516120d7c08b09f57c36495e2acfffe59a5bf8b0cfb1a2d'
    check(sha256(file.read_bytes()).hexdigest()==expected,'Incorrect o200k_base vocabulary')
    cache = file.parent/'token-cache'
    cache.mkdir(exist_ok=True)
    url = b'https://openaipublic.blob.core.windows.net/encodings/o200k_base.tiktoken'
    from hashlib import sha1
    dst = cache/sha1(url).hexdigest()
    if not dst.exists() or dst.read_bytes()!=file.read_bytes():
        shutil.copyfile(file,dst)
    os.environ['TIKTOKEN_CACHE_DIR'] = str(cache.resolve())
    enc = tiktoken.get_encoding('o200k_base')
    return lambda text: len(enc.encode_ordinary(text))


def measure(order, positives):
    offsets = [k for k,i in enumerate(order,1) if i in positives]
    return dict(top100=sum(k<=100 for k in offsets),top200=sum(k<=200 for k in offsets),
                mean_position=round(sum(offsets)/len(offsets),2),last=max(offsets))


def run(batch, out, model=None, vocab=None, live=None):
    before = batch/'before'
    db = before/'dictionary.db'
    scope = read(batch/'scope.json')
    check(len(scope)==len(set(scope)), 'Duplicate scope IDs')
    scope = set(scope)
    checksum = sha256(db.read_bytes()).hexdigest()
    check(checksum==(before/'dictionary-db-version.txt').read_text().strip(),'Snapshot mismatch')
    start = time.monotonic()
    data = screen(before/'leads.tsv',db,scope)
    items, rows, gloss = data
    order, packets, cold = export(out/'cold',data)
    check(len(order)==len(scope) and set(order)==scope,'Lost or duplicated input')
    predictions = {i:t['target'] for i,t in items.items() if t['target']}
    result = dict(snapshot=checksum,cold=cold,local_seconds=round(time.monotonic()-start,2))
    if model:
        from lexicon_semantic import rank, FILES
        start = time.monotonic()
        scores = rank(data,model)
        semantic_order, _, _ = export(out/'experiment',data,scores)
        check(set(semantic_order)==scope and len(semantic_order)==len(scope),'Model dropped a row')
        result['model'] = dict(scored=len(scores),seconds=round(time.monotonic()-start,2),files=FILES)
    # Only now load reference decisions. None of these labels participate in screening.
    labels = {r['ID']:r for r in table(batch/'results.csv') if r['ID'] in scope}
    check(set(labels)==scope,'Missing outcomes')
    changes = {i for i in labels if labels[i]['结果']=='已改'}
    open_ids = {i for i in labels if labels[i]['结果']=='待补证'}
    priority = {r['ID'] for r in table(before/'priority.csv')}
    check(priority<=scope,'Priority entries outside scope')
    for i,r in labels.items():
        check(r['原释义']==lf.definition(rows[i]) and r['原词头']==rows[i]['mongolian']
              and r['原西里尔文']==(rows[i].get('pronunciation_extra') or '').strip(),'Stale labels '+i)
    # A separate test of deterministic proposals, comparing the whole rendered definition.
    correct = []
    for i,j in predictions.items():
        pos = lf.definition(rows[i]).split('〕',1)[0]+'〕'
        candidate = pos+'（同 '+rows[j]['mongolian']+'）'+lf.definition(rows[j])[len(pos):]
        if i in changes and labels[i]['现释义']==candidate:
            correct.append(i)
    result['proposals'] = dict(count=len(predictions),exact=len(correct),
                               conflicts=sorted(predictions.keys()-set(correct)))
    result['historical'] = dict(changed=len(changes),unresolved=len(open_ids),
                                priority=len(priority),changed_omitted=len(changes-set(order)),
                                deferred_omitted=len(open_ids-set(order)))
    result['rule_order'] = measure(order,changes)
    if model:
        result['model']['order'] = measure(semantic_order,changes)
    result['groups'] = {}
    for name in cold['groups']:
        ids = {i for i in items if items[i]['group']==name}
        result['groups'][name] = [len(ids),len(ids&changes),len(ids&open_ids)]
    if vocab:
        count = token_counter(vocab)
        old = [r for r in table(before/'results.csv') if r['ID'] in scope]
        check(len(old)==len(scope) and {r['ID'] for r in old}==scope,'Missing original review rows')
        stream = io.StringIO()
        writer = csv.DictWriter(stream,fieldnames=old[0].keys())
        writer.writeheader()
        writer.writerows(old)
        codes = short_ids(items)
        # The second baseline excludes repeated before/after columns, decisions and notes.
        minimal = ['ID','传统蒙古文','原转写','现西里尔文','现释义','候选词及编号','标题提示','详解编号和节选']
        bare = ''.join('\t'.join(r[k] for k in minimal)+'\n' for r in old)
        details = {i:dict(code=codes[i],**expand(i,items[i],rows,gloss)) for i in scope}
        extras = {i:count(excerpt(d,delta=True)) for i,d in details.items()}
        full = {i:count(excerpt(d)) for i,d in details.items()}
        base = sum(count(s) for s in packets)
        check(all(p.count('\n')>=2 for p in packets),'Empty packet')
        check({line.split()[0] for p in packets for line in p.splitlines()[1:]}==set(codes.values()),
              'Missing packet IDs')
        result['tokens'] = dict(encoding='o200k_base',old_csv=count(stream.getvalue()),
                                old_fields=count(bare),packets=base,
                                expand_priority=base+sum(extras[i] for i in priority),
                                full_priority=base+sum(full[i] for i in priority),
                                expand_historical=base+sum(extras[i] for i in changes|open_ids),
                                expand_everything=base+sum(extras.values()),
                                full_everything=base+sum(full.values()))
    if live:
        ledger = read(batch/'cache.json')
        warm = screen(batch/'after/leads.tsv',live,scope,ledger)
        pending,_,stats = export(out/'warm',warm)
        # Reused dispositions must not silently convert open questions to approvals.
        kept = {i for i,t in warm[0].items() if t['state']=='kept'}
        deferred = {i for i,t in warm[0].items() if t['state']=='deferred'}
        check(not kept & (changes|open_ids), 'Incorrect cache reuse')
        check(deferred<=open_ids,'Unexpected deferred row')
        stats.update(absent=len(scope-warm[0].keys()),pending=len(pending),
                     deferred_visible=len(deferred),missed_open=len(open_ids-(deferred|set(pending))))
        check(not stats['missed_open'],'Missing unresolved case')
        result['warm'] = stats
    dump(out/'metrics.json',result)
    return result


if __name__=='__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('batch',type=Path)
    parser.add_argument('output',type=Path)
    parser.add_argument('--model',type=Path)
    parser.add_argument('--vocab',type=Path)
    parser.add_argument('--after-db',type=Path)
    a = parser.parse_args()
    r = run(a.batch,a.output,a.model,a.vocab,a.after_db)
    for k in ('historical','proposals','rule_order','tokens'):
        if k in r:
            print(k,r[k])
    if 'model' in r:
        print('model',r['model']['order'])
    if 'warm' in r:
        print('warm',r['warm']['routes'])
