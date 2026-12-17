#!/usr/bin/env python3
"""Unit tests for build_bilingual_index.py and mine_sense_gaps.py."""
import gzip
import json
from pathlib import Path
import sqlite3
import sys
import tempfile
import unittest

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import build_bilingual_index as bbi
import mine_sense_gaps as msg


class TestBilingualIndexAndMiner(unittest.TestCase):
    def test_iter_mysql_table_rows_multiline_and_singleline(self):
        lines = [
            "INSERT INTO `page` VALUES\n",
            "(10,0,'Лууван',0,0,0.1,'2025','2025',1,100,'wikitext',NULL),\n",
            "(11,0,'О\\'кей',1,0,0.2,'2025','2025',2,50,'wikitext',NULL);\n",
            "INSERT INTO `langlinks` VALUES (10,'zh','胡萝卜'),(10,'en','Carrot');\n",
        ]
        page_rows = list(bbi.iter_mysql_table_rows(iter(lines), 'page'))
        self.assertEqual(len(page_rows), 2)
        self.assertEqual(page_rows[0][:4], [10, 0, 'Лууван', 0])
        self.assertEqual(page_rows[1][:4], [11, 0, "О'кей", 1])

        ll_rows = list(bbi.iter_mysql_table_rows(iter(lines), 'langlinks'))
        self.assertEqual(ll_rows, [[10, 'zh', '胡萝卜'], [10, 'en', 'Carrot']])

    def test_build_index_and_mine_end_to_end(self):
        with tempfile.TemporaryDirectory() as tmp:
            td = Path(tmp)
            mnwiki = td / 'mnwiki'
            mnwiki.mkdir()
            with gzip.open(mnwiki / 'mnwiki-latest-page.sql.gz', 'wt', encoding='utf-8') as f:
                f.write(
                    "INSERT INTO `page` VALUES\n"
                    "(1,0,'Лууван',0,0,0.1,'2025','2025',1,100,'wikitext',NULL),\n"
                    "(2,0,'Хар_лууван',1,0,0.2,'2025','2025',2,50,'wikitext',NULL),\n"
                    "(3,0,'Ус',0,0,0.3,'2025','2025',3,100,'wikitext',NULL);\n"
                )
            with gzip.open(mnwiki / 'mnwiki-latest-redirect.sql.gz', 'wt', encoding='utf-8') as f:
                f.write("INSERT INTO `redirect` VALUES\n(2,0,'Лууван','','');\n")
            with gzip.open(mnwiki / 'mnwiki-latest-langlinks.sql.gz', 'wt', encoding='utf-8') as f:
                f.write(
                    "INSERT INTO `langlinks` VALUES\n"
                    "(1,'zh','胡蘿蔔'),\n"
                    "(1,'en','Carrot'),\n"
                    "(3,'zh','水');\n"
                )

            kaikki = td / 'kaikki.jsonl'
            kaikki.write_text(
                json.dumps({
                    'word': 'лууван',
                    'pos': 'noun',
                    'senses': [{'glosses': ['carrot']}, {'glosses': ['radish']}],
                    'forms': [{'form': 'ᠯᠤᠤᠪᠠᠩ'}],
                }, ensure_ascii=False) + '\n',
                encoding='utf-8',
            )

            out_db = td / 'bilingual.sqlite'
            stats = bbi.build_index(mnwiki, kaikki, out_db)
            self.assertEqual(stats['wiki_total'], 3)
            self.assertEqual(stats['wiki_zh'], 3)  # redirect inherits zh!
            self.assertEqual(stats['kaikki_total'], 1)

            # Mini dictionary.db + toli.sqlite
            dict_db = td / 'dictionary.db'
            dconn = sqlite3.connect(dict_db)
            dconn.execute('CREATE TABLE entries (pos INTEGER, id TEXT, payload TEXT)')
            entries = [
                (1, 'e-luuvan', {
                    'id': 'e-luuvan', 'mongolian': 'ᠯᠤᠤᠪᠠᠩ', 'transliteration': 'luubang',
                    'pronunciation_extra': 'лууван', 'definition': '〔名〕萝卜。', 'source_page': '1a',
                }),
                (2, 'e-us', {
                    'id': 'e-us', 'mongolian': 'ᠤᠰᠤ', 'transliteration': 'usu(n)',
                    'pronunciation_extra': 'ус', 'definition': '〔名〕水。', 'source_page': '2a',
                }),
            ]
            for pos, eid, p in entries:
                dconn.execute('INSERT INTO entries VALUES (?,?,?)', (pos, eid, json.dumps(p, ensure_ascii=False)))
            dconn.commit()
            dconn.close()

            toli_db = td / 'toli.sqlite'
            tconn = sqlite3.connect(toli_db)
            tconn.execute('CREATE TABLE gloss (id INTEGER, word TEXT, title TEXT, text TEXT)')
            tconn.execute('INSERT INTO gloss VALUES (1, "лууван", "ЛУУВАН", "1. Улаан шар ногоо; 2. Хүнсний ногоо.")')
            tconn.commit()
            tconn.close()

            empty_json = td / 'empty.json'
            empty_json.write_text('[]', encoding='utf-8')

            cands = msg.mine_candidates(
                dict_db=dict_db, def_corr=empty_json, queue_json=empty_json,
                toli_db=toli_db, bilingual_db=out_db, min_score=35,
            )
            # Only лууван should be flagged; ус already has 水 in definition
            self.assertEqual([c['id'] for c in cands], ['e-luuvan'])
            self.assertEqual(cands[0]['tier'], 'T1')
            self.assertEqual(cands[0]['sources_hit'], 3)

    def test_real_bilingual_index_and_lookup_smoke(self):
        if not msg.BILINGUAL_DB.exists():
            self.skipTest('Local bilingual-index.sqlite not built yet')
        res = msg.lookup_word('лууван')
        self.assertTrue(any(w['zh'] == '胡萝卜' for w in res['wiki']))
        self.assertTrue(len(res['toli']) >= 1)
        self.assertTrue(len(res['dictionary']) >= 1)


if __name__ == '__main__':
    unittest.main()
