import json
import unittest
from contextlib import closing

from audit_lexicon import DICT_DB, OUT, connect, format_flags, heads, skip, spellings, alternatives
from review_dictionary import ASSETS


class LexiconAuditTests(unittest.TestCase):
    def test_filters_and_notation(self):
        sample = dict(id='r', mongolian='ᠦᠨ᠎ᠡ', transliteration='Une')
        self.assertEqual(skip(sample, {'r'}), 'held')
        self.assertTrue(skip(dict(sample, transliteration='ger-Un'), set()))
        self.assertTrue(skip(dict(sample, mongolian='ᠭᠡᠷ ᠦᠨ'), set()))
        self.assertEqual(heads('ᠠ᠋ᠨ'), ('ᠠ᠋ᠨ',))
        self.assertEqual(heads('ᠦᠨ᠎ᠡ(᠊ᠨ)'), ('ᠦᠨ᠎ᠡ', 'ᠦᠨ᠎ᠡᠨ'))
        self.assertEqual(spellings('Зүрх(эн)\nчих'), {'зүрх(эн)', 'зүрхэн', 'зүрх', 'чих'})

    def test_entire_phrase_required(self):
        pairs = {'ᠰᠠᠨᠠᠭ᠎ᠠ': {'санаа'}, 'ᠠᠮᠤᠷᠠᠬᠤ': {'амрах'}}
        head = ' '.join(pairs)
        self.assertFalse(alternatives(head, pairs, {'санаа', 'амрах'}))
        self.assertEqual(alternatives(head, pairs, {'санаа амрах'}), {'санаа амрах'})
        self.assertFalse(alternatives(head.replace('᠎', ''), pairs, {'санаа амрах'}))

    def test_numbering(self):
        self.assertEqual(format_flags('〔名〕①一 ②二〔形〕①甲 ②乙。'), [])
        self.assertEqual(format_flags('〔名〕①一 ②二 ②三。'), ['numbering'])
        self.assertEqual(format_flags('〔形〕（同 ᠠ ②）好的。'), [])
        self.assertIn('encoding', format_flags('緒緐緍緗皮夹克。'))
        self.assertIn('encoding', format_flags('罗■\ue45f(目候)'))

    def test_batch_095_anchors_and_index(self):
        def load(path):
            return json.loads(path.read_text())
        held = {r['id'] for r in load(OUT/'held-033.json')}
        ids = set()
        with closing(connect(DICT_DB)) as db:
            for batch,overlay,field,count in [
                ('cyrillic-095', 'cyrillic-additions', 'cyrillic', 13),
                ('cyrillic-corrections-010', 'cyrillic-corrections', 'to', 66),
                ('definition-corrections-095', 'definition-corrections', 'definition', 136),
            ]:
                rows = load(OUT/(batch+'.json'))
                published = {r['id']:r for r in load(ASSETS/(overlay+'.json'))}
                self.assertEqual(len(rows), count)
                self.assertEqual(len({r['id'] for r in rows}), count)
                for item in rows:
                    eid = item['id']
                    ids.add(eid)
                    self.assertFalse(skip(item, held))
                    self.assertEqual(published[eid], item)
                    pos,raw = db.execute('SELECT pos,payload FROM entries WHERE id=?',(eid,)).fetchone()
                    row = json.loads(raw)
                    for key in ['mongolian','transliteration']:
                        self.assertEqual(row[key], item[key])
                    if field == 'definition':
                        self.assertEqual(row['definition'], item['original'])
                        self.assertEqual(row['resolved_definition'], item[field])
                        continue
                    self.assertEqual(row['pronunciation_extra'], item[field])
                    self.assertRegex(item[field], r'^[а-яёөү]+(?: [а-яёөү]+)*$')
                    hits = db.execute('SELECT n FROM search_values WHERE field=3 AND pos=? AND n=?',
                                      (pos, item[field])).fetchall()
                    self.assertEqual(hits, [(item[field],)])
            self.assertEqual(len(ids), 210)
            for word,meaning in [('төлөг','出生'),('төлгө','占卜'),('бэлэг','礼物'),
                                 ('бэлгэ','征兆'),('дуурмаглах','驼奶'),('дуурмаглах','打瞌睡'),
                                 ('хойд','北方'),('лааз','小铁罐'),('лаазлах','装罐'),
                                 ('хөөмий','呼麦')]:
                hits = [json.loads(row[0]) for row in db.execute(
                    'SELECT payload FROM search_values JOIN entries USING(pos) WHERE field=3 AND n=?',
                    (word,))]
                self.assertTrue(any(meaning in r.get('resolved_definition',r['definition'])
                                    for r in hits), (word,meaning))
            for term,cyrillic in [('实验','туршлага'),('讲座','лекц'),('指标','үзүүлэлт'),
                                  ('精度','нарийвчлал'),('问卷','асуулга')]:
                words = [json.loads(r[0]).get('pronunciation_extra') for r in db.execute(
                    'SELECT payload FROM search_values JOIN entries USING(pos) WHERE field=4 AND n=?',
                    (term,))]
                self.assertIn(cyrillic, words)
