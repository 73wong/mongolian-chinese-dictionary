import json
import unittest

from audit_audio import flags, normalize
from review_dictionary import BATCH, FREQUENT, OUT, candidates_for


class ReviewTests(unittest.TestCase):
    def test_audio_flags(self):
        self.assertEqual(flags('error -1'), ['decode_error'])
        self.assertEqual(flags('1500 -1 1500 0 0 0'), ['near_silent'])
        self.assertEqual(flags('1000 200 10 1 .05 .003'), ['edge','clipping'])
        self.assertEqual(flags('1050 270 500 .9 .02 .0001'), [])
        self.assertEqual(flags('250 90 100 .8 .03 0'), ['short'])
        self.assertEqual(normalize('a /2'), normalize('a-2'))

    def test_candidate_anchors(self):
        ids = set()
        for number, expected in [('001', BATCH), ('002', FREQUENT)]:
            batch = json.loads((OUT/f'cyrillic-{number}.json').read_text())
            self.assertEqual([(r['mongolian'],r['cyrillic']) for r in batch],
                             [(h,c) for h,_,c,_ in expected])
            for entry in batch:
                self.assertNotIn(entry['id'], ids)
                ids.add(entry['id'])
                self.assertTrue(entry['source'].startswith('https://mongoltoli.mn/'))

    def test_ambiguous_and_changed_heads_are_blocked(self):
        head, sense, spelling, _ = BATCH[0]
        for group in ([], [{},{}], [dict(id='a', definition='changed')],
                      [dict(id='a', definition=sense, pronunciation_extra=spelling)]):
            with self.assertRaises(ValueError):
                candidates_for({head:group}, BATCH[:1], 'test')
