"""Read only compiled data. Review candidates never enter the APK build."""
import csv
import json
import re
import sqlite3
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path

import resolve_references
from build_dictionary_db import LEGACY_ALIASES

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'app/src/main/assets'
OUT = ROOT / 'data/review'
# Hand-selected everyday expressions. Traditional spelling, sense, Khalkha, Mongoltoli entry.
BATCH = [
    ('ᠠᠷᠠᠳ ᠲᠦᠮᠡᠨ', '人民', 'ард түмэн', 91229),
    ('ᠪᠠᠭ᠎ᠠ ᠰᠤᠷᠭᠠᠭᠤᠯᠢ', '小学', 'бага сургууль', 9729),
    ('ᠶᠡᠬᠡ ᠰᠤᠷᠭᠠᠭᠤᠯᠢ', '大学', 'их сургууль', 52997),
    ('ᠡᠴᠢᠭᠡ ᠡᠬᠡ', '父母', 'эцэг эх', 137690),
    ('ᠨᠡᠢᠰᠯᠡᠯ ᠬᠣᠲᠠ', '首都', 'нийслэл хот', 62359),
    ('ᠮᠣᠩᠭᠣᠯ ᠭᠡᠷ', '蒙古包', 'монгол гэр', 57392),
    ('ᠰᠦᠲᠡᠢ ᠴᠠᠢ', '奶茶', 'сүүтэй цай', 122506),
    ('ᠰᠢᠨ᠎ᠡ ᠵᠢᠯ', '新年', 'шинэ жил', 42570),
    ('ᠥᠩᠭᠡᠷᠡᠭᠰᠡᠨ ᠵᠢᠯ', '去年', 'өнгөрсөн жил', 42570),
    ('ᠴᠠᠭ ᠠᠭᠤᠷ', '天气', 'цаг уур', 122124),
]


FREQUENT = [
    ('ᠣᠯᠠᠨ ᠲᠦᠮᠡᠨ', '群众', 'олон түмэн', 91230),
    ('ᠤᠯᠤᠰ ᠲᠥᠷᠥ', '①政治', 'улс төр', 88746),
    ('ᠠᠬ᠎ᠠ ᠳᠡᠭᠦᠦ', '①兄弟', 'ах дүү', 8169),
    ('ᠠᠵᠤ ᠠᠬᠤᠢ', '经济', 'аж ахуй', 2287),
]


def rows():
    with sqlite3.connect((ASSETS / 'dictionary.db').as_uri() + '?mode=ro', uri=True) as db:
        return [json.loads(x) for x, in db.execute('select payload from entries order by pos')]


def write_csv(name, header, records):
    with (OUT / name).open('w', encoding='utf-8-sig', newline='') as f:
        writer = csv.writer(f, lineterminator='\n')
        writer.writerow(header)
        writer.writerows(records)


def candidates_for(heads, batch, number_id, counts=None, allow_applied=False):
    candidates, lines = [], []
    for head, sense, spelling, number in batch:
        if len(heads[head]) != 1:
            raise ValueError('Missing or ambiguous traditional head: ' + head)
        r = heads[head][0]
        cur_cyr = r.get('pronunciation_extra') or ''
        if (cur_cyr and (not allow_applied or cur_cyr != spelling)) or not r['definition'].startswith(sense):
            raise ValueError('Review changed entry: ' + r['id'])
        if len(head.split()) != len(spelling.split()):
            raise ValueError('Check word boundaries: ' + head)
        for part, word in zip(head.split(), spelling.split()):
            if not any(x.get('pronunciation_extra') == word for x in heads[part]):
                raise ValueError('Recheck component: ' + part)
        url = f'https://mongoltoli.mn/dictionary/detail/{number}'
        if number == 52997:
            url = 'https://mongoltoli.mn/search.php?opt=1&ug_id=52997'
        candidates.append({**{k:r[k] for k in ['id','mongolian','transliteration']}, 'cyrillic':spelling, 'source':url})
        freq = f"{counts[head]} | " if counts else ""
        gloss = r['definition'].split('：')[0]
        lines.append(f"| {freq}{head} | {r['transliteration']} | {gloss} | [{spelling}]({url}) | {r['source_page']} |")
    (OUT/f'cyrillic-{number_id}.json').write_text(json.dumps(candidates, ensure_ascii=False, indent=2)+'\n')
    return lines


def audit():
    OUT.mkdir(exist_ok=True)
    data = rows()
    by_id = {r['id']: r for r in data}
    heads = defaultdict(list)
    issues = []
    missing = []
    for r in data:
        head = unicodedata.normalize('NFC', r['mongolian'])
        heads[head].append(r)
        if not re.search('[А-Яа-яЁёӨөҮү]', r.get('pronunciation_extra', '')):
            missing.append(r)
        text = r.get('resolved_definition', r['definition'])
        if not text.strip() or re.search(r'�|[緀-縿]{2,}|[\x00-\x08\x0b-\x1f]', text):
            issues.append(('suspect_text', r, text))
        if re.match(r'^\s*[⇒→＝]', text):
            issues.append(('redirect_visible', r, text))
    pending = json.loads((ROOT / 'data/reference-audit.json').read_text())['issues']
    resolved, current = resolve_references.audit(resolve_references.load_active_rows())
    if current != pending or resolved != json.loads((ASSETS/'reference-resolutions.json').read_text()):
        raise ValueError('Reference rules and recorded audit have diverged. Review before continuing.')
    for item in pending:
        r = by_id.get(item['id'], item)
        issues.append((item['reason'], r, r.get('resolved_definition', r.get('definition', ''))))
    columns = ['id', 'mongolian', 'transliteration', 'source_page']
    write_csv('definitions.csv', ['reason', *columns, 'original', 'display'],
              ([flag, *(r.get(k, '') for k in columns), r.get('definition', ''), text]
               for flag, r, text in issues))
    duplicates = []
    for group in heads.values():
        if len(group) < 2:
            continue
        forms = Counter(r['transliteration'] for r in group)
        for r in group:
            duplicates.append(['same_form' if forms[r['transliteration']] > 1 else 'same_head',
                               *(r.get(k, '') for k in columns), r['definition'][:85].rstrip()])
    write_csv('homographs.csv', ['reason', *columns, 'definition_excerpt'], duplicates)
    checks = {'cyrillic-additions': ('pronunciation_extra', 'cyrillic'),
              'cyrillic-corrections': ('pronunciation_extra', 'to'),
              'headword-corrections': ('mongolian', 'mongolian'),
              'pronunciation-corrections': ('pronunciation', 'to'),
              'definition-corrections': ('resolved_definition', 'definition'),
              'reference-resolutions': ('resolved_definition', 'resolved_definition')}
    stats = []
    conflicts = []
    for name, (field, key) in checks.items():
        entries = json.loads((ASSETS / (name + '.json')).read_text())
        absent = changed = 0
        for item in entries:
            r = by_id.get(item['id'])
            if not r:
                absent += 1
            elif (r.get(field) != (item.get(key) or item.get('target_definition'))
                  or any(item[k] != r[k] for k in ('mongolian', 'transliteration') if k in item)):
                changed += 1
                conflicts.append([name, item['id'], r['mongolian'], r.get(field, ''), item.get(key, '')])
        stats.append(f'| {name} | {len(entries)} | {absent} | {changed} |')
    write_csv('overlay-differences.csv', ['overlay','id','head','current','proposed'], conflicts)
    corrections = {x['id']:x['definition'] for x in json.loads((ASSETS/'definition-corrections.json').read_text())}
    superseded = sum(name=='reference-resolutions' and corrections.get(key)==value
                     for name,key,_,value,_ in conflicts)
    aliases = dict(json.loads((ASSETS/'optional-n-aliases.json').read_text()))
    missing_refs = {item['id'] for item in resolved if item['id'] not in by_id}
    optional = sum(aliases.get(key) in by_id for key in missing_refs)
    legacy = sum(key in missing_refs and keep in by_id for key,keep in LEGACY_ALIASES)
    counts = Counter()
    for row in data:
        for span in re.findall(r'[ᠠ-ᡂ᠋-᠎ ]+', row['definition']):
            words = span.split()
            counts.update(a+' '+b for a,b in zip(words, words[1:]))
    lines = candidates_for(heads, BATCH, '001', allow_applied=True)
    frequent = candidates_for(heads, FREQUENT, '002', counts, allow_applied=True)
    (OUT/'review-002.md').write_text(f"""# 第二批审校单 · 释义中常见的双词搭配

[候选 JSON](cyrillic-002.json) 已合并至[第 015 批](cyrillic-015.json)正式拼写覆盖层。用原始释义和例句中相邻的两个传统蒙古文单元统计次数，包含词条自己的例句。数值仅衡量本词库的复现频度。按完整传统词头和释义定位，逐词核对现有西里尔拼写，再对照链接中的整词用例。

| 次数 | 传统蒙古文 | 转写 | 义项摘录 | 候选及来源 | 原页段 |
| ---: | --- | --- | --- | --- | --- |
{chr(10).join(frequent)}

请重点抽查“政治”和“兄弟”的引申义能否沿用同一拼写，以及“经济”对应的搭配是否符合本词典的用法。高频数字、日期及存在连写分歧的搭配暂缓。没有按音标推断或用近义词替换。
""")
    summary = Counter(flag for flag, _, _ in issues)
    (OUT / 'README.md').write_text(f"""# 第一批词库审校单 · 待人工抽查

共 {len(data):,} 条，含西里尔字母 {len(data)-len(missing):,} 条。缺项 {len(missing):,} 条，其中按空白切分仅一个单元的有 {sum(len(r['mongolian'].split())==1 for r in missing)} 条。多词词头及带窄不换行空格的后缀均可能被分开。没有用户查词频率记录，本批按日常场景选词。

[两地用法审校 003](definition-senses-003.md)按「梨、苹果」的例子整理了 30 条已有补充记录。[第 007 批审校结果](review-007.md)涉及 41 条已补入的拼写，其中 7 条也补了蒙古国用法。第 009 至 032 批已处理 001–004 审校单、Tier 1A/1B 高频无格双词搭配（累计 1,188 条）与 Tier 2 唯一精确命中无格双词搭配（第 024–027、029–031 批累计 2,076 条）及集中义项审校，共新增 3,428 条西里尔拼写、147 条蒙古国及补充义项与 1 条音标订正（`qoyar`）。

[第 033 批](cyrillic-033.json)补查原表中的 150 条双词记录，补入 100 条拼写，另有 [50 条待核](held-033.json)。

## 西里尔补全候选

[增量 JSON](cyrillic-001.json) 已核验并合并至[第 015 批](cyrillic-015.json)正式覆盖层。按 NFC 传统蒙古文唯一词头、空目标字段、中文义项和分词拼写核对。保留原词序及 Unicode 控制符。点击候选查看《蒙古语大详解词典》的词条或搭配。未用察哈尔音标反推拼写。

| 传统蒙古文 | 原转写 | 原释义 | 候选及来源 | 原页段 |
| --- | --- | --- | --- | --- |
{chr(10).join(lines)}

另见[第二批审校单](review-002.md)，按释义中的复现次数选词。

## 全库筛查

以下 CSV 由 `tools/review_dictionary.py` 在本地生成。批次 JSON 供回归测试和词条核验使用。工作台队列、审校草稿和后续逐批报告留在本地。[已审编号](reviewed-ids.json)供多义词筛查工具跳过历史记录，新一轮审校还会读取本机的工作台记录。

- 释义及参见 `definitions.csv` 收录原审计的 {len(pending)} 条待核 ID，另按显示文本独立标记 {summary['suspect_text']} 条疑似乱码或空值、{summary['redirect_visible']} 条仍以箭头或等号开头的记录。不同规则可命中同一 ID。优先核对 arasun 原页，避免猜改。
- 同形词 `homographs.csv` 有 {sum(len(g)>1 for g in heads.values())} 组相同词头。优先看 same_form 的 {sum(x[0]=='same_form' for x in duplicates)} 行，词头与转写都相同。其余保留作同形异义对照，不能据此合并。
- 覆盖差异 `overlay-differences.csv` 比较应用全部规则后的最终值。已重新运行参见规则，结果与现存清单一致。有 {superseded} 条参见差异的最终值由后续释义更正明确指定。缺失的参见 ID 中，{optional} 条对应隐性 n 合并表，{legacy} 条对应早期单独确认的合并，保留词头均存在。

| 覆盖层 | 输入 | 成品中无该 ID | 存在但值或锚点不同 |
| --- | ---: | ---: | ---: |
{chr(10).join(stats)}

在项目根目录先运行 `python3 tools/build_dictionary_db.py`，再运行 `python3 tools/review_dictionary.py` 生成本报告及清单。
""")
    print(summary, stats)


if __name__ == '__main__':
    audit()
