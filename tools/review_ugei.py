"""Stage independent -гүй review batches. No writes to app assets."""
import bz2
import csv
import gzip
import hashlib
import json
import re
import unicodedata
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict

from review_dictionary import OUT, ROOT, rows

LOCAL = ROOT / 'verification'
END = ' ᠦᠭᠡᠢ'
OPTIONAL = '(᠊ᠨ)'
CYR = r'[а-яёөү]+'
DETAIL = 'https://mongoltoli.mn/dictionary/detail/'
LOOKUPS = {
    'хэрэггүй': 120654, 'аюулгүй': 8820, 'нэргүй': 65533,
    'аргагүй': 6617, 'амаргүй': 4582, 'зүйргүй': 49931,
}
# Each digest identifies the local reference snapshot, not an app dependency.
FILES = {
    'mn_MN.dic': '6e5323431e9a0ec371f6b780143f4719836793562a27711bfef17248fc0eac6f',
    'mn_MN.aff': '4b1272d58376c8c7822ed7952db532f6744ea2a6f228ec1108a03d3c59e89f10',
    'mnwiktionary-titles.gz': '208e103bd61cb2f24cec1e2d144941c21639a9ab23d3bcb9815e267e3863c8ec',
    'mnwiki-pages.xml.bz2': '7ac00389b6173501001f65e5f7a9bf8da2a13c5730e6801e0bb7bba06494a0a0',
}


def article_hits(path):
    """Count each spelling at most once per main namespace non-redirect page."""
    found = Counter()
    sample = {}
    pattern = re.compile(r'(?<![\w-])[а-яёөү]+гүй(?![\w-])')
    with bz2.open(path) as src:
        parser = ET.iterparse(src, events=('start', 'end'))
        _, root = next(parser)
        for event, page in parser:
            if event != 'end' or not page.tag.endswith('}page'):
                continue
            if page.findtext('{*}ns') == '0' and page.find('{*}redirect') is None:
                text = page.findtext('{*}revision/{*}text') or ''
                text = re.sub(r'<!--.*?-->|<ref\b[^>]*>.*?</ref>|https?://\S+', ' ', text, flags=re.S)
                for word in set(pattern.findall(text.lower())):
                    found[word] += 1
                    sample.setdefault(word, page.findtext('{*}id'))
            root.clear()
    if not found:
        raise ValueError('Empty corpus or unexpected XML format')
    return found, sample


def snapshots():
    for name, expected in FILES.items():
        if hashlib.sha256((LOCAL / name).read_bytes()).hexdigest() != expected:
            raise ValueError(f'Check reference snapshot before changing digest: {name}')
    with gzip.open(LOCAL / 'mnwiktionary-titles.gz', 'rt', encoding='utf8') as f:
        titles = {line.strip() for line in f}
    # Only use the unconditional, zero-change path to flag 08 and literal entries.
    # This is a limited spelling check, not a full Hunspell implementation.
    rules = (LOCAL / 'mn_MN.aff').read_text().splitlines()
    if 'FLAG long' not in rules or 'SFX 08 0 гүй .' not in rules:
        raise ValueError('Unexpected affix rules')
    suffix = {'08'}
    for line in rules:
        fields = line.split()
        if (len(fields) == 5 and fields[0] == 'SFX' and fields[2] == '0'
                and fields[3].startswith('/') and fields[4] == '.'
                and '08' in re.findall('..', fields[3][1:])):
            suffix.add(fields[1])
    literal, derived = set(), set()
    with (LOCAL / 'mn_MN.dic').open(encoding='utf8') as f:
        for line in f:
            stem, _, flags = line.strip().partition('/')
            codes = set(re.findall('..', flags))
            if codes & {'!!', 'oc'}:
                continue
            if stem.endswith('гүй'):
                literal.add(stem)
            if codes & suffix:
                derived.add(stem + 'гүй')
    return titles, literal, derived


def head(row):
    return unicodedata.normalize('NFC', row['mongolian'])


APPLIED_BATCHES = ('cyrillic-007.json', 'cyrillic-009.json', 'cyrillic-010.json', 'cyrillic-011.json', 'cyrillic-012.json', 'cyrillic-013.json')


def applied_ids(data):
    """Check the IDs, both anchors and the compiled spelling before retiring review rows."""
    by_id = {r['id']: r for r in data}
    applied = set()
    for filename in APPLIED_BATCHES:
        for item in json.loads((OUT / filename).read_text()):
            ident = item['id']
            r = by_id.get(ident)
            if (ident in applied or not r or r.get('pronunciation_extra') != item['cyrillic']
                    or any(r[k] != item[k] for k in ('mongolian', 'transliteration'))):
                raise ValueError('Recheck applied Ugei entry or rebuild dictionary.db: ' + ident)
            applied.add(ident)
    return applied


def pending_queue(data):
    applied = applied_ids(data)
    with (OUT / 'ugei.csv').open(encoding='utf-8-sig', newline='') as stream:
        for item in csv.DictReader(stream):
            if item['词条ID'] not in applied:
                yield item


def base_form(row, index):
    """A reason instead of a spelling means no proposed overlay for this ID."""
    h = head(row)
    stem = h[:-len(END)]
    if (not h.endswith(END) or not re.fullmatch('[᠋-᠎ᠠ-ᡂ]+', stem)
            or not re.fullmatch(r"[^\s-]+ Ugei", row['transliteration'])):
        return '', [], '结构或格标记'
    if row.get('pronunciation_extra'):
        return '', [], '已有拼写'
    if len(index[h]) != 1:
        return '', [], '完整词头重名'
    if re.search('[→⇒＝]', row['definition'][:10]):
        return '', [], '参见或等号'
    if re.search('〈[方旧口]〉', row['definition'][:10]):
        return '', [], '方言或用法标记'
    if stem.endswith(('ᠬᠤ', 'ᠬᠦ')):
        return '', [], '疑似动词否定'
    bases = index.get(stem) or index.get(stem + OPTIONAL, [])
    if not bases:
        return '', [], '无对应前词'
    forms = {b.get('pronunciation_extra', '') for b in bases}
    if len(forms) != 1:
        return '', bases, '前词有不同拼写'
    raw = forms.pop()
    # Only allow the observed optional-n notations on explicit optional-n heads.
    if head(bases[0]) == stem + OPTIONAL:
        raw = re.sub(r'\((н|ан|эн|өн|амин)\)$', '', raw)
    if not re.fullmatch(CYR, raw):
        return '', bases, '前词多形或含括注'
    if raw in {'юутай', 'тэмдгээ', 'эмээл', 'хөдөлгөө', 'хариу', 'саваа', 'хог',
               'зөв', 'хүнд', 'ухаа', 'тэн', 'ё', 'өөр', 'хойш'}:
        return '', bases, '前词义项或词干需单核'
    return raw + 'гүй', bases, ''


def classify(data, references, articles):
    titles, literal, derived = references
    counts, samples = articles
    index = defaultdict(list)
    for r in data:
        index[head(r)].append(r)
    results = []
    for r in data:
        if not head(r).endswith(END) or r.get('pronunciation_extra') or len(head(r).split()) != 2:
            continue
        word, bases, why = base_form(r, index)
        proof = []
        if word in titles:
            proof.append('维词')
        if word in literal:
            proof.append('词表')
        if word in derived:
            proof.append('词缀')
        n = counts.get(word, 0)
        if word in LOOKUPS or word == 'үнэгүй':
            proof.append('详解')
        if word and not (word in titles or word in literal or '详解' in proof
                         or (word in derived and n >= 2)):
            why = '整词证据不足'
        extra = []
        if bases and head(bases[0]).endswith(OPTIONAL):
            extra.append('隐性 n')
        if len(bases) > 1:
            extra.append('前词同形')
        if n:
            proof.append(f'百科 {n} 页')
        if word and not why and not (word in literal or word in derived):
            extra.append('词表未佐证')
        results.append(dict(row=r, bases=bases, word=word, why=why, flags=extra, proof=proof,
                            pages=n, page=samples.get(word, '')))
    collisions = Counter(x['word'] for x in results if not x['why'])
    for x in results:
        if collisions[x['word']] > 1:
            x['flags'].append('异头同拼')
    return results


def confirmed():
    # Read the actual review record. Only rows with stable IDs and matching forms qualify.
    approved = {}
    for line in (OUT / 'cyrillic-notes.md').read_text().splitlines():
        fields = [v.strip() for v in line.strip('|').split('|')]
        if len(fields) == 5 and fields[-1].startswith('entry-'):
            approved[fields[-1]] = (fields[0], fields[1], fields[3])
    return approved


def batches(results):
    approved = confirmed()
    groups = defaultdict(list)
    for x in results:
        r = x['row']
        if r['id'] in approved:
            if x['why'] or approved.pop(r['id']) != (r['mongolian'], r['transliteration'], x['word']):
                raise ValueError('Confirmed example changed: ' + r['id'])
            x['flags'].insert(0, '已确认拼写')
            group = '003'
        elif x['why']:
            group = 'hold'
        else:
            group = '004' if x['flags'] else '003'
        groups[group].append(x)
    if approved:
        raise ValueError('Missing confirmed examples: ' + str(approved))
    return groups


def dictionary_url(word, row):
    # The two амаргүй records have distinct senses and traditional heads.
    if word == 'амаргүй':
        if head(row) == 'ᠠᠮᠠᠷ' + END:
            return 'https://mongoltoli.mn/search.php?opt=1&ug_id=4584&word=АМАРГҮЙ'
        if head(row) != 'ᠠᠮᠤᠷ' + END:
            raise ValueError('Unreviewed амаргүй head: ' + head(row))
    if word in LOOKUPS:
        return DETAIL + str(LOOKUPS[word])
    if word == 'үнэгүй':
        return 'https://mongoltoli.mn/search.php?opt=1&ug_id=100681&word=ҮНЭГҮЙ'
    return ''


def evidence(x):
    word = x['word']
    links = {'维词': f'https://mn.wiktionary.org/wiki/{word}', '详解': dictionary_url(word, x['row'])}
    if x['page']:
        links[f"百科 {x['pages']} 页"] = f"https://mn.wikipedia.org/?curid={x['page']}"
    return ' · '.join(f'[{p}]({links[p]})' if p in links else p for p in x['proof'])


def report(group, items):
    regular = group == '003'
    label = '普通候选与已确认样例' if regular else '需重点复核的候选'
    guide = ('先核对已确认的三条，再看 нэргүй 等新词。注意 магадгүй 一类的引申义。'
             if regular else '请对照前词括注、同形词和隐性 n，尤其注意两个 амаргүй 的传统词头和义项。'
             '另见[逐条外典复核](review-004-senses.md)，按 ID 核对，重新生成后序号可能变化。')
    lines = [f'# 第 {group} 批 · {label}', '',
             f'共 {len(items)} 条。[候选 JSON](cyrillic-{group}.json) 尚未合并。{guide}', '',
             '[筛选和证据说明](ugei.md) · [全部审校记录及 ID](ugei.csv)', '',
             '| 序 | 传统蒙古文 | 转写 | 原释义摘录 | 前词原拼写 | 候选 | 证据 | 提示 | 页段 |',
             '| ---: | --- | --- | --- | --- | --- | --- | --- | --- |']
    overlay = []
    for i, x in enumerate(items, 1):
        r, word = x['row'], x['word']
        source = dictionary_url(word, r) or f'data/review/review-{group}.md#{i}'
        overlay.append({**{k:r[k] for k in ('id','mongolian','transliteration')},
                        'cyrillic':word, 'source':source})
        gloss = r['definition'].split('：')[0]
        columns = [f'<a id="{i}"></a>{i}', r['mongolian'], r['transliteration'],
                   gloss[:52] + ('…' if len(gloss) > 52 else ''),
                   x['bases'][0]['pronunciation_extra'], '**'+word+'**', evidence(x),
                   '、'.join(x['flags']) or '待抽查', r['source_page']]
        lines.append('| ' + ' | '.join(s.replace('|', '\\|').replace('\n',' ') for s in columns) + ' |')
    (OUT / f'review-{group}.md').write_text('\n'.join(lines)+'\n')
    (OUT / f'cyrillic-{group}.json').write_text(json.dumps(overlay, ensure_ascii=False, indent=2)+'\n')


def write(data, groups):
    with (OUT / 'ugei.csv').open('w', newline='', encoding='utf-8-sig') as f:
        writer = csv.writer(f, lineterminator='\n')
        writer.writerow(['批次','序号','传统蒙古文','转写','中文原义及例句','前词词头','前词原拼写',
                         '候选','证据','提示或暂缓原因','页段','词条ID','前词ID','百科示例','详解词典'])
        for g in ['003','004','hold']:
            items = groups[g]
            items.sort(key=lambda x: ('已确认拼写' not in x['flags'], x['why'],
                                      not dictionary_url(x['word'], x['row']), -x['pages'], x['word']))
            if g != 'hold':
                report(g, items)
            for i,x in enumerate(items,1):
                r, bases = x['row'], x['bases']
                writer.writerow([g if g!='hold' else '暂缓',i,r['mongolian'],r['transliteration'],
                                 r['definition'],bases[0]['mongolian'] if bases else '',
                                 ' / '.join(dict.fromkeys(b.get('pronunciation_extra','') for b in bases)),
                                 '' if x['why'] else x['word'], '、'.join(x['proof']) if not x['why'] else '',
                                 x['why'] or '、'.join(x['flags']) or '待抽查', r['source_page'],r['id'],
                                 ' '.join(b['id'] for b in bases),
                                 'https://mn.wikipedia.org/?curid='+x['page'] if x['page'] and not x['why'] else '',
                                 dictionary_url(x['word'], r)])
    missing = [r for r in data if head(r).endswith(END) and not r.get('pronunciation_extra')]
    markers = sum('\u202f' in head(r) or '-' in r['transliteration'] for r in missing)
    held = Counter(x['why'] for x in groups['hold'])
    summary = '\n'.join(f'| {reason} | {n} |' for reason,n in held.most_common())
    a,b,c = map(lambda group:len(groups[group]), ('003','004','hold'))
    (OUT / 'ugei.md').write_text(f"""# ᠦᠭᠡᠢ 连写审校

下表和 CSV 保留初审时的编号及状态。[第 007 批](review-007.md)已从暂缓项中补入 41 条，后续查证会跳过这些词条。

本轮仅覆盖传统词头中独立成词、位于末尾的 ᠦᠭᠡᠢ。共 {len(missing)} 个缺项，其中 {a+b+c} 个为双单元词头。其余 {len(missing)-a-b-c} 个多单元词头暂缓，含 {markers} 个带窄不换行空格或转写连字符的词头。这些标记仅用于排除，不能直接判断语法格。

| 处理 | 条数 | 抽查重点 |
| --- | ---: | --- |
| [003 审校单](review-003.md) · [JSON](cyrillic-003.json) | {a} | 包含 [已确认的 {len(confirmed())} 个样例](cyrillic-notes.md)，其他词逐项对照词义 |
| [004 审校单](review-004.md) · [JSON](cyrillic-004.json) | {b} | 隐性 n、前词同形、异头同拼或拼写词表未佐证 |
| [暂缓及全部 ID 对照](ugei.csv) | {c} | 在 CSV 中筛选「暂缓」，候选栏留空 |

两批共 {a+b} 条，含 {a+b-len(confirmed())} 条新提案。按词条 ID 计数，不合并同拼词。未写入正式覆盖层。审校时可直接回复批次和序号。

## 判断依据

传统蒙古文按 NFC 匹配，保留变体选择符和分隔符。首选原样前词，仅在无直接匹配时查找带 (᠊ᠨ) 的前词。只使用一致的单一拼写。隐性 n 的括注处理单列复核。候选用前词拼写加 -гүй，不用音标反推。转写仅作结构检查。

* 「详解」链接到《蒙古语大详解词典》的整词页。「维词」表示[蒙古语维基词典词头索引](https://dumps.wikimedia.org/mnwiktionary/latest/)有同拼写标题。「词表」指 [dict-mn](https://github.com/bataak/dict-mn) 2026.11.10 版直接列出该词形。满足其中一项可送审。
* 「词缀」仅表示 dict-mn 的前词标志可经无条件、零变化规则接 08 类 гүй。单凭这项不能送审，还需在至少两个[蒙古语维基百科](https://dumps.wikimedia.org/mnwiki/latest/)正文页匹配整词。百科计数按主名字空间非重定向页去重，忽略大小写。链接指向一个示例页，百科源码可能含模板、人名或同形词。页数不能代表用户查词频率。
* 上述证据用于核对拼写，无法确认所有义项。只有标明「已确认拼写」的行经过项目维护者确认。原释义与例句见 CSV，词义存在疑问时保留原记录。

## 双单元暂缓原因

每条仅列首个命中原因。结构不符、疑似动词否定、参见、歧义或缺少整词证据都不会自动写入 JSON。

| 原因 | 数量 |
| --- | ---: |
{summary}

## 复核与再生成

脚本 [review_ugei.py](../../tools/review_ugei.py) 只读成品库。将以下四个公开快照放在项目根目录的 verification/，文件名和 SHA-256 见脚本 FILES。运行 `python3 tools/review_ugei.py` 重建清单。上游 latest 和 main 会更新，换快照前请另存旧报告，复核指纹与词缀规则。

* [mn_MN.dic](https://raw.githubusercontent.com/bataak/dict-mn/main/mn_MN/mn_MN.dic) 和 [mn_MN.aff](https://raw.githubusercontent.com/bataak/dict-mn/main/mn_MN/mn_MN.aff)，Batmunkh Dorjgotov，MPL 2.0。
* [mnwiktionary-titles.gz](https://dumps.wikimedia.org/mnwiktionary/latest/mnwiktionary-latest-all-titles-in-ns0.gz) 和 [mnwiki-pages.xml.bz2](https://dumps.wikimedia.org/mnwiki/latest/mnwiki-latest-pages-articles.xml.bz2)，Wikimedia 项目贡献者。仓库仅保留比对结果、页数和链接。
""")


if __name__ == '__main__':
    records = rows()
    # Reproduce the original numbered sheets without changing the live dictionary.
    applied = applied_ids(records)
    for record in records:
        if record['id'] in applied:
            record.pop('pronunciation_extra')
    refs = snapshots()
    evidence_counts = article_hits(LOCAL / 'mnwiki-pages.xml.bz2')
    write(records, batches(classify(records, refs, evidence_counts)))
