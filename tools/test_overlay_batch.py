import json
from pathlib import Path
import sqlite3
import tempfile
import unittest

import overlay_batch as ob


class OverlayBatchTests(unittest.TestCase):
    def _fixture(self, root: Path):
        assets = root / 'assets'
        review = root / 'review'
        out = root / 'out'
        assets.mkdir()
        review.mkdir()
        out.mkdir()

        raw_rows = [
            {
                'id': 'e1', 'mongolian': 'ᠠ', 'transliteration': 'a',
                'definition': '①甲：ᠠ 乙 ②旧二。', 'pronunciation_extra': 'хуучин',
            },
            {
                'id': 'e2', 'mongolian': 'ᠡ', 'transliteration': 'e',
                'definition': '丙：ᠡ 丁。', 'pronunciation_extra': '',
            },
            {
                'id': 'e3', 'mongolian': 'ᠢ', 'transliteration': 'i',
                'definition': '戊。', 'pronunciation_extra': '',
            },
        ]
        (assets / 'dictionary.json').write_text(json.dumps(raw_rows, ensure_ascii=False), encoding='utf-8')
        (assets / 'supplemental-entries.json').write_text('[]', encoding='utf-8')
        (assets / 'headword-corrections.json').write_text('[]', encoding='utf-8')
        def_corr = [{
            'id': 'e1', 'mongolian': 'ᠠ', 'transliteration': 'a',
            'original': '①甲：ᠠ 乙 ②旧二。', 'definition': '①旧译：ᠠ 乙 ②旧二。', 'note': 'prev',
        }]
        (assets / 'definition-corrections.json').write_text(json.dumps(def_corr, ensure_ascii=False), encoding='utf-8')
        (assets / 'cyrillic-corrections.json').write_text('[]', encoding='utf-8')
        (assets / 'cyrillic-additions.json').write_text(json.dumps([
            {'id': 'e2', 'mongolian': 'ᠡ', 'transliteration': 'e', 'cyrillic': 'буруу'},
        ], ensure_ascii=False), encoding='utf-8')

        # Prior archive where "note" happens to appear before "definition" and contains substring trickiness
        (review / 'definition-corrections-099.json').write_text(json.dumps([
            {'id': 'e1', 'note': 'prev "definition"', 'definition': '①旧译：ᠠ 乙 ②旧二。', 'original': '①甲：ᠠ 乙 ②旧二。', 'transliteration': 'a', 'mongolian': 'ᠠ'},
        ], ensure_ascii=False), encoding='utf-8')
        (review / 'cyrillic-099.json').write_text(json.dumps([
            {'id': 'e2', 'mongolian': 'ᠡ', 'transliteration': 'e', 'cyrillic': 'буруу'},
        ], ensure_ascii=False), encoding='utf-8')

        db = sqlite3.connect(assets / 'dictionary.db')
        db.execute('CREATE TABLE entries(pos INTEGER PRIMARY KEY, id TEXT UNIQUE, payload TEXT)')
        db.execute('INSERT INTO entries VALUES (0, ?, ?)', ('e1', json.dumps({**raw_rows[0], 'resolved_definition': '①旧译：ᠠ 乙 ②旧二。'}, ensure_ascii=False)))
        db.execute('INSERT INTO entries VALUES (1, ?, ?)', ('e2', json.dumps({**raw_rows[1], 'pronunciation_extra': 'буруу'}, ensure_ascii=False)))
        db.execute('INSERT INTO entries VALUES (2, ?, ?)', ('e3', json.dumps(raw_rows[2], ensure_ascii=False)))
        db.commit()
        db.close()
        return assets, review, out

    def test_definition_validation_dry_run_and_archive_sync(self):
        with tempfile.TemporaryDirectory() as tmp:
            assets, review, out = self._fixture(Path(tmp))
            session = ob.OverlayBatchSession(assets_dir=assets, review_dir=review)

            # Reject changed Mongolian token when allow_mongolian_edit=False
            with self.assertRaises(ValueError):
                session.apply_definitions([ob.DefinitionEdit('e1', '①新译：ᠡ 乙 ②旧二。', 'bad')], dry_run=True)
            # Reject raw Cyrillic leak in Chinese gloss
            with self.assertRaises(ValueError):
                session.apply_definitions([ob.DefinitionEdit('e3', '戊 савдаг。', 'bad')], dry_run=True)

            # Reload fresh session after dry_run/validation failures and apply valid edits
            session = ob.OverlayBatchSession(assets_dir=assets, review_dir=review)
            res = session.apply_definitions([
                ob.DefinitionEdit('e1', '①新译：ᠠ 乙 ②旧二。', 'batch-110'),
                ob.DefinitionEdit('e3', '改戊。', 'batch-110'),
            ], batch_archive=review / 'definition-corrections-110.json', out_dir=out)

            self.assertEqual(res['changed'], 2)
            self.assertTrue((out / 'before/definition-corrections.json').is_file())
            self.assertTrue((out / 'changes.csv').is_file())

            # Verify JSON archive synced properly by ID despite reversed keys and substring in note
            arch99 = json.loads((review / 'definition-corrections-099.json').read_text(encoding='utf-8'))
            self.assertEqual(arch99[0]['definition'], '①新译：ᠠ 乙 ②旧二。')
            self.assertEqual(arch99[0]['note'], 'prev；batch-110')
            arch110 = json.loads((review / 'definition-corrections-110.json').read_text(encoding='utf-8'))
            self.assertEqual(len(arch110), 2)

    def test_cyrillic_routing_base_in_place_add_and_new_gap(self):
        with tempfile.TemporaryDirectory() as tmp:
            assets, review, out = self._fixture(Path(tmp))
            session = ob.OverlayBatchSession(assets_dir=assets, review_dir=review)

            with self.assertRaises(ValueError):
                session.apply_cyrillic([ob.CyrillicEdit('e1', 'bad latin', 'fail')], dry_run=True)

            session = ob.OverlayBatchSession(assets_dir=assets, review_dir=review)
            res = session.apply_cyrillic([
                ob.CyrillicEdit('e1', 'шинэ', 'fix-base', expected_from='хуучин'),
                ob.CyrillicEdit('e2', 'зөв', 'fix-add', expected_from='буруу'),
                ob.CyrillicEdit('e3', 'нэмэх', 'new-gap', expected_from=''),
            ], corr_archive=review / 'cyrillic-corrections-110.json', add_archive=review / 'cyrillic-110.json', out_dir=out)

            self.assertEqual(res['changed'], 3)
            self.assertEqual(res['new_corrections'], 1)
            self.assertEqual(res['in_place_additions'], 1)
            self.assertEqual(res['new_additions'], 1)
            adds = {r['id']: r['cyrillic'] for r in json.loads((assets / 'cyrillic-additions.json').read_text(encoding='utf-8'))}
            self.assertEqual(adds, {'e2': 'зөв', 'e3': 'нэмэх'})
            arch_add = json.loads((review / 'cyrillic-099.json').read_text(encoding='utf-8'))
            self.assertEqual(arch_add[0]['cyrillic'], 'зөв')

    def test_headword_pronunciation_and_definition_translit_sync(self):
        with tempfile.TemporaryDirectory() as tmp:
            assets, review, out = self._fixture(Path(tmp))
            (assets / 'pronunciation-corrections.json').write_text('[]', encoding='utf-8')
            cc_rec = [{'id': 'e1', 'mongolian': 'ᠠ', 'transliteration': 'a', 'from': 'хуучин', 'to': 'шинэ'}]
            (assets / 'cyrillic-corrections.json').write_text(json.dumps(cc_rec, ensure_ascii=False), encoding='utf-8')
            (review / 'cyrillic-corrections-099.json').write_text(json.dumps(cc_rec, ensure_ascii=False), encoding='utf-8')
            session = ob.OverlayBatchSession(assets_dir=assets, review_dir=review)
            res = session.apply_headwords_and_pronunciations(
                hw_edits=[
                    ob.HeadwordEdit('e1', 'ᠠ', 'aNew', note='hw-110', confirmed_by='user', confirmed_date='2026-12-23'),
                    ob.HeadwordEdit('e2', 'ᠡ', 'eNew', note='hw-110', confirmed_by='user', confirmed_date='2026-12-23'),
                ],
                pron_edits=[ob.PronunciationEdit('e1', 'ɑ', 'single-ipa', expected_from='')],
                hw_archive=review / 'hw-110.json',
                pron_archive=review / 'pron-110.json',
                out_dir=out,
            )
            self.assertEqual(res['headwords'], 2)
            self.assertEqual(res['pronunciations'], 1)
            defs = json.loads((assets / 'definition-corrections.json').read_text(encoding='utf-8'))
            self.assertEqual(defs[0]['transliteration'], 'aNew')
            cyrs = json.loads((assets / 'cyrillic-corrections.json').read_text(encoding='utf-8'))
            self.assertEqual(cyrs[0]['transliteration'], 'aNew')
            adds = json.loads((assets / 'cyrillic-additions.json').read_text(encoding='utf-8'))
            self.assertEqual(adds[0]['transliteration'], 'eNew')
            arch99 = json.loads((review / 'definition-corrections-099.json').read_text(encoding='utf-8'))
            self.assertEqual(arch99[0]['transliteration'], 'aNew')
            arch_c99 = json.loads((review / 'cyrillic-corrections-099.json').read_text(encoding='utf-8'))
            self.assertEqual(arch_c99[0]['transliteration'], 'aNew')
            arch_a99 = json.loads((review / 'cyrillic-099.json').read_text(encoding='utf-8'))
            self.assertEqual(arch_a99[0]['transliteration'], 'eNew')
            prons = json.loads((assets / 'pronunciation-corrections.json').read_text(encoding='utf-8'))
            self.assertEqual(prons[0]['to'], 'ɑ')
            self.assertEqual(prons[0]['from'], '')
            self.assertTrue((out / 'headword-changes.csv').is_file())
            self.assertTrue((out / 'pronunciation-changes.csv').is_file())

    def test_build_dictionary_db_applies_pronunciation_when_key_missing(self):
        with tempfile.TemporaryDirectory() as tmp:
            import build_dictionary_db as bdb
            root = Path(tmp)
            assets = root / 'app/src/main/assets'
            assets.mkdir(parents=True)
            # Raw entry omits the 'pronunciation' key completely (like G2b cross-ref entries)
            (assets / 'dictionary.json').write_text(json.dumps([
                {'id': 'p1', 'mongolian': 'ᠪᠦᠰᠡ', 'transliteration': 'bUse～bOse', 'definition': '⇒ ᠪᠦᠰᠡ(᠊ᠨ)'}
            ], ensure_ascii=False), encoding='utf-8')
            for name in (
                'supplemental-entries.json', 'headword-corrections.json', 'cyrillic-additions.json',
                'cyrillic-corrections.json', 'reference-resolutions.json', 'definition-corrections.json',
                'optional-n-aliases.json', 'optional-n-forms.json', 'ui-en.json', 'input-guide.json',
            ):
                (assets / name).write_text('[]' if name != 'optional-n-forms.json' else '{}', encoding='utf-8')
            (assets / 'dictionary-db-version.txt').write_text('0\n', encoding='utf-8')
            (assets / 'pronunciation-corrections.json').write_text(json.dumps([
                {'id': 'p1', 'transliteration': 'bUse～bOse', 'from': '', 'to': 'bus', 'reason': 'add-ipa'}
            ], ensure_ascii=False), encoding='utf-8')
            orig_root, orig_assets = bdb.ROOT, bdb.ASSETS
            try:
                bdb.ROOT, bdb.ASSETS = root, assets
                bdb.build()
            finally:
                bdb.ROOT, bdb.ASSETS = orig_root, orig_assets
            db = sqlite3.connect(assets / 'dictionary.db')
            try:
                row = json.loads(db.execute('SELECT payload FROM entries WHERE id=?', ('p1',)).fetchone()[0])
                self.assertEqual(row['pronunciation'], 'bus')
            finally:
                db.close()


if __name__ == '__main__':
    unittest.main()
