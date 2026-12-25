import json
from pathlib import Path
import sqlite3
import tempfile
import unittest
from unittest.mock import patch

import build_dictionary_db as bdb


class DictionaryDbTests(unittest.TestCase):
    def test_build_dictionary_db_applies_pronunciation_when_key_missing(self):
        with tempfile.TemporaryDirectory() as tmp:
            assets = Path(tmp) / 'assets'
            assets.mkdir()
            (assets / 'dictionary.json').write_text(json.dumps([
                {
                    'id': 'entry-1',
                    'mongolian': 'ᠬᠤᠪᠢ',
                    'transliteration': 'qubi(n)',
                    'definition': 'n. share',
                    'pronunciation': '',
                },
                {
                    'id': 'entry-2',
                    'mongolian': 'ᠰᠦᠪᠡ',
                    'transliteration': 'sUbe(n)',
                    'definition': 'n. eye of a needle',
                },
            ], ensure_ascii=False), encoding='utf-8')
            for name in bdb.SOURCES[1:-1]:
                (assets / name).write_text('[]', encoding='utf-8')
            (assets / 'pronunciation-corrections.json').write_text(json.dumps([
                {'id': 'entry-1', 'transliteration': 'qubi(n)', 'from': '', 'to': 'xuwʲ'},
                {'id': 'entry-2', 'transliteration': 'sUbe(n)', 'from': '', 'to': 'suw'},
            ], ensure_ascii=False), encoding='utf-8')
            (assets / 'optional-n-aliases.json').write_text('[]', encoding='utf-8')
            (assets / 'optional-n-forms.json').write_text('{}', encoding='utf-8')

            with patch.object(bdb, 'ASSETS', assets):
                bdb.build()

            conn = sqlite3.connect(assets / 'dictionary.db')
            try:
                rows = {r[0]: json.loads(r[1]) for r in conn.execute('SELECT id, payload FROM entries')}
            finally:
                conn.close()
            self.assertEqual(rows['entry-1']['pronunciation'], 'xuwʲ')
            self.assertEqual(rows['entry-2']['pronunciation'], 'suw')

    def test_compiled_db_has_converged_headwords_and_palatal_ipas(self):
        assets = Path(__file__).resolve().parents[1] / 'app/src/main/assets'
        hw = json.loads((assets / 'headword-corrections.json').read_text(encoding='utf-8'))
        pr = json.loads((assets / 'pronunciation-corrections.json').read_text(encoding='utf-8'))
        self.assertGreaterEqual(len(hw), 369)
        self.assertGreaterEqual(len(pr), 1730)

        conn = sqlite3.connect(f"file:{assets / 'dictionary.db'}?mode=ro", uri=True)
        try:
            rows = {r[0]: json.loads(r[1]) for r in conn.execute('SELECT id, payload FROM entries')}
        finally:
            conn.close()

        self.assertEqual(len(rows), 52937)
        sky = rows['entry-supplement-144-koke-tngri']
        self.assertEqual(sky['mongolian'], 'ᠬᠥᠬᠡ ᠲᠩᠷᠢ')
        self.assertEqual(sky['transliteration'], 'kOke tngri')
        self.assertEqual(sky['pronunciation_extra'], 'хөх тэнгэр')
        self.assertEqual(sky['definition'], '〔名〕蓝天，青天：ᠮᠥᠩᠬᠡ ᠬᠥᠬᠡ ᠲᠩᠷᠢ 永恒的蓝天(蒙古族传统敬天用语)。')
        dual_tr = [r['transliteration'] for r in rows.values() if '～' in r.get('transliteration', '')]
        self.assertEqual(dual_tr, [])
        self.assertEqual(rows['entry-87484696-f288-5792-b7aa-2cdcdbcc7304']['transliteration'], 'la / le')

        checks = [
            ('entry-3fde89e0-67a3-5e50-9be1-4e5dafbc6c7d', 'gUberceg', 'gubə̆rtʃə̆g'),
            ('entry-935fd818-b20c-5abe-8f62-9c15980d03c3', 'soyol', 'sɔjɔ̆l'),
            ('entry-4ec457cb-9d50-50f2-8baf-742d80469129', 'soyombo', 'sɔjɔ̆mbɔ̆'),
            ('entry-6f2c18f2-384b-59b6-a31e-b3f489b9540c', 'sUmbUrlekU', 'sumbə̆rlə̆x'),
            ('entry-104aa13e-90e0-536d-afc0-4b1ae18b60e2', 'cen_e', 'tʃən'),
            ('entry-c16e2662-8d99-5b81-a614-dcd24d9763ba', 'ceceg', 'tʃətʃə̆ɡ'),
            ('entry-81234b77-e9ad-5b9f-bad8-1ad684975f0c', 'cacuqu', 'tʃɑtʃɑ̆x'),
            ('entry-6fdebe07-f2fb-5c36-b4c3-315b1ee5211b', 'bOjOng', 'bodʒiŋ'),
        ]
        for eid, tr, ipa in checks:
            self.assertEqual(rows[eid]['transliteration'], tr)
            self.assertEqual(rows[eid].get('pronunciation', ''), ipa)

        numu = rows['entry-273dfce2-17d2-5da8-bb58-3fe2f03b42be']
        self.assertEqual(numu.get('resolved_pronunciation'), 'nʊm')
        self.assertEqual(numu.get('resolved_audio_file'), rows['entry-74dfec07-5b10-5530-9676-ccc2589b89e8']['audio_file'])
        self.assertNotIn('audio_file', numu)
        self.assertNotIn('audio_urls', numu)
        self.assertNotIn('references', numu)
        self.assertNotIn('saved_page', numu)
        self.assertNotIn('audio_source', numu)
        self.assertEqual(rows['entry-c2675730-67bb-516a-9db8-402712c0dae2']['mongolian'], 'ᠠᠰᠫᠢᠷᠠᠨᠲ')
        self.assertEqual(rows['entry-74ce878b-8c20-5fa7-a200-dcb764444884']['mongolian'], 'ᠥ')
        self.assertEqual(rows['entry-6ee1dece-ba7b-5d4a-af92-ffe8c8919e68']['mongolian'], 'ᠦ')
        uu = rows['entry-48cf945e-4077-5bda-a9fa-e9443ef2cfc8']
        self.assertEqual(uu['transliteration'], 'uu / UU')
        self.assertEqual(uu['pronunciation'], 'ʊː, uː')
        self.assertEqual(uu['pronunciation_extra'], 'уу\nүү')
        self.assertIn('boro', bdb.search_variants('boro /1', 2))
        self.assertIn('boro /1', bdb.search_variants('boro /1', 2))
        self.assertEqual(set(bdb.search_variants('qori(n) /1', 2)), {'qori(n) /1', 'qori(n)', 'qori', 'qorin'})
        self.assertEqual(bdb.prepare('ᠹᠷᠣᠨᠲ\u180b'), 'ᠹᠷᠣᠨᠲ')
        self.assertEqual(bdb.prepare('ᠨᠠᠢ\u180dᠮᠠᠨ'), 'ᠨᠠᠢᠮᠠᠨ')

        ex_conn = sqlite3.connect(f"file:{assets / 'dictionary.db'}?mode=ro", uri=True)
        try:
            kucu_pos = ex_conn.execute("SELECT pos FROM entries WHERE id='entry-7e38f0a7-fab6-50b2-95c1-2820220bfc9f'").fetchone()[0]
            sv4_kucu = [r[0] for r in ex_conn.execute("SELECT n FROM search_values WHERE pos=? AND field=4", (kucu_pos,))]
            sv5_kucu = [r[0] for r in ex_conn.execute("SELECT n FROM search_values WHERE pos=? AND field=5", (kucu_pos,))]
        finally:
            ex_conn.close()
        self.assertTrue(any('长生天气力里' in x for x in sv4_kucu))
        self.assertFalse(any('团结就是力量' in x for x in sv4_kucu))
        self.assertIn('mOngke tngri-yin kUcUn-dUr', sv5_kucu)
        self.assertIn('aUto', bdb.search_variants("aU'To'", 2))
        self.assertIn('anatomi', bdb.search_variants('anaTomi', 2))
        self.assertIn('lEkci', bdb.search_variants('lEKCi', 2))
        self.assertIn('cene', bdb.search_variants('cen_e', 2))
        self.assertIn('la', bdb.search_variants('la～le', 2))
        self.assertIn('le', bdb.search_variants('la～le', 2))
        self.assertIn('᠊ᠳᠤᠭᠠᠷ', bdb.search_variants('᠊ᠳᠤᠭᠠᠷ / ᠊ᠳᠦᠭᠡᠷ', 1))
        self.assertEqual(set(bdb.search_variants('хэрэгцээ(н)', 3)), {'хэрэгцээ(н)', 'хэрэгцээ', 'хэрэгцээн'})
        self.assertEqual(set(bdb.search_variants('морь(морин)', 3)), {'морь(морин)', 'морь', 'морин'})


if __name__ == '__main__':
    unittest.main()
