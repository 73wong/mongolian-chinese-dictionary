import unittest

from build_dictionary_db import OPTIONAL_N, read, search_variants, with_n


class OptionalNTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.forms = read('optional-n-forms.json')

    def test_intact_forms_and_search(self):
        for word, nasal in [('ᠮᠣᠷᠢ', 'ᠮᠣᠷᠢᠨ'), ('ᠨᠠᠷᠠ', 'ᠨᠠᠷᠠᠨ'),
                            ('ᠠᠯᠢᠮ᠎ᠠ', 'ᠠᠯᠢᠮᠠᠨ'), ('ᠡᠳ᠋ᠯᠡᠭᠡ', 'ᠡᠳ᠋ᠯᠡᠭᠡᠨ'),
                            ('ᠰᠦ᠋', 'ᠰᠦᠨ'), ('ᠰᠢᠯ', 'ᠰᠢᠯᠦᠨ'),
                            ('ᠲᠣᠭᠣᠰ', 'ᠲᠣᠭᠣᠰᠤᠨ')]:
            head = word + OPTIONAL_N
            self.assertEqual(with_n({'mongolian': head}, self.forms), nasal)
            self.assertEqual(search_variants(head, 1, nasal=nasal), [head, word, nasal])
            self.assertEqual(search_variants(head, 4, nasal=nasal), [head])

    def test_redirect_only_with_explicit_evidence(self):
        row = dict(mongolian='ᠠᠭᠲᠠ', transliteration='aGta(n) /1', definition='⇒ ᠠᠭᠲᠠ(᠊ᠨ)')
        self.assertEqual(with_n(row, self.forms), 'ᠠᠭᠲᠠᠨ')
        self.assertEqual(search_variants('ᠠᠭᠲᠠ', 1, nasal='ᠠᠭᠲᠠᠨ'), ['ᠠᠭᠲᠠ', 'ᠠᠭᠲᠠᠨ'])
        self.assertEqual(with_n(dict(row, definition='⇒ ᠮᠣᠷᠢ(᠊ᠨ)'), self.forms), '')
        self.assertEqual(with_n(dict(row, transliteration='aGta'), self.forms), '')

    def test_no_speculative_suffixes(self):
        for head in ['ᠮᠣᠷᠢ', 'ᠰᠤᠷ(᠊ᠨ)', 'ᠰᠦ᠋ ᠮᠣᠷᠢ(᠊ᠨ)', 'ᠠ᠎ᠢᠠ(᠊ᠨ)', '(᠊ᠨ)', 'text(᠊ᠨ)']:
            self.assertEqual(with_n(dict(mongolian=head, transliteration='mori(n)'), self.forms), '')
