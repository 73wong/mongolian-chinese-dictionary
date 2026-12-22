import json
import re
import unittest
from contextlib import closing

from audit_lexicon import DICT_DB, OUT, connect, skip
from review_dictionary import ASSETS


def load(path):
    return json.loads(path.read_text(encoding='utf-8'))


class Batch096Tests(unittest.TestCase):
    def test_overlays_and_compiled_search(self):
        held = {r['id'] for r in load(OUT/'held-033.json')}
        heads = {r['id']: r for r in load(ASSETS/'headword-corrections.json')}
        reviewed = set(load(OUT/'reviewed-ids.json'))
        seen = set()
        with closing(connect(DICT_DB)) as db:
            for batch, overlay, field, count in [
                ('cyrillic-096', 'cyrillic-additions', 'cyrillic', 5),
                ('cyrillic-corrections-011', 'cyrillic-corrections', 'to', 36),
                ('definition-corrections-096', 'definition-corrections', 'definition', 182),
            ]:
                rows = load(OUT/(batch+'.json'))
                published = load(ASSETS/(overlay+'.json'))
                batch_ids = {r['id'] for r in rows}
                self.assertEqual(len(rows), count)
                self.assertEqual(len(batch_ids), count)
                self.assertEqual([r for r in published if r['id'] in batch_ids], rows)
                seen.update(batch_ids)
                for item in rows:
                    eid = item['id']
                    self.assertFalse(skip(item, held))
                    pos, data = db.execute('SELECT pos,payload FROM entries WHERE id=?', (eid,)).fetchone()
                    row = json.loads(data)
                    self.assertFalse(skip(row, held))
                    for key in ('mongolian', 'transliteration'):
                        # The builder applies spellings before headword replacements.
                        if field != 'definition' and eid in heads:
                            self.assertEqual(item[key], heads[eid]['original_'+key])
                            self.assertEqual(row[key], heads[eid][key])
                        else:
                            self.assertEqual(row[key], item[key])
                    value = item[field]
                    if field == 'definition':
                        self.assertIn(eid, reviewed)
                        self.assertEqual(row['definition'], item['original'])
                        self.assertEqual(row['resolved_definition'], value)
                        expected = item['original']
                        # Batch 107 replaces this bilingual example only. Keep checking every token.
                        if eid == 'entry-8f541bee-e7c4-558d-90f4-7ebdd1af7979':
                            old = 'ᠲᠡᠷᠰᠯᠡᠭᠦᠦ ᠪᠦᠯᠦᠭ 反动派'
                            new = 'ᠤᠯᠤᠰ ᠲᠥᠷᠥ ᠶᠢᠨ ᠪᠦᠯᠦᠭ 政治集团'
                            self.assertEqual(expected.count(old), 1)
                            self.assertEqual(value.count(new), 1)
                            expected = expected.replace(old, new)
                        self.assertEqual(re.findall('[᠀-᡿\u202f]+', expected),
                                         re.findall('[᠀-᡿\u202f]+', value))
                        column = 4
                    else:
                        self.assertEqual(row['pronunciation_extra'], value)
                        self.assertRegex(value, r'^[А-Яа-яЁёӨөҮү]+(?: [а-яёөү]+)*$')
                        column = 3
                    terms = [r[0] for r in db.execute(
                        'SELECT n FROM search_values WHERE pos=? AND field=?', (pos, column))]
                    self.assertIn(value, terms)
                    if column == 3:
                        self.assertEqual(terms, [value])
                        self.assertNotIn(item.get('from'), terms)
            self.assertEqual(len(seen), 216)

    def test_distinct_meanings(self):
        with closing(connect(DICT_DB)) as db:
            for term, meaning in [('ишиг','山羊羔'), ('завж','嘴角'), ('хаш','茄子'),
                                  ('ялгаварлах','歧视'), ('иод','碘酒'), ('цахилгаан станц','发电厂'),
                                  ('гийчинсэг','〈蒙古国〉爱串门的')]:
                rows = [json.loads(r[0]) for r in db.execute(
                    'SELECT payload FROM entries JOIN search_values USING(pos) WHERE field=3 AND n=?',
                    (term,))]
                self.assertTrue(any(meaning in r.get('resolved_definition', r['definition'])
                                    for r in rows), (term, meaning))


class TriageTests(unittest.TestCase):
    def test_numbering_requires_same_excerpt(self):
        from lexicon_triage import referenced_numbering
        def lookup(_):
            return [(1, '①甲 ②乙 ③柁梁 ④牚。'), (2, '①甲 ②乙 ③其他。')]
        self.assertEqual(referenced_numbering('〔名〕（同 ᠠ）③柁梁 ④牚。', lookup), [1])
        self.assertEqual(referenced_numbering('〔名〕（同 ᠠ）③另一义。', lookup), [])

    def test_semantic_signals(self):
        from lexicon_triage import count_signal, gloss_parts, synonym_clues, title_in_definition
        self.assertTrue(title_in_definition('頻率', '〔名〕频率。'))
        self.assertTrue(title_in_definition('立方体', '立方(体)。'))
        self.assertFalse(title_in_definition('苹果树', '①梨 ②〈蒙古国〉苹果。'))
        parts = gloss_parts('1. Гаргах үйлийн нэр; 2. Зарлага.')
        self.assertEqual(count_signal('〔名〕开支。', parts), (1, 2, 1))
        self.assertEqual(count_signal('〔形〕甲〔名〕乙。', parts), (2, 2, 1))
        self.assertTrue(synonym_clues('支出，开支。', parts, lambda w: ['开支。']))
        self.assertFalse(synonym_clues('开支。', parts, lambda w: ['开支。', '用度。']))
