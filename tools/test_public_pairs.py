import csv
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import audit_pairs as pairs
from review_multi_titles import excluded_ids
from review_toli_titles import directory


class PublicPairsTest(unittest.TestCase):
    def test_review_history_without_private_notes(self):
        with TemporaryDirectory() as temp:
            folder = Path(temp)
            (folder / 'reviewed-ids.json').write_text('["old"]')
            (folder / 'held-033.json').write_text('[{"id":"held"}]')
            self.assertEqual(excluded_ids(folder), {'old', 'held'})
            (folder / 'workstation-decisions.json').write_text('{"new": {}, "old": {}}')
            self.assertEqual(excluded_ids(folder), {'old', 'held', 'new'})

    def test_directory_retains_duplicate_spellings_and_skips_phrases(self):
        index = directory([('1', 'АМАРГҮЙ I'), ('2', 'АМАРГҮЙ II'), ('3', 'None'),
                           ('4', 'амаргүй ажил'), ('5', 'АМАРГҮЙ АЖИЛ'), ('6', 'НЭРГҮЙ')])
        self.assertEqual(index, {'амаргүй': [('1','I'), ('2','II')], 'нэргүй': [('6','')]})
        with self.assertRaises(ValueError):
            directory([('1', 'АМАР'), ('1', 'НЭР')])

    def test_snapshot_guards_and_fields(self):
        with TemporaryDirectory() as tmp, patch.object(pairs, 'PUBLIC', Path(tmp)):
            eck = Path(tmp) / 'eck.csv'
            eck.write_text('header\n1\tном\tᠨᠣᠮ\t@20\t\t\t\t@G2\n'
                           '2\tНом\tᠨᠣᠮ\t@20\t\t@PN\t\t@G2\n'
                           '3\tном\tᠨᠣᠮ\t@10\t\t\t\t@G2\n')
            other = Path(tmp) / 'mazaalai.csv'
            other.write_text('cyrillic,menksoft,unicode,latin\n,,x,y,z\nном,glyph,ᠨᠣᠮ,nom\n')
            with patch.dict(pairs.PUBLIC_SHA, eck=pairs.digest(eck), mazaalai=pairs.digest(other)):
                for name in ('eck', 'mazaalai'):
                    self.assertEqual(list(pairs.public_pairs(name)), [('ᠨᠣᠮ', 'ном')])
                other.write_text('changed')
                with self.assertRaises(ValueError):
                    list(pairs.public_pairs('mazaalai'))

    def test_review_supplement(self):
        with (pairs.REVIEW / 'ugei.csv').open(encoding='utf-8-sig') as stream:
            queue = {r['词条ID']: r for r in csv.DictReader(stream)}
        supplement = json.loads((pairs.REVIEW / 'cyrillic-006.json').read_text())
        self.assertEqual({r['cyrillic'] for r in supplement}, {'эргүй', 'халамжгүй'})
        for row in supplement:
            item = queue[row['id']]
            self.assertEqual((item['批次'], item['提示或暂缓原因']), ('暂缓', '整词证据不足'))
            self.assertEqual(item['传统蒙古文'], row['mongolian'])
            self.assertEqual(item['转写'], row['transliteration'])
            self.assertTrue(pairs.eligible(row['mongolian'], row['transliteration']))
