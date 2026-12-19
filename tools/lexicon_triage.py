"""Evidence helpers for audit_lexicon TSVs. Read-only, no approval side effects."""
import re

# Only applied to Chinese search clues, never to dictionary text.
VARIANTS = str.maketrans({
    a:b for a,b in '慾欲 陰阴 謀谋 遺遗 紙纸 貧贫 窮穷 揚扬 現现 說说 話话 檳槟 藥药 獵猎 頻频 曉晓 東东 歐欧 當当 衝冲 鋒锋 細细 遊游 憂忧 慮虑 囑嘱 鯊鲨 雙双 鹽盐 傳传 間间 響响 蘋苹 針针 樹树 創创 槳桨 識识 線线 報报 膠胶 麥麦 啟启 駐驻 記记 築筑 喬乔 螢萤 鱘鲟 燒烧 壺壶 貨货'.split()
})


def title_in_definition(title, definition):
    """An already-present title, including a contiguous optional ending."""
    text = re.sub(r'[（(]([一-鿿]{1,2})[）)]', r'\1', definition)
    return title.translate(VARIANTS) in text


def referenced_numbering(text, lookup):
    """Return matching target(s) only if the entire numbered extract is present."""
    match = re.search(r'（同 ([^）]+)）([②-⑳].+)$', text)
    if not match:
        return []
    excerpt = match[2].rstrip('。')
    if len(excerpt) < 4:
        return []
    return [key for key, meaning in lookup(match[1])
            if re.search(re.escape(excerpt) + r'(?=。?$|\s+[①-⑳])', meaning)]


def gloss_parts(text):
    text = re.sub(r'<[^>]*>|style="[^"]*">|[\u200c-\u200f]', '', text or '')
    text = ' '.join(text.split())
    return [s for s in re.split(r'(?:^|[.;] +)\d+\. ', text) if s]


def noun_label(part):
    return bool(re.fullmatch(r'[А-ЯЁӨҮа-яёөү-]+ үйлийн (?:үр дүнг заасан )?нэр[.]?',
                             re.split(r'[:;]| - ', part)[0].strip()))


def count_signal(text, parts):
    """Split POS blocks and separate grammar labels. Counts alone never certify meaning."""
    blocks = [x for x in re.split('〔[^〕]+〕', text) if x.strip()]
    local = sum(max(1,len(re.findall('[①-⑳]', x))) for x in blocks)
    grammatical = sum(map(noun_label, parts))
    return local, len(parts), grammatical


def synonym_clues(text, parts, lookup):
    """Exact Cyrillic synonym -> unique other entry -> whole Chinese gloss match.

    This is supporting evidence only. Avoid substrings, ambiguous synonyms
    and circular links through this very headword.
    """
    def terms(t):
        return set(re.findall('[一-鿿]{2,}', re.sub('〔[^〕]*〕|〈[^〉]*〉', '', t)))
    current = terms(text)
    evidence = []
    for n,part in enumerate(parts,1):
        lead = re.split(r'[:;]| - ', part)[0]
        words = re.sub(r'\[[^\]]+\]', '', lead).rstrip('.').lower().split(',')
        for w in words:
            w = w.strip()
            if not re.fullmatch('[а-яёөү]{2,}',w):
                continue
            other = lookup(w)
            if len(other)!=1:
                continue
            common = sorted(current & terms(other[0]))
            if common:
                evidence.append(f'{n} / {w} / {"、".join(common)}')
                break
    return evidence
