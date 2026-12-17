import csv
import json
import unittest

from review_ugei import END, OPTIONAL, OUT, base_form, classify, confirmed, dictionary_url


class UgeiTests(unittest.TestCase):
    def setUp(self):
        self.stem = 'ᠴᠢᠯᠥᠭᠡ'
        self.word = 'чөлөөгүй'
        self.base = dict(mongolian=self.stem, pronunciation_extra='чөлөө')
        self.target = dict(mongolian=self.stem + END, transliteration='cilOge Ugei',
                           definition='〔形〕没空的，忙碌的。')
        self.index = {self.stem: [self.base], self.stem + END: [self.target]}

    def test_masked_reference(self):
        self.assertEqual(base_form(self.target, self.index)[0], self.word)
        self.assertFalse(base_form(dict(self.target, pronunciation_extra=self.word), self.index)[0])

    def test_same_cyrillic_distinct_senses(self):
        items = json.loads((OUT / 'cyrillic-004.json').read_text())
        pair = {i['mongolian']: i for i in items if i['cyrillic'] == 'амаргүй'}
        for stem, number in [('ᠠᠮᠠᠷ', '4584'), ('ᠠᠮᠤᠷ', '4582')]:
            item = pair[stem + END]
            self.assertIn(number, item['source'])
            self.assertEqual(dictionary_url('амаргүй', item), item['source'])
        with self.assertRaises(ValueError):
            dictionary_url('амаргүй', self.target)

    def test_case_compound_and_false_suffix(self):
        for h in ('ᠵᠡᠭᠦᠳᠦᠨ\u202fᠳᠦ' + END, 'ᠠ ' + self.stem + END, 'ᠱᠠᠯ ᠲᠦᠬᠦᠭᠡᠢ'):
            self.assertFalse(base_form(dict(self.target, mongolian=h), self.index)[0])
        self.assertFalse(base_form(dict(self.target, transliteration='test-du Ugei'), self.index)[0])

    def test_block_ambiguity_and_redirects(self):
        self.assertFalse(base_form(dict(self.target, definition='① → 参见'), self.index)[0])
        self.index[self.stem].append(dict(self.base, pronunciation_extra='өөр'))
        self.assertFalse(base_form(self.target, self.index)[0])

    def test_optional_n_and_evidence_threshold(self):
        base = dict(mongolian='ᠳᠠᠭᠤ' + OPTIONAL, pronunciation_extra='дуу(н)')
        target = dict(self.target, mongolian='ᠳᠠᠭᠤ' + END, transliteration='daGu Ugei')
        def get(n):
            return classify([base,target], (set(),set(),{'дуугүй'}), ({'дуугүй':n},{}))[0]
        self.assertTrue(get(1)['why'])
        self.assertFalse(get(2)['why'])
        self.assertIn('隐性 n', get(2)['flags'])

    def test_review_matches_overlays(self):
        ids = set()
        with (OUT/'ugei.csv').open(encoding='utf-8-sig') as f:
            review = list(csv.DictReader(f))
        self.assertEqual(len(review),len({r['词条ID'] for r in review}))
        for num in ('001','002','003','004'):
            overlay = json.loads((OUT/f'cyrillic-{num}.json').read_text())
            for item in overlay:
                self.assertNotIn(item['id'], ids)
                ids.add(item['id'])
            if num in ('003','004'):
                self.assertEqual([(i['id'],i['mongolian'],i['transliteration'],i['cyrillic']) for i in overlay],
                                 [(r['词条ID'],r['传统蒙古文'],r['转写'],r['候选']) for r in review if r['批次']==num])
        self.assertTrue(set(confirmed()) <= ids)
        for r in review:
            self.assertEqual(r['批次']=='暂缓',not r['候选'])
            if r['候选']:
                self.assertRegex(r['候选'],r'^[а-яёөү]+гүй$')
                self.assertEqual(r['传统蒙古文'].split(),[r['传统蒙古文'][:-len(END)],END.strip()])
                self.assertNotIn('-', r['转写'])
                self.assertTrue(r['证据'])

    def test_applied_spellings_and_senses(self):
        from review_dictionary import ASSETS
        from review_ugei import pending_queue

        def keyed(path):
            items = json.loads(path.read_text())
            result = {r['id']: r for r in items}
            self.assertEqual(len(items), len(result))
            return result

        additions = keyed(ASSETS / 'cyrillic-additions.json')
        corrections = keyed(ASSETS / 'definition-corrections.json')
        batch007 = keyed(OUT / 'cyrillic-007.json')
        batch009 = keyed(OUT / 'cyrillic-009.json')
        batch010 = keyed(OUT / 'cyrillic-010.json')
        batch011 = keyed(OUT / 'cyrillic-011.json')
        batch012 = keyed(OUT / 'cyrillic-012.json')
        batch013 = keyed(OUT / 'cyrillic-013.json')
        senses002 = keyed(OUT / 'definition-senses-002.json')
        senses004 = keyed(OUT / 'definition-senses-004.json')
        senses005 = keyed(OUT / 'definition-senses-005.json')
        senses006 = keyed(OUT / 'definition-senses-006.json')
        senses007 = keyed(OUT / 'definition-senses-007.json')
        senses008 = keyed(OUT / 'definition-senses-008.json')
        senses009 = keyed(OUT / 'definition-senses-009.json')
        with (OUT / 'ugei.csv').open(encoding='utf-8-sig') as stream:
            queue = {r['词条ID']: r for r in csv.DictReader(stream)}
        self.assertEqual((len(batch007), len(senses002)), (41, 7))
        self.assertEqual((len(batch009), len(senses004)), (20, 2))
        self.assertEqual((len(batch010), len(senses005)), (8, 2))
        self.assertEqual((len(batch011), len(senses006)), (91, 8))
        self.assertEqual((len(batch012), len(senses007)), (1, 6))
        self.assertEqual((len(batch013), len(senses008), len(senses009)), (44, 6, 8))
        applied_batches = [batch007, batch009, batch010, batch011, batch012, batch013]
        self.assertEqual(sum(len(b) for b in applied_batches), len({k for b in applied_batches for k in b}))
        data = []
        for batch, expected_meta in (
            (batch007, ('暂缓', '整词证据不足')),
            (batch009, ('003', None)),
            (batch010, (None, None)),
            (batch011, ('003', None)),
            (batch012, ('003', None)),
            (batch013, ('004', None)),
        ):
            for ident, item in batch.items():
                r = queue[ident]
                self.assertEqual(item, additions[ident])
                if expected_meta[0] is not None:
                    self.assertEqual(r['批次'], expected_meta[0])
                if expected_meta[1] is not None:
                    self.assertEqual(r['提示或暂缓原因'], expected_meta[1])
                self.assertEqual((r['传统蒙古文'], r['转写']), (item['mongolian'], item['transliteration']))
                self.assertRegex(item['transliteration'], r'^[^\s-]+ Ugei$')
                self.assertRegex(item['cyrillic'], r'^[а-яёөү]+гүй$')
                data.append(dict(item, pronunciation_extra=item['cyrillic']))
        applied_all = {k for b in applied_batches for k in b}
        all_applied_map = {k: v for b in applied_batches for k, v in b.items()}
        self.assertEqual({r['词条ID'] for r in pending_queue(data)}, queue.keys() - applied_all)
        data[0]['pronunciation_extra'] = ''
        with self.assertRaises(ValueError):
            list(pending_queue(data))
        for senses in (senses002, senses004, senses005, senses006, senses007, senses008, senses009):
            for ident, item in senses.items():
                self.assertEqual(item['cyrillic_candidate'], all_applied_map[ident]['cyrillic'])
                self.assertEqual(item['original'], queue[ident]['中文原义及例句'])
                self.assertEqual(item['definition'], corrections[ident]['definition'])
                if ident != 'entry-ab24b413-8922-5b03-b3fd-5e62de30ff95':
                    original = item['original'].removesuffix('。')
                    prefix = original if original.startswith('①') else '①' + original
                    self.assertTrue(item['definition'].startswith(prefix + ' '))
                nums = ''.join(c for c in item['definition'] if '①' <= c <= '⑨')
                self.assertEqual(nums, '①②③④⑤⑥⑦⑧⑨'[:len(nums)])
