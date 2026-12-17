import json
from pathlib import Path
import sqlite3
import tempfile
import unittest

from build_dictionary_db import read, search_variants
from review_dictionary import OUT
from toli_lookup import build, digest, lookup


class RegionalTests(unittest.TestCase):
    def test_snapshot_lookup(self):
        with tempfile.TemporaryDirectory() as folder:
            source = Path(folder) / 'test.csv'
            index = Path(folder) / 'test.sqlite'
            csv = ('ID,Үг,Тайлбар,URL\n'
                   '1,АБI,"one\nline",https://mongoltoli.mn/dictionary/detail/1\n'
                   '2,АБ II,two,https://mongoltoli.mn/dictionary/detail/2\n'
                   '3,гал тогоо,three,https://mongoltoli.mn/dictionary/detail/3\n'
                   '4,АБ,,https://mongoltoli.mn/dictionary/detail/4\n')
            source.write_text(csv, encoding='utf-8-sig')
            sha = digest(source)
            self.assertEqual(build(source, index, sha), 3)
            result = dict(lookup(['аб', '1', 'ГАЛ ТОГОО', 'гал'], 4, index, sha))
            self.assertEqual(result['аб'], [(1, 'АБI', 'one '), (2, 'АБ II', 'two')])
            self.assertEqual(result['1'], result['аб'][:1])
            self.assertEqual(result['ГАЛ ТОГОО'], [(3, 'гал тогоо', 'thre')])
            self.assertEqual(result['гал'], [])
            with self.assertRaises(ValueError):
                list(lookup(['1'], path=index, expected='wrong'))
            source.write_text(csv + csv.splitlines()[3] + '\n')
            with self.assertRaises(ValueError):
                build(source, index, sha)
            with self.assertRaises(sqlite3.IntegrityError):
                build(source, index, digest(source))
            self.assertEqual(dict(lookup(['1'], 4, index, sha))['1'], result['1'])

    def test_search_terms(self):
        original = '〔名〕梨。'
        display = '〔名〕①梨 ②〈蒙古国〉苹果。'
        self.assertEqual(search_variants(original, 4, display), [original, display, '梨', '苹果'])
        self.assertEqual(search_variants('⇒ X', 4, '（同 X）梨。'), ['⇒ X'])
        self.assertEqual(search_variants('алим', 3, display), ['алим'])
        forms = search_variants('〔形〕带画的。', 4, '〔形〕带画的，有插图的〔名〕〈蒙古国〉电视机。')
        self.assertEqual(forms[2:], ['带画的', '有插图的', '电视机'])
        forms = search_variants('原义。', 4, '①原义：例句 ②〈蒙古国〉〈口〉圆珠笔，笔（全称略）。')
        self.assertEqual(forms[2:], ['原义', '圆珠笔', '笔'])
        forms = search_variants('家园，家宅。', 4, '①家园，家宅 ②〈史〉毡车，穹庐车(架设在车上的蒙古包)。')
        self.assertEqual(forms[2:], ['家园', '家宅', '毡车', '穹庐车'])

    def test_applied_regional_batch(self):
        batch = json.loads((OUT / 'definition-senses-003.json').read_text())
        spellings = json.loads((OUT / 'cyrillic-008.json').read_text())
        corrections = {r['id']: r for r in read('definition-corrections.json')}
        self.assertEqual(len({r['id'] for r in batch}), 30)
        self.assertEqual({r['cyrillic'] for r in spellings}, {'гар бөмбөг', 'гал тогоо'})
        for spelling in spellings:
            self.assertIn(spelling, read('cyrillic-additions.json'))
        for item in batch:
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            overlay = corrections[item['id']]
            for field in ('original', 'transliteration', 'definition'):
                self.assertEqual(overlay[field], item[field])
            self.assertIn('〈蒙古国〉', item['definition'])
            self.assertNotIn('。〈蒙古国〉', item['definition'])
            self.assertTrue(item['sources'])
            if item['kind'] != 'same_head':
                self.assertIn('（内蒙古', item['definition'])
                self.assertNotIn('②', item['definition'])
            if item['cyrillic'] == 'алим':
                self.assertEqual(item['definition'], '〔名〕①梨 ②〈蒙古国〉苹果。')
            if item['cyrillic'] == 'онгоц':
                self.assertIn(' ⑤〈蒙古国〉飞机', item['definition'])
