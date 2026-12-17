from pathlib import Path
import tempfile
import unittest

from mongoltoli_review import compare, extract, load_heads, targets


class ToliTest(unittest.TestCase):
    def setUp(self):
        self.item = dict(mongolian='ᠠᠮᠤᠷ ᠦᠭᠡᠢ', transliteration='amur Ugei', cyrillic='амаргүй')
        self.row = dict(traditional='ᠠᠮᠤᠷ ᠦᠭᠡᠶ', word='амаргүй', sense='I', roman='amur-ügei')

    def test_no_neighbour_leakage(self):
        page = 'АМАРГҮЙ I Image\nᠠᠮᠤᠷ ᠦᠭᠡᠶ\namur-ügei\n### ХӨРШ ҮГ\nАМАРГҮЙ II Image'
        self.assertEqual(extract(page), ('амаргүй', 'I', self.row['traditional'], 'amur-ügei'))
        with self.assertRaises(ValueError):
            extract('АМАРГҮЙ I Image\n### ХӨРШ ҮГ\nᠠᠮᠤᠷ ᠦᠭᠡᠶ\namur-ügei')
        with self.assertRaises(ValueError):
            extract('АМАРГҮЙ II Image\n' + page)

    def test_distinguish_anchors(self):
        self.assertEqual(compare(self.item, 'I', self.row), ('suffix_variant', 'aligned'))
        self.assertEqual(compare(self.item, 'II', self.row)[0], 'sense_conflict')
        self.assertEqual(compare(self.item, 'I', {})[0], 'missing')
        for trad, status in [('ᠠᠮᠤᠷ ᠦᠭᠡᠢ', 'exact'), ('ᠠᠮᠠᠷ ᠦᠭᠡᠶ', 'script_diff'),
                             ('ᠠᠮᠤᠷ\u202fᠦᠭᠡᠶ', 'separator_hold'), ('ᠠᠮᠤᠷ᠋ ᠦᠭᠡᠶ', 'script_diff')]:
            self.assertEqual(compare(self.item, 'I', dict(self.row, traditional=trad))[0], status)

    def test_spelling_conflict(self):
        item = dict(mongolian='ᠠᠵᠢᠷᠭ᠎ᠠ', transliteration='ajirG_a(n) /2', cyrillic='азрага')
        row = dict(traditional=item['mongolian'], sense='II', word='азарга', roman='aǰirγ-a')
        self.assertEqual(compare(item, 'II', row), ('spelling_conflict', 'aligned'))

    def test_invalid_snapshot(self):
        header = 'source_id\tword\tsense\ttraditional\troman\n'
        line = '4582\tамаргүй\tI\tᠠᠮᠤᠷ ᠦᠭᠡᠶ\tamur-ügei\n'
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / 'heads.tsv'
            path.write_text(header + line)
            self.assertEqual(load_heads(path)['4582']['sense'], 'I')
            for invalid in [line + line, line.replace('amur-ügei', ''), line.replace('4582', '../')]:
                path.write_text(header + invalid)
                with self.assertRaises(ValueError):
                    load_heads(path)

    def test_two_homonyms_have_separate_sources(self):
        links = {r['mongolian']: (link['source_id'], link['sense']) for link, _, r in targets()
                 if r['cyrillic'] == 'амаргүй'}
        self.assertEqual(links, {'ᠠᠮᠤᠷ ᠦᠭᠡᠢ': ('4582', 'I'), 'ᠠᠮᠠᠷ ᠦᠭᠡᠢ': ('4584', 'II')})
