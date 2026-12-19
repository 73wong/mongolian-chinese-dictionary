import json
import re
import unittest
from contextlib import closing

from audit_lexicon import DICT_DB, OUT, connect, skip
from build_dictionary_db import prepare, search_variants
from review_dictionary import ASSETS


def load(path):
    return json.loads(path.read_text(encoding='utf-8'))


class Review098Tests(unittest.TestCase):
    def test_definition_overlay_and_search(self):
        batch = load(OUT / 'definition-corrections-098.json')
        ids = {item['id'] for item in batch}
        self.assertEqual(len(ids), 122)
        self.assertEqual(len(ids), len(batch))
        self.assertTrue(ids.issubset(load(OUT / 'reviewed-ids.json')))
        overlay = load(ASSETS / 'definition-corrections.json')
        self.assertEqual([item for item in overlay if item['id'] in ids], batch)
        held = {item['id'] for item in load(OUT / 'held-033.json')}
        with closing(connect(DICT_DB)) as db:
            for item in batch:
                with self.subTest(entry=item['id']):
                    pos, payload = db.execute(
                        'SELECT pos,payload FROM entries WHERE id=?', (item['id'],)
                    ).fetchone()
                    row = json.loads(payload)
                    self.assertFalse(skip(row, held))
                    for key in ('mongolian', 'transliteration'):
                        self.assertEqual(row[key], item[key])
                    self.assertEqual(row['definition'], item['original'])
                    self.assertEqual(row['resolved_definition'], item['definition'])
                    self.assertTrue(item['note'])
                    self.assertRegex(item['source'], r'^https://mongoltoli\.mn/dictionary/detail/\d+$')
                    self.assertNotRegex(item['definition'], r'[■□\ufffd\ue000-\uf8ff]')
                    terms = [r[0] for r in db.execute(
                        'SELECT n FROM search_values WHERE pos=? AND field=4 ORDER BY rowid', (pos,)
                    )]
                    self.assertEqual(terms, search_variants(prepare(item['original']), 4, item['definition']))
                    if not re.search('[→⇒＝]', item['original']):
                        self.assertIn(item['definition'], terms)

    def test_homonyms(self):
        batch = load(OUT / 'definition-corrections-098.json')
        self.assertEqual([r['transliteration'] for r in batch if '榨出汁液' in r['definition']],
                         ['sigUsUlekU /1'])
        inspiration = [r for r in batch if '灵感' in r['definition']]
        self.assertEqual(len(inspiration), 1)
        self.assertIn('萨满教', inspiration[0]['original'])
        self.assertNotIn('汪古', inspiration[0]['original'])
