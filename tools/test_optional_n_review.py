import json
import sqlite3
import tempfile
import unittest
from pathlib import Path

from optional_n_review import decision, MARK, queue


class ReviewTests(unittest.TestCase):
    def test_queue_preserves_source_and_ranks_unresolved_first(self):
        rows = [('ᠮᠣᠷᠢ', 'ᠮᠣᠷᠢᠨ'), ('ᠠᠯᠢᠮ᠎ᠠ', 'ᠠᠯᠢᠮᠠᠨ'), ('ᠰᠦ᠋', 'ᠰᠦᠨ'), ('ᠰᠤᠷ', '')]
        with tempfile.TemporaryDirectory() as root:
            path = Path(root) / 'fixture.db'
            with sqlite3.connect(path) as db:
                db.execute('CREATE TABLE entries(pos INTEGER,payload TEXT)')
                for pos, (word, nasal) in enumerate(rows):
                    r = dict(id=str(pos), mongolian=word + MARK, with_n=nasal,
                             transliteration='test', definition='test')
                    db.execute('INSERT INTO entries VALUES(?,?)', (pos, json.dumps(r)))
            items = queue(path)
            self.assertEqual([x['kind'] for x in items], ['missing', 'special', 'mvs', 'append'])
            self.assertFalse(items[0]['current'])
            self.assertEqual(items[2]['base'], rows[1][0])

    def test_review_preserves_exact_input(self):
        row = dict(head='ᠮᠣᠷᠢ'+MARK, tr='mori(n)', current='ᠮᠣᠷᠢᠨ')
        for s in ('ᠮᠣᠷᠢn', 'ᠮᠣᠷᠢ', ' ᠮᠣᠷᠢᠨ', ''):
            self.assertEqual(decision(row, dict(value=s, note='', state='hold'))['value'], s)
            with self.assertRaises(ValueError):
                decision(row, dict(value=s, note='', state='accept'))
        for s in ('ᠮᠣᠷᠢᠨ', 'ᠮᠣᠷᠢᠨ᠋'):
            self.assertEqual(decision(row, dict(value=s, note='', state='accept'))['value'], s)
