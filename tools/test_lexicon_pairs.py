import csv
import json
from pathlib import Path
import tempfile
import unittest

import audit_pairs as audit
from lexicon_index import national_forms, REVIEW


class PairTests(unittest.TestCase):
    def test_only_head_section(self):
        raw = """=== Үндэсний бичиг ===
:{{MongolUnicode|ᠠᠵᠠ ᠦᠭᠡᠢ <br>}}
:{{MongolUnicode|ᠠ<br>ᠭ}}
===Үндэсний бичгийн зөв бичихзүй===
:{{MongolUnicode|ᠠᠵᠠ}}
"""
        self.assertEqual(list(national_forms(raw)), ['ᠠᠵᠠ ᠦᠭᠡᠢ'])

    def test_strict_forms(self):
        self.assertFalse(audit.eligible('ᠠ\u202fᠳᠤ', 'a du'))
        self.assertFalse(audit.eligible('ᠠ ᠳᠤ', 'a-du'))
        self.assertFalse(audit.eligible('ᠠ ᠠ ᠳᠤ', 'a a du'))
        self.assertTrue(audit.eligible('ᠥ᠌ ᠦᠭᠡᠢ', 'O Ugei'))
        self.assertEqual(audit.match({'ага'}, ''), 'lead')
        self.assertEqual(audit.match({'ага', 'өөр'}, ''), 'ambiguous')
        self.assertEqual(audit.match({'хар', 'хур'}, 'хар'), 'same_plus_other')
        self.assertEqual(audit.match({'сум'}, 'сум(ан)'), 'notation')
        self.assertEqual(audit.match({'азарга'}, 'азрага'), 'different')

    def test_reverse_explicit_script_only(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'data'
            path.write_text(json.dumps(dict(lang_code='mn', word='ᠨᠣᠮ', forms=[
                dict(form='ном', tags=['Cyrillic']), dict(form='номын', tags=['genitive'])])))
            self.assertEqual(list(audit.reverse_pairs(path)), [('ᠨᠣᠮ', 'ном')])
            with self.assertRaises(ValueError):
                list(audit.university_pairs(path))

    def test_review_only_supplement(self):
        with (REVIEW / 'ugei.csv').open(encoding='utf-8-sig') as stream:
            queue = {r['词条ID']: r for r in csv.DictReader(stream)}
        candidates = json.loads((REVIEW / 'cyrillic-005.json').read_text())
        self.assertEqual({r['cyrillic'] for r in candidates}, {'алзахгүй', 'базаахгүй'})
        for row in candidates:
            item = queue[row['id']]
            self.assertEqual(item['批次'], '暂缓')
            self.assertEqual(item['传统蒙古文'], row['mongolian'])
            self.assertEqual(item['转写'], row['transliteration'])
            self.assertTrue(audit.eligible(row['mongolian'], row['transliteration']))
