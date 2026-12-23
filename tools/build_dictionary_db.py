#!/usr/bin/env python3
"""Build a reproducible, indexed runtime dictionary from the audited source assets."""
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
def prepare(s):
    stripped = s.translate(_HYPHEN_TRANS).translate(_MONGOL_CTRL_TRANS).strip(_STRIP_CHARS)
    return stripped if stripped.isascii() else unicodedata.normalize('NFC', stripped)
def fuzzy(s): return s.translate(_FUZZY_TRANS)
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
    if field == 1 and nasal:
        return list(dict.fromkeys((value, value.removesuffix(OPTIONAL_N), nasal)))
    # Mirror SearchRules.fieldVariants. Keep the source searchable and exclude examples
    # and usage notes from the short Chinese terms used for exact/prefix matches.
    if field==4 and display and ('〈蒙古国〉' in display or (not _REF_MARK_RE.search(value) and prepare(display)!=value)):
        display=prepare(display)
        forms=dict.fromkeys((value,display))
        for sense in _SENSE_RE.split(display):
            gloss=_GLOSS_SPLIT_RE.split(_TAG_PAREN_RE.sub('',sense),1)[0]
            for term in gloss.split('，'):
                if term.strip():forms[term.strip()]=None
        return list(forms)
    if field==3:return value.split('\n')
    if field!=2:return [value]
    forms=[]
    for form in value.split(' / '):
        for item in (form,form[1:]) if form.startswith('-') and len(form)>1 else (form,):
            forms.append(item)
            if item.endswith('(n)') and len(item)>3:forms.extend([item[:-3],item[:-3]+'n'])
    return list(dict.fromkeys(forms))
def build():
    _, preflight_errors, preflight_lines = preflight_summary(ASSETS, verify_java=False, show_all=False)
    if preflight_errors:
        raise ValueError('; '.join(preflight_errors))
    for line in preflight_lines:
        if '[CRITICAL]' in line or '[WARN]' in line:
            print('Preflight:', line)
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
        for dead_key in ('audio_urls', 'references', 'saved_page', 'audio_source'):
            r.pop(dead_key, None)
        db.execute('INSERT INTO entries VALUES(?,?,?)',(pos,r['id'],dumps(r,ensure_ascii=False,separators=(',',':'))))
        resolved_disp = r.get('resolved_definition','')
        nasal_key = prepare(nasal) if nasal else ''
        for field,name in ((1,'mongolian'),(2,'transliteration'),(3,'pronunciation_extra'),(4,'definition')):
            v=prepare(r.get(name,''))
            if field==2 and r.get('transliteration_aliases'):
                v+=' / '+prepare(r['transliteration_aliases'])
            for n in search_variants(v,field,resolved_disp,nasal_key):
                c=n.lower();db.execute('INSERT INTO search_values VALUES(?,?,?,?,?,?)',(pos,field,n,c,fuzzy(n) if field==2 else None,fuzzy(c) if field==2 else None))
    for col in ['n','c','f','fc']:db.execute(f'CREATE INDEX search_{col} ON search_values({col},field,pos)' + (' WHERE field=2' if col in ['f','fc'] else ''))
    db.commit();db.close();temp.replace(target)
    digest=hashlib.sha256(target.read_bytes()).hexdigest();(ASSETS/'dictionary-db-version.txt').write_text(digest+'\n')
    print(f'Built {len(rows)} entries, {target.stat().st_size} bytes, sha256 {digest}')
if __name__=='__main__':build()
