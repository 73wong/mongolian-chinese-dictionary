#!/usr/bin/env python3
"""Build a reproducible, indexed runtime dictionary from the audited source assets."""
import argparse
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo
import json, sqlite3, unicodedata, hashlib, re
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'app/src/main/assets'
from check_asset_limits import preflight_summary
SOURCES=['dictionary.json','supplemental-entries.json','headword-corrections.json','pronunciation-corrections.json','cyrillic-additions.json','cyrillic-corrections.json','reference-resolutions.json','definition-corrections.json','optional-n-forms.json']
LEGACY_ALIASES = [('entry-1b99bb94-7b3d-526b-81b2-9657f0014505','entry-7a0b1cc0-12ee-5b61-a9c7-da654c9c8eee'),('entry-34f37f2a-a4d8-5577-bdf5-79dd1684271c','entry-f655db43-3670-55ae-b3f6-3307a1a9dee7'),('entry-e39f1ec0-3c3a-5489-a60b-daf9597936eb','entry-822c4bce-32e8-50c8-93b5-800c3d0bb1db')]
def read(name): return json.loads((ASSETS/name).read_text())
_STRIP_CHARS = ''.join(map(chr, range(33)))
_HYPHEN_TRANS = str.maketrans({chr(c): '-' for c in (*range(0x2010, 0x2016), 0x2212, 0xFF0D)})
_MONGOL_CTRL_TRANS = str.maketrans('', '', '\u180b\u180c\u180d\u180f\u200c\u200d')
_FUZZY_TRANS = str.maketrans({'u': 'o', 'U': 'O', 'd': 't', 'g': 'k'})
_WITH_N_RE = re.compile('[ᠠ-ᡂ][᠋-᠍ᠠ-ᡂ]*᠎?[ᠠ-ᠦ]')
_SENSE_RE = re.compile(r'[①-⑳]|〔[^〕]+〕')
_TAG_PAREN_RE = re.compile(r'〈[^〉]+〉|\([^)]*\)')
_GLOSS_SPLIT_RE = re.compile(r'[：。；（]')
_REF_MARK_RE = re.compile(r'[⇒→＝]')
_HOMOGRAPH_SUFFIX_RE = re.compile(r'\s*/\d+$')
_DISPLAY_MARKER_TRANS = str.maketrans({'D': 'd', 'T': 't', 'K': 'k', 'C': 'c', "'": '', '`': '', '*': ''})
_CYR_PAREN_RE = re.compile(r'^([^()]+?)\(([^()]+)\)$')
_MONGOL_SPAN_RE = re.compile(r'[\u1820-\u18AA\u180B-\u180F\u180E\u202F\u200C\u200D ]+')
_MONGOL_MAP = {
    '\u1820': 'a', '\u1821': 'e', '\u1822': 'i',
    '\u1823': 'o', '\u1824': 'u', '\u1825': 'O', '\u1826': 'U', '\u1827': 'E',
    '\u1828': 'n', '\u1829': 'ng', '\u182a': 'b', '\u182b': 'p',
    '\u182e': 'm', '\u182f': 'l', '\u1830': 's', '\u1831': 'S',
    '\u1832': 't', '\u1833': 'd', '\u1834': 'c', '\u1835': 'j',
    '\u1836': 'y', '\u1837': 'r', '\u1838': 'w',
    '\u1839': 'f', '\u183a': 'K', '\u183b': 'C', '\u183c': 'c', '\u183d': 'z',
    '\u183e': 'H', '\u183f': 'R', '\u1840': 'lh', '\u1841': 'zh', '\u1842': 'ch',
}
def prepare(s):
    stripped = s.translate(_HYPHEN_TRANS).translate(_MONGOL_CTRL_TRANS).strip(_STRIP_CHARS)
    return stripped if stripped.isascii() else unicodedata.normalize('NFC', stripped)
def fuzzy(s): return s.translate(_FUZZY_TRANS)
def _mon_word_to_latin(word):
    has_masc = any(c in '\u1820\u1823\u1824' for c in word)
    has_fem = any(c in '\u1821\u1825\u1826' for c in word)
    front = has_fem and not has_masc
    out = []
    for c in word:
        if c == '\u182c':
            out.append('k' if front else 'q')
        elif c == '\u182d':
            out.append('g' if front else 'G')
        else:
            mapped = _MONGOL_MAP.get(c)
            if mapped:
                out.append(mapped)
    return ''.join(out)
def example_translit_variants(text):
    if not text:
        return []
    forms = []
    for span in _MONGOL_SPAN_RE.findall(text):
        if not any('\u1820' <= c <= '\u18AA' for c in span):
            continue
        parts = re.split(r'([ \u202f]+)', span.strip())
        dash_parts, space_parts = [], []
        for part in parts:
            if not part:
                continue
            if '\u202f' in part:
                dash_parts.append('-')
                space_parts.append(' ')
            elif ' ' in part:
                dash_parts.append(' ')
                space_parts.append(' ')
            else:
                tr = _mon_word_to_latin(part)
                dash_parts.append(tr)
                space_parts.append(tr)
        s_dash = ''.join(dash_parts).strip()
        s_space = ''.join(space_parts).strip()
        if s_dash:
            forms.append(s_dash)
        if s_space and s_space != s_dash:
            forms.append(s_space)
    return list(dict.fromkeys(forms))
OPTIONAL_N = '(᠊ᠨ)'

def with_n(row, overrides):
    """Mirror OptionalNForms.apply. A transliteration alone is not a spelling rule."""
    head = row.get('mongolian', '')
    base = head.removesuffix(OPTIONAL_N)
    if base == head and not ('(n)' in row.get('transliteration', '') and
                             row.get('definition') == '⇒ ' + head + OPTIONAL_N):
        return ''
    if base in overrides:
        return overrides[base]
    if not _WITH_N_RE.fullmatch(base):
        return ''
    return base.replace('᠎', '') + 'ᠨ'

def search_variants(value,field,display='',nasal=''):
    if field == 1:
        if nasal:
            return list(dict.fromkeys((value, value.removesuffix(OPTIONAL_N), nasal)))
        if ' / ' in value:
            return list(dict.fromkeys([value] + [p.strip() for p in value.split(' / ') if p.strip()]))
        return [value]
    # Mirror SearchRules.fieldVariants. Index effective definition (drop overridden stale definition
    # when !redirect), plus a space-normalized copy for example phrases containing NNBSP.
    if field==4:
        is_redir = bool(_REF_MARK_RE.search(value))
        has_mn_sense = '〈蒙古国〉' in display
        if display and (has_mn_sense or (not is_redir and prepare(display) != value)):
            eff = prepare(display)
            forms = dict.fromkeys((value, eff) if has_mn_sense else (eff,))
            if '\u202f' in eff:
                forms[eff.replace('\u202f', ' ')] = None
            for sense in _SENSE_RE.split(eff):
                gloss = _GLOSS_SPLIT_RE.split(_TAG_PAREN_RE.sub('', sense), 1)[0]
                for term in gloss.split('，'):
                    if term.strip():
                        forms[term.strip()] = None
            return list(forms)
        if '\u202f' in value:
            return [value, value.replace('\u202f', ' ')]
        return [value]
    if field==3:
        forms=[]
        for line in value.split('\n'):
            forms.append(line)
            m = _CYR_PAREN_RE.match(line.strip())
            if m:
                before, inner = m.group(1), m.group(2).strip()
                spaced = bool(before) and before[-1].isspace()
                stem = before.strip()
                if stem:
                    forms.append(stem)
                if inner:
                    forms.append(inner if (spaced or len(inner) >= 3) else (stem + inner))
        return list(dict.fromkeys(forms))
    if field!=2:return [value]
    forms=[]
    for raw_form in value.split(' / '):
        split_tilde = raw_form.split('～') if '～' in raw_form else (raw_form,)
        parts = [raw_form, *(p for p in split_tilde if p)] if len(split_tilde) > 1 else [raw_form]
        for form in parts:
            base=_HOMOGRAPH_SUFFIX_RE.sub('',form)
            candidates=(form,) if base==form else (form,base)
            for cand in candidates:
                for item in (cand,cand[1:]) if cand.startswith('-') and len(cand)>1 else (cand,):
                    forms.append(item)
                    if item.endswith('(n)') and len(item)>3:
                        expanded = [item, item[:-3], item[:-3]+'n']
                    else:
                        expanded = [item]
                    for exp in expanded:
                        forms.append(exp)
                        clean = exp.translate(_DISPLAY_MARKER_TRANS)
                        if clean and clean != exp:
                            forms.append(clean)
                        if '_' in exp:
                            forms.append(exp.replace('_', ''))
                        if '_' in clean and clean != exp:
                            forms.append(clean.replace('_', ''))
    return list(dict.fromkeys(forms))


def merged_base():
    """Fold reviewed spellings and supplements before resolving alias chains."""
    rows=read('dictionary.json'); ids={r['id'] for r in rows}; heads={(r.get('mongolian'),r.get('transliteration')) for r in rows}
    for r in read('supplemental-entries.json'):
        head=(r.get('mongolian'),r.get('transliteration'))
        if r['id'] not in ids and head not in heads: rows.append(r);ids.add(r['id']);heads.add(head)
    byid={r['id']:r for r in rows}
    for c in read('pronunciation-corrections.json'):
        r=byid.get(c['id'])
        if r and r.get('transliteration')==c['transliteration'] and (r.get('pronunciation') or '')==c['from']:r['pronunciation']=c['to']
    prior={}
    for c in read('headword-corrections.json'):
        r=byid.get(c['id'])
        if r and r.get('mongolian')==c['original_mongolian'] and r.get('transliteration')==c['original_transliteration']:
            r.update(mongolian=c['mongolian'],transliteration=c['transliteration'])
        if r and r.get('mongolian')==c['mongolian'] and r.get('transliteration')==c['transliteration']:
            prior[c['id']]=c['original_transliteration']
            if c.get('transliteration_aliases'):
                r['transliteration_aliases']=c['transliteration_aliases']
            else:
                r.pop('transliteration_aliases',None)
    for c in read('cyrillic-additions.json'):
        r=byid.get(c['id'])
        if r and c['transliteration'] in (r.get('transliteration'), prior.get(c['id'])) and not (r.get('pronunciation_extra') or '').strip():
            r['pronunciation_extra']=c['cyrillic']
    for c in read('cyrillic-corrections.json'):
        r=byid.get(c['id'])
        if r and c['transliteration'] in (r.get('transliteration'), prior.get(c['id'])) and r.get('pronunciation_extra')==c['from']:
            r['pronunciation_extra']=c['to']
    for row in rows:
        for key in ('audio_urls', 'references', 'saved_page', 'audio_source'):
            row.pop(key, None)
    return rows, byid, prior


def build():
    _, preflight_errors, preflight_lines = preflight_summary(ASSETS, verify_java=False, show_all=False)
    if preflight_errors:
        raise ValueError('; '.join(preflight_errors))
    for line in preflight_lines:
        if '[CRITICAL]' in line or '[WARN]' in line:
            print('Preflight:', line)
    rows, byid, prior = merged_base()
    for r in rows:
        r.pop('resolved_definition',None);r.pop('resolved_pronunciation',None);r.pop('resolved_audio_file',None)
        r.pop('definition_reference',None);r.pop('definition_reference_id',None);r.pop('definition_reference_note',None)
    for c in read('reference-resolutions.json'):
        r,t=byid.get(c['id']),byid.get(c['target_id'])
        if r and t and r.get('definition')==c['original'] and t.get('definition')==c['target_definition'] and all(byid.get(k,{}).get('definition')==d for k,d in zip(c['chain'],c['chain_definitions'])):
            r['resolved_definition']=c.get('resolved_definition') or t['definition']
            if (r.get('definition') or '').strip().startswith('⇒') and t.get('transliteration') in (r.get('transliteration'), prior.get(r['id'])):
                if not (r.get('pronunciation') or '').strip() and (t.get('pronunciation') or '').strip():
                    r['resolved_pronunciation']=t['pronunciation']
                if not (r.get('audio_file') or '').strip() and (t.get('audio_file') or '').strip():
                    r['resolved_audio_file']=t['audio_file']
    for c in read('definition-corrections.json'):
        r=byid.get(c['id'])
        if r and c['transliteration'] in (r.get('transliteration'), prior.get(c['id'])) and r.get('definition')==c['original']:
            r['resolved_definition']=c['definition']
    for old,keep in LEGACY_ALIASES:
        if keep in byid:rows=[r for r in rows if r['id']!=old]
    optional_pairs=read('optional-n-aliases.json')
    removed={old for old,keep in optional_pairs if keep in byid}
    rows=[r for r in rows if r['id'] not in removed]
    target=ASSETS/'dictionary.db';temp=target.with_suffix('.db.tmp');temp.unlink(missing_ok=True)
    db=sqlite3.connect(temp)
    db.execute('PRAGMA synchronous=OFF')
    db.executescript('CREATE TABLE entries(pos INTEGER PRIMARY KEY,id TEXT UNIQUE NOT NULL,payload TEXT NOT NULL);CREATE TABLE search_values(pos INTEGER,field INTEGER,n TEXT,c TEXT,f TEXT,fc TEXT);')
    overrides = read('optional-n-forms.json')
    dumps = json.dumps
    for pos,r in enumerate(rows):
        r.pop('with_n', None)
        nasal = with_n(r, overrides)
        if nasal:
            r['with_n'] = nasal
        db.execute('INSERT INTO entries VALUES(?,?,?)',(pos,r['id'],dumps(r,ensure_ascii=False,separators=(',',':'))))
        resolved_disp = r.get('resolved_definition','')
        nasal_key = prepare(nasal) if nasal else ''
        for field,name in ((1,'mongolian'),(2,'transliteration'),(3,'pronunciation_extra'),(4,'definition')):
            v=prepare(r.get(name,''))
            if field==2 and r.get('transliteration_aliases'):
                v+=' / '+prepare(r['transliteration_aliases'])
            for n in search_variants(v,field,resolved_disp,nasal_key):
                c=n.lower();db.execute('INSERT INTO search_values VALUES(?,?,?,?,?,?)',(pos,field,n,c,fuzzy(n) if field==2 else None,fuzzy(c) if field==2 else None))
        eff_def = prepare(resolved_disp) if (resolved_disp and ('〈蒙古国〉' in resolved_disp or not _REF_MARK_RE.search(r.get('definition','')))) else prepare(r.get('definition',''))
        for n in example_translit_variants(eff_def):
            c=n.lower();db.execute('INSERT INTO search_values VALUES(?,?,?,?,?,?)',(pos,5,n,c,fuzzy(n),fuzzy(c)))
    for col in ['n','c','f','fc']:db.execute(f'CREATE INDEX search_{col} ON search_values({col},field,pos)' + (' WHERE field IN (2, 5)' if col in ['f','fc'] else ''))
    db.commit();db.close();temp.replace(target)
    digest=hashlib.sha256(target.read_bytes()).hexdigest();(ASSETS/'dictionary-db-version.txt').write_text(digest+'\n')
    print(f'Built {len(rows)} entries, {target.stat().st_size} bytes, sha256 {digest}')


def export_base(output, manifest):
    """Package an intermediate snapshot, never a flattened runtime export."""
    from restore_data import digest
    if digest(ASSETS / "dictionary.json") != manifest["source_dictionary_sha256"]:
        raise ValueError("Export requires the original lab source, not a merged snapshot")
    rows, _, _ = merged_base()
    data = json.dumps(rows, ensure_ascii=False, separators=(',', ':')).encode('utf-8')
    info = ZipInfo('dictionary.json')
    info.create_system = 3
    info.external_attr = 0o100644 << 16
    output.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(output, 'x') as archive:
        archive.writestr(info, data, compress_type=ZIP_DEFLATED, compresslevel=9)
    print(json.dumps(dict(archive=output.name, archive_bytes=output.stat().st_size,
                          archive_sha256=digest(output), entries=len(rows),
                          dictionary_sha256=hashlib.sha256(data).hexdigest(),
                          audio_entries=sum(bool(r.get('audio_file')) for r in rows),
                          merged_inputs={name: digest(ASSETS / name)
                                         for name in manifest['merged_inputs']}), indent=2))


if __name__ == '__main__':
    from restore_data import verify_input
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--export-base', type=Path, help="Write a new text-only base ZIP")
    args = parser.parse_args()
    manifest = json.loads((ROOT / 'data/manifest.json').read_bytes())
    verify_input(ASSETS, manifest)
    if args.export_base:
        export_base(args.export_base, manifest)
    else:
        build()
