#!/usr/bin/env python3
"""Zero-token offline miner for Mongolia vs. Inner Mongolia & modern sense gaps.

Cross-references app/src/main/assets/dictionary.db against local open-license indices:
  1. collection/lexicon/public-pairs/toli-glosses.sqlite  (Mongol Toli, 138,615 entries)
  2. collection/lexicon/bilingual-index.sqlite            (mnwiki zh/en/ru + Kaikki Wiktionary)

Outputs ranked candidate lists (JSON + TSV) for fast curation into online workstation
batches, and provides an instant 4-way offline `--lookup` command.
"""
import argparse
import csv
import json
from pathlib import Path
import re
import sqlite3
import unicodedata

ROOT = Path(__file__).resolve().parents[1]
DICT_DB = ROOT / 'app/src/main/assets/dictionary.db'
DEF_CORR = ROOT / 'app/src/main/assets/definition-corrections.json'
QUEUE_JSON = ROOT / 'data/review/workstation-queue.json'
TOLI_DB = ROOT / 'collection/lexicon/public-pairs/toli-glosses.sqlite'
BILINGUAL_DB = ROOT / 'collection/lexicon/bilingual-index.sqlite'
DEFAULT_JSON = ROOT / 'collection/lexicon/sense-gap-candidates.json'
DEFAULT_TSV = ROOT / 'collection/lexicon/sense-gap-candidates.tsv'

CIRCLED_RE = re.compile(r'[①②③④⑤⑥⑦⑧⑨⑩⑪⑫]')
TOLI_NUM_RE = re.compile(r'(?:^|;\s*|\.\s+)(\d+)\.\s+')
ZH_DISAMBIG_RE = re.compile(r'\s*[（(][^()（）]*[)）]\s*$')
CJK_RE = re.compile(r'[\u4e00-\u9fff]+')
POS_TAG_RE = re.compile(r'〔([^〕]+)〕')
ARCHAIC_TAG_RE = re.compile(r'〈(?:旧|书|史|宗|方)〉')

# Lightweight Traditional -> Simplified table for common Wikipedia zh_title terms
TRAD_TO_SIMP = str.maketrans({
    '國': '国', '會': '会', '學': '学', '語': '语', '說': '说', '書': '书',
    '電': '电', '腦': '脑', '網': '网', '絡': '络', '視': '视', '訊': '讯',
    '資': '资', '產': '产', '業': '业', '經': '经', '濟': '济', '島': '岛',
    '嶼': '屿', '噸': '吨', '臟': '脏', '窩': '窝', '頭': '头', '銜': '衔',
    '際': '际', '爾': '尔', '輝': '辉', '亞': '亚', '屬': '属', '類': '类',
    '鳥': '鸟', '獸': '兽', '蟲': '虫', '魚': '鱼', '馬': '马', '驢': '驴',
    '駱': '骆', '駝': '驼', '雞': '鸡', '鴨': '鸭', '鵝': '鹅', '鷹': '鹰',
    '鴿': '鸽', '鶴': '鹤', '鷗': '鸥', '鴉': '鸦', '鵲': '鹊', '鴻': '鸿',
    '龍': '龙', '龜': '龟', '蝦': '虾', '蟹': '蟹', '蠅': '蝇', '蟻': '蚁',
    '蟬': '蝉', '蝶': '蝶', '麥': '麦', '麵': '面', '餅': '饼', '飯': '饭',
    '財': '财', '稅': '税', '費': '费', '銀': '银', '帳': '帐', '賬': '账',
    '證': '证', '執': '执', '護': '护', '醫': '医', '療': '疗', '藥': '药',
    '腫': '肿', '瘤': '瘤', '風': '风', '車': '车', '機': '机', '飛': '飞',
    '鐵': '铁', '路': '路', '站': '站', '港': '港', '場': '场', '館': '馆',
    '院': '院', '區': '区', '縣': '县', '鄉': '乡', '鎮': '镇', '村': '村',
    '長': '长', '員': '员', '師': '师', '家': '家', '術': '术', '藝': '艺',
    '樂': '乐', '劇': '剧', '戲': '戏', '獎': '奖', '盃': '杯', '賽': '赛',
    '運': '运', '動': '动', '體': '体', '育': '育', '試': '试', '驗': '验',
    '課': '课', '題': '题', '數': '数', '計': '计', '算': '算', '表': '表',
    '圖': '图', '畫': '画', '設': '设', '製': '制', '造': '造', '廠': '厂',
    '裝': '装', '備': '备', '器': '器', '鍵': '键', '盤': '盘', '標': '标',
    '點': '点', '線': '线', '鏈': '链', '連': '连', '接': '接', '傳': '传',
    '輸': '输', '發': '发', '布': '布', '報': '报', '導': '导', '聞': '闻',
    '評': '评', '論': '论', '議': '议', '決': '决', '選': '选', '舉': '举',
    '權': '权', '責': '责', '義': '义', '務': '务', '規': '规', '則': '则',
    '條': '条', '約': '约', '訴': '诉', '訟': '讼', '罪': '罪', '罰': '罚',
    '監': '监', '獄': '狱', '警': '警', '軍': '军', '隊': '队', '戰': '战',
    '爭': '争', '黨': '党', '團': '团', '聯': '联', '盟': '盟', '協': '协',
    '處': '处', '廳': '厅', '局': '局', '署': '署', '總': '总', '統': '统',
    '領': '领', '職': '职', '崗': '岗', '薪': '薪', '給': '给', '補': '补',
    '貼': '贴', '險': '险', '貸': '贷', '匯': '汇', '儲': '储', '蓄': '蓄',
    '股': '股', '債': '债', '券': '券', '買': '买', '賣': '卖', '貿': '贸',
    '貨': '货', '幣': '币', '價': '价', '質': '质', '量': '量', '準': '准',
    '營': '营', '銷': '销', '廣': '广', '告': '告', '客': '客', '戶': '户',
    '單': '单', '據': '据', '票': '票', '簽': '签', '訂': '订', '購': '购',
    '租': '租', '賃': '赁', '押': '押', '還': '还', '繳': '缴', '納': '纳',
    '減': '减', '免': '免', '優': '优', '惠': '惠', '農': '农', '種': '种',
    '植': '植', '養': '养', '飼': '饲', '糧': '粮', '穀': '谷', '菜': '菜',
    '飲': '饮', '湯': '汤', '酒': '酒', '茶': '茶', '奶': '奶', '糖': '糖',
    '鹽': '盐', '油': '油', '肉': '肉', '樹': '树', '葉': '叶', '華': '华',
    '實': '实', '氣': '气', '溫': '温', '熱': '热', '濕': '湿', '雲': '云',
    '霧': '雾', '災': '灾', '禍': '祸', '環': '环', '境': '境', '汙': '污',
    '污': '污', '染': '染', '廢': '废', '棄': '弃', '礦': '矿', '煤': '煤',
    '鋼': '钢', '銅': '铜', '黃': '黄', '樓': '楼', '層': '层', '陽': '阳',
    '臺': '台', '門': '门', '窗': '窗', '牆': '墙', '頂': '顶', '廚': '厨',
    '廁': '厕', '燈': '灯', '鎖': '锁', '鑰': '钥', '匙': '匙', '櫃': '柜',
    '桌': '桌', '椅': '椅', '床': '床', '鏡': '镜', '鐘': '钟', '錶': '表',
    '傘': '伞', '袋': '袋', '包': '包', '箱': '箱', '瓶': '瓶', '罐': '罐',
    '盤': '盘', '碗': '碗', '筷': '筷', '刀': '刀', '槍': '枪', '劍': '剑',
    '弓': '弓', '箭': '箭', '衣': '衣', '褲': '裤', '裙': '裙', '襪': '袜',
    '鞋': '鞋', '帽': '帽', '帶': '带', '釦': '扣', '絲': '丝', '綢': '绸',
    '綿': '绵', '針': '针', '織': '织', '縫': '缝', '洗': '洗', '掃': '扫',
    '親': '亲', '爺': '爷', '媽': '妈', '姊': '姐', '孫': '孙', '婦': '妇',
    '嬰': '婴', '兒': '儿', '童': '童', '歲': '岁', '齡': '龄', '婚': '婚',
    '禮': '礼', '節': '节', '慶': '庆', '賀': '贺', '喪': '丧', '葬': '葬',
    '歷': '历', '史': '史', '紀': '纪', '錄': '录', '檔': '档', '案': '案',
    '冊': '册', '頁': '页', '篇': '篇', '章': '章', '詞': '词', '典': '典',
    '彙': '汇', '譯': '译', '寫': '写', '讀': '读', '講': '讲', '談': '谈',
    '問': '问', '答': '答', '聲': '声', '音': '音', '響': '响', '顏': '颜',
    '紅': '红', '綠': '绿', '藍': '蓝', '黑': '黑', '圓': '圆', '寬': '宽',
    '狹': '狭', '淺': '浅', '輕': '轻', '緩': '缓', '急': '急', '難': '难',
    '易': '易', '複': '复', '雜': '杂', '純': '纯', '潔': '洁', '靜': '静',
    '鬧': '闹', '歡': '欢', '憂': '忧', '傷': '伤', '痛': '痛', '癢': '痒',
    '臉': '脸', '眼': '眼', '鼻': '鼻', '嘴': '嘴', '齒': '齿', '舌': '舌',
    '頸': '颈', '肩': '肩', '胸': '胸', '腰': '腰', '腹': '腹', '背': '背',
    '腳': '脚', '腿': '腿', '骨': '骨', '筋': '筋', '脈': '脉', '血': '血',
    '膚': '肤', '髮': '发', '鬚': '须', '淚': '泪', '汗': '汗', '神': '神',
    '腸': '肠', '腎': '肾', '膽': '胆', '肺': '肺', '壓': '压', '瘡': '疮',
    '癬': '癣', '毒': '毒', '疫': '疫', '菌': '菌', '診': '诊', '斷': '断',
    '方': '方', '劑': '剂', '將': '将', '帥': '帅', '衛': '卫', '國': '国',
    '邊': '边', '關': '关', '橋': '桥', '溝': '沟', '濱': '滨', '灣': '湾',
    '灘': '滩', '嶺': '岭', '峽': '峡', '巖': '岩', '礦': '矿', '磚': '砖',
    '瓦': '瓦', '鐵': '铁', '錫': '锡', '鉛': '铅', '鋅': '锌', '鋁': '铝',
    '鎂': '镁', '鈣': '钙', '鈉': '钠', '鉀': '钾', '氫': '氢', '氧': '氧',
    '氮': '氮', '碳': '碳', '硫': '硫', '磷': '磷', '氯': '氯', '碘': '碘',
    '對': '对', '與': '与', '為': '为', '無': '无', '開': '开', '閉': '闭',
    '進': '进', '退': '退', '過': '过', '達': '达', '遠': '远', '近': '近',
    '異': '异', '同': '同', '變': '变', '化': '化', '轉': '转', '換': '换',
    '積': '积', '極': '极', '點': '点', '稱': '称', '號': '号', '碼': '码',
    '類': '类', '別': '别', '級': '级', '階': '阶', '段': '段', '項': '项',
    '種': '种', '樣': '样', '式': '式', '型': '型', '態': '态', '勢': '势',
    '夢': '梦', '祿': '禄', '狀': '状', '煙': '烟', '鷲': '鹫', '陸': '陆',
    '羅': '罗', '獅': '狮', '貓': '猫', '豬': '猪', '猴': '猴', '象': '象',
    '蔥': '葱', '蒜': '蒜', '薑': '姜', '椒': '椒', '棗': '枣', '桃': '桃',
})


def norm_mn(text: str) -> str:
    s = unicodedata.normalize('NFC', (text or '').strip())
    return re.sub(r'\s+', ' ', s).casefold()


def clean_zh_title(title: str) -> str:
    s = ZH_DISAMBIG_RE.sub('', (title or '').strip())
    return s.translate(TRAD_TO_SIMP)


def zh_is_missing(zh_title: str, im_def: str) -> bool:
    """Return True if core Chinese Wikipedia title is genuinely absent from IM definition."""
    core = clean_zh_title(zh_title)
    if not core:
        return False
    # Skip non-CJK, numeric dates/years, overly long encyclopedic titles
    cjk = ''.join(CJK_RE.findall(core))
    if len(cjk) < 1 or len(cjk) > 6 or len(cjk) != len(core):
        return False
    im_simp = (im_def or '').translate(TRAD_TO_SIMP)
    if core in im_simp:
        return False
    # For 2+ char Chinese titles, also check if any 2-char core overlaps strongly
    if len(core) >= 3:
        # e.g. 计算机鼠标 vs 鼠标 -> if suffix/prefix 2-char matches? Wait: keep strict!
        # Only skip if exact core is contained; e.g. 蒙古国省 vs 盟 -> missing!
        pass
    return True


def count_im_senses(defn: str) -> int:
    hits = CIRCLED_RE.findall(defn or '')
    return max(len(hits), 1)


def count_toli_senses(text: str) -> int:
    nums = [int(m) for m in TOLI_NUM_RE.findall(text or '')]
    return max(nums) if nums else 1


def im_cjk_length(defn: str) -> int:
    # Strip Mongolian examples and tags to measure actual Chinese gloss brevity
    s = POS_TAG_RE.sub('', defn or '')
    s = ARCHAIC_TAG_RE.sub('', s)
    return sum(len(m) for m in CJK_RE.findall(s))


def map_im_pos(defn: str) -> set:
    tags = set()
    for grp in POS_TAG_RE.findall(defn or ''):
        for part in re.split(r'[、，,\s]+', grp):
            if part in ('名', '时位'):
                tags.add('noun')
            elif part in ('及', '不及', '动'):
                tags.add('verb')
            elif part in ('形',):
                tags.add('adj')
            elif part in ('副',):
                tags.add('adv')
            elif part in ('量',):
                tags.add('classifier')
            elif part in ('代',):
                tags.add('pron')
    return tags


def is_likely_proper_or_noise_wiki(mn_title: str, zh_title: str, en_title: str) -> bool:
    """Filter out obvious proper-noun/encyclopedia noise (dates, years, person/country/film/taxon names)."""
    if not zh_title:
        return True
    zh_simp = zh_title.translate(TRAD_TO_SIMP)
    # Dates/years/numbers
    if re.search(r'\d', zh_simp) or re.search(r'\d', mn_title):
        return True
    # Person name pattern in Chinese Wikipedia (`·` or `・`)
    if '·' in zh_simp or '・' in zh_simp:
        return True
    # Film, TV, album, novel, game, biography disambiguators
    if any(k in zh_simp for k in ('(电影)', '（电影）', '(歌曲)', '(专辑)', '(小说)', '(游戏)', '(动漫)', '(电视', '(漫画)', '(软件)')):
        return True
    # Taxa / list / category / disambiguation / geographical admin suffixes
    if any(k in zh_simp for k in ('列表', '消歧义', '世纪', '年代', '山脉', '王朝', '帝国', '语言', '语族', '亚科', '亚目', '亚纲', '总科', '自治区')):
        return True
    core = clean_zh_title(zh_title)
    if len(core) >= 2 and core[-1] in ('科', '属', '目', '纲'):
        return True
    if len(core) >= 3 and core[-1] in ('县', '省', '州', '市', '镇', '区', '河', '湖', '山', '岛', '族', '人', '国', '部', '门', '汗'):
        return True
    if en_title and en_title.startswith('List of '):
        return True
    return False


def load_bilingual_maps(bilingual_db: Path):
    wiki_map = {}    # mn_norm -> list of dicts
    kaikki_map = {}  # word_norm -> list of dicts
    if not bilingual_db.exists():
        return wiki_map, kaikki_map
    conn = sqlite3.connect(bilingual_db.resolve().as_uri() + '?mode=ro', uri=True)
    try:
        for mn_norm, mn_title, zh, en, ru, is_redir, target_mn in conn.execute(
            'SELECT mn_norm, mn_title, zh_title, en_title, ru_title, is_redirect, target_mn FROM wiki_links'
        ):
            wiki_map.setdefault(mn_norm, []).append({
                'mn_title': mn_title,
                'zh': zh,
                'en': en,
                'ru': ru,
                'is_redirect': bool(is_redir),
                'target_mn': target_mn,
            })
        for w_norm, word, pos, glosses_j, tags_j, trad_j in conn.execute(
            'SELECT word_norm, word, pos, glosses_json, tags_json, trad_forms_json FROM kaikki_senses'
        ):
            kaikki_map.setdefault(w_norm, []).append({
                'word': word,
                'pos': pos,
                'glosses': json.loads(glosses_j),
                'tags': json.loads(tags_j),
                'trad_forms': json.loads(trad_j),
            })
    finally:
        conn.close()
    return wiki_map, kaikki_map


def load_toli_map(toli_db: Path):
    toli_map = {}
    if not toli_db.exists():
        return toli_map
    conn = sqlite3.connect(toli_db.resolve().as_uri() + '?mode=ro', uri=True)
    try:
        for tid, word, title, text in conn.execute('SELECT id, word, title, text FROM gloss ORDER BY id'):
            w = norm_mn(word)
            toli_map.setdefault(w, []).append({
                'id': tid,
                'title': title,
                'text': text or '',
            })
    finally:
        conn.close()
    return toli_map


def score_entry(
    entry: dict,
    cyr: str,
    toli_rows: list,
    wiki_rows: list,
    kaikki_rows: list,
    sibling_defs_combined: str = '',
    sibling_pos_union: set = None,
    sibling_count: int = 1,
):
    """Score an entry for likelihood of a high-value Mongolia/modern sense gap."""
    im_def = entry.get('resolved_definition') or entry.get('definition') or ''
    raw_def = entry.get('definition') or ''
    if not im_def or '■' in im_def:
        return None

    combined_defs = sibling_defs_combined or im_def
    pos_union = sibling_pos_union if sibling_pos_union is not None else map_im_pos(im_def)

    score = 0
    signals = []
    sources_hit = 0

    im_senses = count_im_senses(im_def)
    im_cjk_len = im_cjk_length(im_def)
    is_archaic_only = bool(ARCHAIC_TAG_RE.search(im_def)) and im_senses == 1

    # 1. Wiki mn <-> zh direct mismatch signal (checked against ALL sibling homonyms!)
    wiki_hits = []
    for wr in wiki_rows:
        if is_likely_proper_or_noise_wiki(wr['mn_title'], wr['zh'], wr['en']):
            continue
        if zh_is_missing(wr['zh'], combined_defs):
            wiki_hits.append(wr)
    seen_zh = set()
    uniq_wiki = []
    for wr in wiki_hits:
        cz = clean_zh_title(wr['zh'])
        if cz not in seen_zh:
            seen_zh.add(cz)
            uniq_wiki.append(wr)

    if uniq_wiki:
        sources_hit += 1
        top_w = uniq_wiki[0]
        score += 35
        signals.append(f"wiki_zh:{clean_zh_title(top_w['zh'])}")
        if len(clean_zh_title(top_w['zh'])) <= 3:
            score += 8
        if not top_w['is_redirect']:
            score += 5

    # 2. Mongol Toli richness & sense-count gap
    toli_best = None
    if toli_rows:
        toli_best = max(toli_rows, key=lambda r: (count_toli_senses(r['text']), len(r['text'])))
        toli_senses = count_toli_senses(toli_best['text'])
        toli_len = len(toli_best['text'])
        toli_has_signal = False
        # When multiple homonyms share cyrillic, compare against total senses across siblings
        total_im_senses = count_im_senses(combined_defs) if sibling_count > 1 else im_senses
        if is_archaic_only and sibling_count == 1 and toli_len >= 120:
            score += 24
            signals.append('archaic_im_vs_modern_toli')
            toli_has_signal = True
        if total_im_senses == 1 and im_cjk_len <= 14 and toli_senses >= 2:
            score += 22
            signals.append(f'toli_senses:{toli_senses}_vs_im:1')
            toli_has_signal = True
        elif toli_senses >= total_im_senses + 2 and toli_len >= 220:
            score += 14
            signals.append(f'toli_senses:{toli_senses}_vs_im:{total_im_senses}')
            toli_has_signal = True
        elif sibling_count == 1 and im_senses == 1 and im_cjk_len <= 10 and toli_len >= 320:
            score += 14
            signals.append('brief_im_vs_rich_toli')
            toli_has_signal = True
        if '[шилжсэн]' in toli_best['text'] and '〈转〉' not in combined_defs:
            score += 8
            signals.append('toli_figurative')
            toli_has_signal = True
        if toli_has_signal:
            sources_hit += 1

    # 3. Kaikki Wiktionary POS / modern sense signal (using POS union across siblings!)
    kaikki_glosses = []
    kaikki_pos = set()
    if kaikki_rows:
        for kr in kaikki_rows:
            if kr['pos']:
                kaikki_pos.add(kr['pos'])
            for g in kr['glosses']:
                if g not in kaikki_glosses:
                    kaikki_glosses.append(g)
        k_has_signal = False
        if pos_union and ('noun' in kaikki_pos) and ('noun' not in pos_union):
            score += 22
            signals.append('kaikki_missing_pos:noun')
            k_has_signal = True
        elif pos_union and ('adj' in kaikki_pos) and ('adj' not in pos_union) and ('verb' in pos_union):
            score += 16
            signals.append('kaikki_missing_pos:adj')
            k_has_signal = True
        if sibling_count == 1 and im_senses == 1 and len(kaikki_glosses) >= 3:
            score += 14
            signals.append(f'kaikki_glosses:{len(kaikki_glosses)}')
            k_has_signal = True
        elif sibling_count == 1 and len(kaikki_glosses) >= 2 and im_cjk_len <= 12:
            score += 10
            signals.append(f'kaikki_multi:{len(kaikki_glosses)}')
            k_has_signal = True
        if k_has_signal:
            sources_hit += 1

    if score <= 0:
        return None

    # 4. Multi-source triangulation bonus & single-word priority
    if sources_hit >= 2:
        score += 15 * (sources_hit - 1)
        signals.append(f'triangulated:{sources_hit}')

    word_count = len(cyr.split())
    if word_count == 1:
        score += 6
    if is_archaic_only and sibling_count == 1:
        score += 8

    tier = 'T1' if score >= 55 else ('T2' if score >= 35 else 'T3')

    return {
        'score': score,
        'tier': tier,
        'sources_hit': sources_hit,
        'signals': signals,
        'id': entry['id'],
        'cyrillic': cyr,
        'word_count': word_count,
        'homonym_count': sibling_count,
        'mongolian': entry.get('mongolian', ''),
        'transliteration': entry.get('transliteration', ''),
        'page': entry.get('source_page') or '',
        'im_senses': im_senses,
        'im_def': im_def,
        'raw_def': raw_def,
        'wiki': [
            {'mn': w['mn_title'], 'zh': w['zh'], 'en': w['en'], 'ru': w['ru'], 'redir': w['is_redirect']}
            for w in uniq_wiki[:3]
        ],
        'kaikki_pos': sorted(kaikki_pos),
        'kaikki_glosses': kaikki_glosses[:6],
        'toli_id': toli_best['id'] if toli_best else None,
        'toli_title': toli_best['title'] if toli_best else '',
        'toli_senses': count_toli_senses(toli_best['text']) if toli_best else 0,
        'toli_excerpt': (toli_best['text'][:240].replace('\n', ' ')) if toli_best else '',
    }


def mine_candidates(
    dict_db: Path = DICT_DB,
    def_corr: Path = DEF_CORR,
    queue_json: Path = QUEUE_JSON,
    toli_db: Path = TOLI_DB,
    bilingual_db: Path = BILINGUAL_DB,
    include_queued: bool = False,
    single_only: bool = False,
    phrases_only: bool = False,
    wiki_zh_only: bool = False,
    min_score: int = 35,
):
    excluded_ids = set()
    if def_corr.exists():
        excluded_ids.update(r['id'] for r in json.loads(def_corr.read_text(encoding='utf-8')))
    if not include_queued and queue_json.exists():
        excluded_ids.update(r['id'] for r in json.loads(queue_json.read_text(encoding='utf-8')))

    wiki_map, kaikki_map = load_bilingual_maps(bilingual_db)
    toli_map = load_toli_map(toli_db)

    conn = sqlite3.connect(dict_db.resolve().as_uri() + '?mode=ro', uri=True)
    entries = []
    cyr_siblings = {}   # cn -> list of (def_text, pos_set)
    try:
        for eid, payload in conn.execute('SELECT id, payload FROM entries'):
            e = json.loads(payload)
            cyr_raw = (e.get('pronunciation_extra') or '').strip()
            if not cyr_raw:
                continue
            cyr = cyr_raw.splitlines()[0].strip()
            cn = norm_mn(cyr)
            if not cn:
                continue
            dtext = e.get('resolved_definition') or e.get('definition') or ''
            cyr_siblings.setdefault(cn, []).append((dtext, map_im_pos(dtext)))
            entries.append((e, cyr, cn))
    finally:
        conn.close()

    # Deduplicate by cyrillic norm when choosing representative for multi-homonym headwords
    results = []
    seen_cn = set()
    # Sort so primary /1 or richer non-redirect headwords are evaluated first per cyrillic
    entries.sort(key=lambda item: (
        item[2],
        1 if '→' in item[0].get('definition', '') else 0,
        1 if '/2' in item[0].get('transliteration', '') or '/3' in item[0].get('transliteration', '') else 0,
        -len(item[0].get('resolved_definition') or item[0].get('definition', '')),
    ))
    for e, cyr, cn in entries:
        if e['id'] in excluded_ids:
            continue
        if '\u202f' in e.get('mongolian', '') or '-' in e.get('transliteration', ''):
            continue
        wc = len(cyr.split())
        if single_only and wc != 1:
            continue
        if phrases_only and wc < 2:
            continue
        if e.get('definition', '').startswith('〔拟〕') or e.get('definition', '').startswith('〔感〕'):
            continue

        sibs = cyr_siblings.get(cn, [])
        sib_defs = ' '.join(x[0] for x in sibs)
        sib_pos = set().union(*(x[1] for x in sibs)) if sibs else set()
        sib_cnt = len(sibs)

        scored = score_entry(
            e, cyr, toli_map.get(cn, []), wiki_map.get(cn, []), kaikki_map.get(cn, []),
            sibling_defs_combined=sib_defs,
            sibling_pos_union=sib_pos,
            sibling_count=sib_cnt,
        )
        if not scored:
            continue
        if sib_cnt > 1:
            if cn in seen_cn:
                continue
            scored['score'] -= 6
        seen_cn.add(cn)

        if wiki_zh_only and not scored['wiki']:
            continue
        if scored['score'] < min_score:
            continue
        results.append(scored)

    results.sort(key=lambda r: (-r['score'], -r['sources_hit'], r['word_count'], r['cyrillic']))
    return results


def lookup_word(query: str, dict_db=DICT_DB, toli_db=TOLI_DB, bilingual_db=BILINGUAL_DB):
    q = norm_mn(query)
    out = {'query': query, 'dictionary': [], 'wiki': [], 'kaikki': [], 'toli': []}

    conn = sqlite3.connect(dict_db.resolve().as_uri() + '?mode=ro', uri=True)
    try:
        rows = conn.execute(
            '''SELECT DISTINCT e.payload FROM search_values s
               JOIN entries e ON e.pos = s.pos
               WHERE s.c = ? OR s.n = ? LIMIT 10''',
            (q, query.strip()),
        ).fetchall()
        for (p,) in rows:
            d = json.loads(p)
            out['dictionary'].append({
                'id': d['id'],
                'mongolian': d.get('mongolian', ''),
                'transliteration': d.get('transliteration', ''),
                'cyrillic': d.get('pronunciation_extra', ''),
                'page': d.get('source_page', ''),
                'definition': d.get('resolved_definition') or d.get('definition', ''),
            })
    finally:
        conn.close()

    if bilingual_db.exists():
        bconn = sqlite3.connect(bilingual_db.resolve().as_uri() + '?mode=ro', uri=True)
        try:
            for mn_title, zh, en, ru, is_redir, target_mn in bconn.execute(
                'SELECT mn_title, zh_title, en_title, ru_title, is_redirect, target_mn FROM wiki_links WHERE mn_norm = ? LIMIT 8',
                (q,),
            ):
                out['wiki'].append({'mn': mn_title, 'zh': zh, 'en': en, 'ru': ru, 'redir': bool(is_redir), 'target': target_mn})
            for word, pos, gl, tg, tr in bconn.execute(
                'SELECT word, pos, glosses_json, tags_json, trad_forms_json FROM kaikki_senses WHERE word_norm = ? LIMIT 8',
                (q,),
            ):
                out['kaikki'].append({'word': word, 'pos': pos, 'glosses': json.loads(gl), 'tags': json.loads(tg), 'trad': json.loads(tr)})
        finally:
            bconn.close()

    if toli_db.exists():
        tconn = sqlite3.connect(toli_db.resolve().as_uri() + '?mode=ro', uri=True)
        try:
            for tid, title, text in tconn.execute(
                'SELECT id, title, substr(text, 1, 400) FROM gloss WHERE word = ? ORDER BY id LIMIT 6',
                (q,),
            ):
                out['toli'].append({'id': tid, 'title': title, 'excerpt': (text or '').replace('\n', ' ')})
        finally:
            tconn.close()

    return out


def main():
    ap = argparse.ArgumentParser(description='Zero-token offline miner for Mongolia/modern sense gaps.')
    ap.add_argument('--lookup', help='Instant 4-way offline lookup for a Mongolian word/phrase')
    ap.add_argument('--out', type=Path, default=DEFAULT_JSON)
    ap.add_argument('--tsv', type=Path, default=DEFAULT_TSV)
    ap.add_argument('--top', type=int, default=500, help='Max candidates to write to JSON/TSV')
    ap.add_argument('--show', type=int, default=30, help='Number of top candidates to print')
    ap.add_argument('--min-score', type=int, default=35)
    ap.add_argument('--single-only', action='store_true')
    ap.add_argument('--phrases-only', action='store_true')
    ap.add_argument('--wiki-zh-only', action='store_true')
    ap.add_argument('--include-queued', action='store_true')
    args = ap.parse_args()

    if args.lookup:
        print(json.dumps(lookup_word(args.lookup), ensure_ascii=False, indent=2))
        return

    results = mine_candidates(
        include_queued=args.include_queued,
        single_only=args.single_only,
        phrases_only=args.phrases_only,
        wiki_zh_only=args.wiki_zh_only,
        min_score=args.min_score,
    )
    trimmed = results[:args.top]

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(trimmed, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

    with args.tsv.open('w', encoding='utf-8', newline='') as fh:
        w = csv.writer(fh, delimiter='\t')
        w.writerow(['rank', 'tier', 'score', 'sources', 'cyrillic', 'transliteration', 'id', 'wiki_zh', 'wiki_en', 'kaikki_glosses', 'im_def', 'toli_id', 'signals'])
        for idx, r in enumerate(trimmed, 1):
            w.writerow([
                idx, r['tier'], r['score'], r['sources_hit'], r['cyrillic'], r['transliteration'], r['id'],
                ' / '.join(x['zh'] for x in r['wiki']),
                ' / '.join(x['en'] for x in r['wiki'] if x['en']),
                ' | '.join(r['kaikki_glosses'][:3]),
                r['im_def'].replace('\n', ' '),
                r['toli_id'] or '',
                ','.join(r['signals']),
            ])

    t1 = sum(1 for r in results if r['tier'] == 'T1')
    t2 = sum(1 for r in results if r['tier'] == 'T2')
    t3 = sum(1 for r in results if r['tier'] == 'T3')
    wzh = sum(1 for r in results if r['wiki'])
    print(f'Mined {len(results)} candidates (min_score={args.min_score}): T1={t1}, T2={t2}, T3={t3}, with_wiki_zh={wzh}')
    print(f'Saved top {len(trimmed)} -> {args.out} & {args.tsv}')
    for idx, r in enumerate(trimmed[:args.show], 1):
        zh = '/'.join(x['zh'] for x in r['wiki']) if r['wiki'] else '-'
        kg = '; '.join(r['kaikki_glosses'][:2]) if r['kaikki_glosses'] else '-'
        print(f"{idx:3d}. [{r['tier']} {r['score']:3d} s={r['sources_hit']}] {r['cyrillic']} ({r['transliteration']}) | zh:{zh} | en:{kg[:40]} | IM:{r['im_def'][:45]}")


if __name__ == '__main__':
    main()
