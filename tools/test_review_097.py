import json
import re
import unittest
from contextlib import closing

from audit_lexicon import DICT_DB, OUT, connect, skip
from lexicon_followup import evidence, route, summarize
from review_dictionary import ASSETS


def load(path):
    return json.loads(path.read_text(encoding='utf-8'))


class Review097Tests(unittest.TestCase):
    def test_compiled_edits(self):
        held = {r['id'] for r in load(OUT / 'held-033.json')}
        reviewed = set(load(OUT / 'reviewed-ids.json'))
        heads = {x['id']: x for x in load(OUT / 'headword-corrections-097.json')}
        seen = set()
        with closing(connect(DICT_DB)) as db:
            for batch, overlay, field, size in [
                ('cyrillic-097', 'cyrillic-additions', 'cyrillic', 4),
                ('cyrillic-corrections-012', 'cyrillic-corrections', 'to', 18),
                ('definition-corrections-097', 'definition-corrections', 'definition', 232),
                ('headword-corrections-097', 'headword-corrections', 'mongolian', 2),
            ]:
                items = load(OUT / (batch+'.json'))
                ids = {item['id'] for item in items}
                seen.update(ids)
                self.assertEqual(len(ids), size)
                self.assertEqual([r for r in load(ASSETS / (overlay+'.json')) if r['id'] in ids], items)
                for item in items:
                    eid = item['id']
                    pos, payload = db.execute('SELECT pos,payload FROM entries WHERE id=?', (eid,)).fetchone()
                    row = json.loads(payload)
                    self.assertFalse(skip(row, held))
                    self.assertTrue(item['source'] and item['note'])
                    for k in ('mongolian', 'transliteration'):
                        if eid in heads and field == 'cyrillic':
                            self.assertEqual(item[k], heads[eid]['original_'+k])
                        self.assertEqual(row[k], heads.get(eid, item)[k])
                    if field == 'definition':
                        self.assertIn(eid, reviewed)
                        self.assertEqual(row['definition'], item['original'])
                        self.assertEqual(row['resolved_definition'], item[field])
                        self.assertNotRegex(item[field], r'[■□\ufffd\ue000-\uf8ff]|綛緒緉緗')
                        if not re.search('[＝→⇒]', row['definition']):
                            self.assertIsNotNone(db.execute(
                                'SELECT 1 FROM search_values WHERE pos=? AND field=4 AND n=?',
                                (pos, item[field])).fetchone())
                    else:
                        fields = [(1, item[field]), (2, item['transliteration'])] if field == 'mongolian' else [(3, item[field])]
                        for column, value in fields:
                            self.assertEqual(db.execute('SELECT n FROM search_values WHERE pos=? AND field=?',
                                                        (pos, column)).fetchall(), [(value,)])
                        if field != 'mongolian':
                            self.assertEqual(row['pronunciation_extra'], item[field])
            self.assertEqual(len(seen), 253)

    def test_homographs(self):
        with closing(connect(DICT_DB)) as db:
            for word, meaning in [('шавтал','柿子'), ('шавшлага','敷'), ('хар хөрс','黑土'),
                                  ('хар хөлс','大汗'), ('агар','沉香'), ('агаруу','木桶')]:
                rows = [json.loads(p) for p, in db.execute(
                    'SELECT payload FROM entries JOIN search_values USING(pos) WHERE field=3 AND n=?',
                    (word,))]
                self.assertTrue(any(meaning in (r.get('resolved_definition') or r['definition'])
                                    for r in rows), word)


class FollowupTests(unittest.TestCase):
    def test_cache_scope(self):
        lead = dict(id='x', current_sense_ids='7', candidates_with_ids='а #8,9')
        rows = {'x':dict(pronunciation_extra='мал', definition='短'*90),
                'y':dict(definition='同形条'), 'z':dict(definition='同义词')}
        index = {'мал':['x','y'], 'адуу':['z']}
        gloss = {7:('мал','Адуу'), 8:('а','I'), 9:('а','II')}
        def inspect():
            return evidence(lead, rows, index, gloss)
        old = inspect()
        self.assertEqual(old['ids'], [7,8,9])
        cached = dict(key=old['key'], status='deferred', reason='同形')
        self.assertEqual(route(inspect(), cached), 'deferred')
        self.assertEqual(route(inspect(), None), 'next')
        for r in rows.values():
            r['definition'] += '改'
            self.assertEqual(route(inspect(), cached), 'next')
            r['definition'] = r['definition'][:-1]
        gloss[9] = ('а','new')
        self.assertEqual(route(inspect(), cached), 'next')
        self.assertEqual(summarize('1. Үг: жишээ [шилжсэн] өөр.')[2], [])
        self.assertEqual(summarize('1. Үг; 2. [шилжсэн] Өөр: жишээ')[2], ['Өөр'])
