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

    def test_batch_015_two_word_overlay(self):
        from review_dictionary import ASSETS
        additions = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        batch015 = json.loads((OUT / 'cyrillic-015.json').read_text())
        self.assertEqual(len(batch015), 63)
        self.assertEqual(len({r['id'] for r in batch015}), 63)
        for item in batch015:
            self.assertEqual(additions[item['id']], item)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertTrue(item['source'].startswith('https://mongoltoli.mn/'))
        corrections = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        senses010 = json.loads((OUT / 'definition-senses-010.json').read_text())
        self.assertEqual(len(senses010), 7)
        for item in senses010:
            self.assertEqual(corrections[item['id']]['definition'], item['definition'])
            self.assertEqual(corrections[item['id']]['original'], item['original'])
            self.assertIn('〈蒙古国〉', item['definition'])

    def test_batch_017_two_word_overlay_and_qoyar_ipa(self):
        from review_dictionary import ASSETS
        additions = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        batch017 = json.loads((OUT / 'cyrillic-017.json').read_text())
        self.assertEqual(len(batch017), 155)
        self.assertEqual(len({r['id'] for r in batch017}), 155)
        soil_id = 'entry-2670dc5e-73a5-5333-ab56-7a2189e1cd4c'
        self.assertNotIn(soil_id, {r['id'] for r in batch017})
        self.assertEqual(additions[soil_id]['cyrillic'], 'хар хөрс')
        self.assertEqual(additions[soil_id]['source'], 'https://mongoltoli.mn/dictionary/detail/105958')
        heads = {r['id']: r for r in json.loads((ASSETS / 'headword-corrections.json').read_text())}
        self.assertEqual(heads[soil_id]['transliteration'], 'qar_a kOrOsO')
        for item in batch017:
            self.assertEqual(additions[item['id']], item)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertTrue(item['source'].startswith('https://mongoltoli.mn/'))
        pron = {r['id']: r for r in json.loads((ASSETS / 'pronunciation-corrections.json').read_text())}
        qoyar = pron['entry-e03717ac-2945-519d-bb56-7456e7198480']
        self.assertEqual(qoyar['transliteration'], 'qoyar')
        self.assertEqual(qoyar['to'], 'x\u0254j\u0254\u0306r')
        corrections = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        senses011 = json.loads((OUT / 'definition-senses-011.json').read_text())
        self.assertEqual(len(senses011), 8)
        for item in senses011:
            self.assertEqual(corrections[item['id']]['definition'], item['definition'])
            self.assertEqual(corrections[item['id']]['original'], item['original'])

    def test_batch_019_two_word_overlay(self):
        from review_dictionary import ASSETS
        additions = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        batch019 = json.loads((OUT / 'cyrillic-019.json').read_text())
        self.assertEqual(len(batch019), 200)
        self.assertEqual(len({r['id'] for r in batch019}), 200)
        for item in batch019:
            self.assertEqual(additions[item['id']], item)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertTrue(item['source'].startswith('https://mongoltoli.mn/'))

    def test_batch_020_two_word_overlay(self):
        from review_dictionary import ASSETS
        additions = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        batch020 = json.loads((OUT / 'cyrillic-020.json').read_text())
        self.assertEqual(len(batch020), 299)
        self.assertEqual(len({r['id'] for r in batch020}), 299)
        self.assertEqual(additions['entry-19bc1a35-9cc3-5a61-9072-00a385a1cf2d']['cyrillic'], 'хувь заяа')
        self.assertNotIn('entry-522f8463-0b61-5cad-8000-ffd39e6627f0', additions)
        for item in batch020:
            self.assertEqual(additions[item['id']], item)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertTrue(item['source'].startswith('https://mongoltoli.mn/'))

    def test_batch_021_two_word_overlay(self):
        from review_dictionary import ASSETS
        additions = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        batch021 = json.loads((OUT / 'cyrillic-021.json').read_text())
        self.assertEqual(len(batch021), 249)
        self.assertEqual(len({r['id'] for r in batch021}), 249)
        self.assertNotIn('entry-a8ec3952-b478-562b-b300-2a568e9d2659', additions)
        for item in batch021:
            self.assertEqual(additions[item['id']], item)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertTrue(item['source'].startswith('https://mongoltoli.mn/'))

    def test_batch_022_two_word_overlay(self):
        from review_dictionary import ASSETS
        additions = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        batch022 = json.loads((OUT / 'cyrillic-022.json').read_text())
        self.assertEqual(len(batch022), 222)
        self.assertEqual(len({r['id'] for r in batch022}), 222)
        self.assertTrue(additions['entry-e0e0399f-ddef-589d-bab7-06c1efa8cf48']['source'].endswith('/51613'))
        for item in batch022:
            self.assertEqual(additions[item['id']], item)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertTrue(item['source'].startswith('https://mongoltoli.mn/'))

    def test_batch_023_regional_senses(self):
        from review_dictionary import ASSETS
        corrections = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        senses012 = json.loads((OUT / 'definition-senses-012.json').read_text())
        self.assertEqual(len(senses012), 37)
        self.assertEqual(len({r['id'] for r in senses012}), 37)
        for item in senses012:
            self.assertEqual(corrections[item['id']]['definition'], item['definition'])
            self.assertEqual(corrections[item['id']]['original'], item['original'])
        for held_id in [
            'entry-44232340-ec53-5f13-84ee-dd387546fd34',
            'entry-36d32ad6-4de4-50c9-a411-ebab43b6b160',
            'entry-56e3da09-bfdf-542c-a2ec-b35104ad7d5f',
            'entry-38d43300-f665-5a75-89fc-aa95caa1cfc5',
            'entry-93fcc442-972f-5334-bda4-ddc4f14f7e38',
            'entry-4b5c2f02-e0c2-50b9-a563-d092d1e5a195',
        ]:
            self.assertNotIn(held_id, corrections)

    def test_batch_024_tier2_two_word_overlay(self):
        from review_dictionary import ASSETS
        additions = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        batch024 = json.loads((OUT / 'cyrillic-024.json').read_text())
        self.assertEqual(len(batch024), 298)
        self.assertEqual(len({r['id'] for r in batch024}), 298)
        self.assertNotIn('entry-a7d84a9e-4fbd-5bfa-8dcc-a0f192ad9a15', additions)
        self.assertNotIn('entry-8a9439f5-c885-50ce-a589-8db432692597', additions)
        self.assertEqual(additions['entry-f48ce091-e76b-5a81-a4c5-a5fdf95455fc']['cyrillic'], 'амь бүтэх')
        for item in batch024:
            self.assertEqual(additions[item['id']], item)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertTrue(item['source'].startswith('https://mongoltoli.mn/'))

    def test_batch_025_tier2_two_word_overlay(self):
        from review_dictionary import ASSETS
        additions = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        batch025 = json.loads((OUT / 'cyrillic-025.json').read_text())
        self.assertEqual(len(batch025), 299)
        self.assertEqual(len({r['id'] for r in batch025}), 299)
        self.assertNotIn('entry-1229253c-fd20-56c7-b7b4-4f0130c40b53', additions)
        self.assertEqual(additions['entry-27542611-2132-5165-bff6-06de7400096d']['cyrillic'], 'Баруун Европ')
        self.assertEqual(additions['entry-532ce57e-7239-50ef-8b00-3d2eaa4b9526']['cyrillic'], 'Дундад Ази')
        self.assertEqual(additions['entry-890ac839-a76f-59c1-b496-459ebc5f6a8f']['cyrillic'], 'Дээд Монгол')
        for item in batch025:
            self.assertEqual(additions[item['id']], item)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertTrue(item['source'].startswith('https://mongoltoli.mn/'))

    def test_batch_026_tier2_two_word_overlay(self):
        from review_dictionary import ASSETS
        additions = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        batch026 = json.loads((OUT / 'cyrillic-026.json').read_text())
        self.assertEqual(len(batch026), 299)
        self.assertEqual(len({r['id'] for r in batch026}), 299)
        self.assertNotIn('entry-02529099-cebe-5633-b9b1-cfa142fe8cd9', additions)
        self.assertEqual(additions['entry-2a4f2bbb-ea8c-5652-ab60-3edbfe4924f1']['cyrillic'], 'сааль тавих')
        self.assertTrue(additions['entry-0431de7d-a7d1-5bc6-9fee-23bbd3bc7e21']['source'].endswith('/45618'))
        for item in batch026:
            self.assertEqual(additions[item['id']], item)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertTrue(item['source'].startswith('https://mongoltoli.mn/'))

    def test_batch_027_tier2_two_word_overlay(self):
        from review_dictionary import ASSETS
        additions = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        batch027 = json.loads((OUT / 'cyrillic-027.json').read_text())
        self.assertEqual(len(batch027), 300)
        self.assertEqual(len({r['id'] for r in batch027}), 300)
        self.assertEqual(additions['entry-df7b0446-7919-5540-9dd2-d8711fa6439d']['cyrillic'], 'Сэцэн хан')
        for item in batch027:
            self.assertEqual(additions[item['id']], item)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertTrue(item['source'].startswith('https://mongoltoli.mn/'))

    def test_batch_028_regional_senses(self):
        from review_dictionary import ASSETS
        corrections = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        senses013 = json.loads((OUT / 'definition-senses-013.json').read_text())
        self.assertEqual(len(senses013), 39)
        self.assertEqual(len({r['id'] for r in senses013}), 39)
        self.assertIn('\u180e', corrections['entry-2a634fa4-e12f-5594-a03d-060f0187dd5e']['definition'])
        for item in senses013:
            self.assertEqual(corrections[item['id']]['definition'], item['definition'])
            self.assertEqual(corrections[item['id']]['original'], item['original'])
        for held_id in [
            'entry-75016701-0e97-5713-b537-0243ad0112aa',
            'entry-e8f653ac-aa30-51e2-bfdc-8778b080f6c2',
            'entry-e58cd393-9e16-5831-a521-f3b23af73031',
            'entry-161ed3a8-e80c-5827-821b-60fb0927385b',
            'entry-99b9311c-4091-5877-ae12-f97620c62ddd',
        ]:
            self.assertNotIn(held_id, corrections)

    def test_batches_029_to_031_tier2_completion(self):
        from review_dictionary import ASSETS
        additions = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        for bnum, count in [('029', 298), ('030', 298), ('031', 284)]:
            batch = json.loads((OUT / f'cyrillic-{bnum}.json').read_text())
            self.assertEqual(len(batch), count)
            self.assertEqual(len({r['id'] for r in batch}), count)
            for item in batch:
                self.assertEqual(additions[item['id']], item)
                self.assertEqual(len(item['cyrillic'].split()), 2)
                self.assertNotIn('-', item['transliteration'])
                self.assertNotIn('\u202f', item['mongolian'])
                self.assertTrue(item['source'].startswith('https://mongoltoli.mn/'))
                self.assertNotEqual(item['id'], 'entry-662baac4-91cc-5c1a-a935-5e3a2958fd30')
        phrase = additions['entry-662baac4-91cc-5c1a-a935-5e3a2958fd30']
        self.assertEqual(phrase['cyrillic'], 'хөнгөн пулемёт')
        self.assertEqual(phrase['source'], 'https://mongoltoli.mn/dictionary/detail/112864')
        for excl_id in [
            'entry-927e34e9-9dd1-51b2-8d64-e09228bb7464',
            'entry-f1e6dc96-e76c-5b78-af12-c8287b660d25',
            'entry-813bc116-8fa5-5a07-88d6-0b602f968932',
        ]:
            self.assertNotIn(excl_id, additions)
        self.assertEqual(additions['entry-287d8fe7-7035-5d15-b46a-875eb22694d6']['cyrillic'], 'Халх Монгол')
        self.assertEqual(additions['entry-5500daa7-9c30-5d0b-b959-218feed06763']['cyrillic'], 'Цагаан Монгол')
        self.assertEqual(additions['entry-3c8629ab-a9d0-51ae-b4a3-be62d8674615']['cyrillic'], 'Өвөр Монгол')

    def test_batch_032_regional_senses(self):
        from review_dictionary import ASSETS
        corrections = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        senses014 = json.loads((OUT / 'definition-senses-014.json').read_text())
        self.assertEqual(len(senses014), 24)
        self.assertEqual(len({r['id'] for r in senses014}), 24)
        for item in senses014:
            self.assertEqual(corrections[item['id']]['definition'], item['definition'])
            self.assertEqual(corrections[item['id']]['original'], item['original'])
        self.assertNotIn('entry-0ac5a85c-8e1b-5b79-af3b-a31a084e5256', corrections)

    def test_batch_033_spelling_decisions(self):
        from review_dictionary import ASSETS
        overlay = json.loads((ASSETS / 'cyrillic-additions.json').read_text())
        additions = {item['id']: item for item in overlay}
        self.assertEqual(len(additions), len(overlay))
        applied = json.loads((OUT / 'cyrillic-033.json').read_text())
        held = json.loads((OUT / 'held-033.json').read_text())
        self.assertEqual((len(applied), len(held)), (100, 50))
        self.assertEqual(len({item['id'] for item in applied + held}), 150)
        for item in applied:
            self.assertEqual(additions[item['id']], item)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertEqual(len(item['mongolian'].split()), 2)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertRegex(item['source'], r'^https://mongoltoli\.mn/dictionary/detail/[0-9]+$')
        for item in held:
            self.assertEqual(item['review_status'], 'hold')
            self.assertTrue(item['reason'])
            self.assertNotIn(item['id'], additions)
        self.assertEqual(sum(item['cyrillic'] == 'от орох' for item in held), 2)

    def test_multi_title_partition(self):
        import sqlite3
        from review_multi_titles import partition
        db = sqlite3.connect(':memory:')
        self.addCleanup(db.close)
        db.execute('CREATE TABLE gloss(id INTEGER, word TEXT, text TEXT)')
        db.executemany('INSERT INTO gloss VALUES(?,?,?)', [(7,'авьяас чадвар','x'), (9,'авьяас чадвар','x')])
        row = dict(id='a', mongolian='ᠠᠪᠢᠶᠠᠰ ᠴᠢᠳᠠᠪᠤᠷᠢ', transliteration='abiyas cidaburi',
                   definition='才能，才干。')
        item = dict(row, freq='0', toli_id='7', toli_hits='2', cyrillic='авьяас чадвар',
                    orig_def=row['definition'], page='19b')
        def grouped(entries, excluded=()):
            return list(partition([item], entries, db, excluded))
        result = grouped([row])
        self.assertEqual((result[0][0], result[0][6]), ('same','7 9'))
        self.assertEqual(grouped([row], {'a'}), [])
        self.assertEqual(grouped([dict(row, pronunciation_extra='авьяас чадвар')]), [])
        db.execute("UPDATE gloss SET text='y' WHERE id=9")
        self.assertEqual(grouped([row])[0][0], 'different')
        self.assertEqual(grouped([row,dict(row,id='b')])[0][0], 'ambiguous')
        with self.assertRaises(ValueError):
            grouped([dict(row,definition='changed')])

    def test_batches_034_035_036_cyrillic_overlays(self):
        from review_dictionary import ASSETS
        overlay = json.loads((ASSETS / 'cyrillic-additions.json').read_text())
        additions = {item['id']: item for item in overlay}
        self.assertEqual(len(additions), len(overlay))

        b034 = json.loads((OUT / 'cyrillic-034.json').read_text())
        self.assertEqual(len(b034), 59)
        for item in b034:
            self.assertEqual(additions[item['id']], item)
            self.assertNotIn(' ', item['mongolian'])
            self.assertNotIn(' ', item['cyrillic'])
        self.assertNotIn('entry-00748550-86fd-5968-b458-1b2c2941e0c4', additions)
        self.assertNotIn('entry-205c8979-82b0-5116-970b-96eaf5f02ef3', additions)
        self.assertEqual(additions['entry-92e79e6c-804f-5dc6-83d2-82528604ef9c']['cyrillic'], 'гэг')
        self.assertEqual(additions['entry-535c3ab6-105b-5624-ad6b-7af89cbd29d9']['cyrillic'], 'дацан')

        b035 = json.loads((OUT / 'cyrillic-035.json').read_text())
        self.assertEqual(len(b035), 84)
        for item in b035:
            self.assertEqual(additions[item['id']], item)
            self.assertGreaterEqual(len(item['mongolian'].split()), 3)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertRegex(item['source'], r'^https://mongoltoli\.mn/dictionary/detail/[0-9]+$')
        self.assertEqual(additions['entry-953d1853-779e-5944-82de-912f4b063b2d']['cyrillic'], 'Умард мөсөн далай')

        b036 = json.loads((OUT / 'cyrillic-036.json').read_text())
        self.assertEqual(len(b036), 300)
        for item in b036:
            self.assertEqual(additions[item['id']], item)
            self.assertEqual(len(item['mongolian'].split()), 2)
            self.assertEqual(len(item['cyrillic'].split()), 2)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertRegex(item['source'], r'^https://mongoltoli\.mn/dictionary/detail/[0-9]+$')
        self.assertNotIn('entry-fa379d46-b8d5-5ef9-895b-e41dea65cd35', additions)
        self.assertEqual(additions['entry-2cf7d8bc-4bce-5933-bd5b-c42e9d92cbeb']['cyrillic'], 'барс цаг')

    def test_batch_037_regional_senses(self):
        from review_dictionary import ASSETS
        corrections = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        senses015 = json.loads((OUT / 'definition-senses-015.json').read_text())
        self.assertEqual(len(senses015), 31)
        self.assertEqual(len({r['id'] for r in senses015}), 31)
        for item in senses015:
            self.assertEqual(corrections[item['id']]['definition'], item['definition'])
            self.assertEqual(corrections[item['id']]['original'], item['original'])
        self.assertNotIn('entry-587be4c6-36bd-5bb5-bd5f-ac0f5ff51801', corrections)
        self.assertNotIn('参见附录', corrections['entry-2431b755-2e00-5c87-8e34-d6a4954c9254']['definition'])

    def test_batches_038_to_041_tier2_multi_completion(self):
        from review_dictionary import ASSETS
        overlay = json.loads((ASSETS / 'cyrillic-additions.json').read_text())
        additions = {item['id']: item for item in overlay}
        self.assertEqual(len(additions), len(overlay))
        held_ids = {item['id'] for item in json.loads((OUT / 'held-033.json').read_text())}
        for bnum, count in [('038', 300), ('039', 300), ('040', 300), ('041', 259)]:
            batch = json.loads((OUT / f'cyrillic-{bnum}.json').read_text())
            self.assertEqual(len(batch), count)
            self.assertEqual(len({r['id'] for r in batch}), count)
            for item in batch:
                self.assertEqual(additions[item['id']], item)
                self.assertNotIn(item['id'], held_ids)
                self.assertEqual(len(item['cyrillic'].split()), 2)
                self.assertNotIn('-', item['transliteration'])
                self.assertNotIn('\u202f', item['mongolian'])
                self.assertRegex(item['source'], r'^https://mongoltoli\.mn/dictionary/detail/[0-9]+$')
        for excl_id in [
            'entry-b2431b89-8502-5ac4-a3ac-ac9b10cdaae1',
            'entry-3d12796b-e752-5715-815c-a88a44a37f39',
            'entry-e4cc4619-ea2d-5e29-87a8-954d85651766',
        ]:
            self.assertNotIn(excl_id, additions)
        self.assertEqual(additions['entry-d3250efc-1c1d-5605-92c4-b3c89c13a2d0']['cyrillic'], 'Европ тив')

    def test_batch_042_regional_senses(self):
        from review_dictionary import ASSETS
        corrections = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        senses016 = json.loads((OUT / 'definition-senses-016.json').read_text())
        self.assertEqual(len(senses016), 30)
        self.assertEqual(len({r['id'] for r in senses016}), 30)
        for item in senses016:
            self.assertEqual(corrections[item['id']]['definition'], item['definition'])
            self.assertEqual(corrections[item['id']]['original'], item['original'])
        self.assertIn('\u180e', corrections['entry-d0dd02dd-823c-5eef-b119-0038e39e97b5']['definition'])

    def test_batches_043_to_048_tier3a_toli_prose_completion(self):
        from review_dictionary import ASSETS
        overlay = json.loads((ASSETS / 'cyrillic-additions.json').read_text())
        additions = {item['id']: item for item in overlay}
        self.assertEqual(len(additions), len(overlay))
        held_ids = {item['id'] for item in json.loads((OUT / 'held-033.json').read_text())}
        for bnum, count in [('043', 300), ('044', 300), ('045', 300), ('046', 300), ('047', 300), ('048', 357)]:
            batch = json.loads((OUT / f'cyrillic-{bnum}.json').read_text())
            self.assertEqual(len(batch), count)
            self.assertEqual(len({r['id'] for r in batch}), count)
            for item in batch:
                self.assertEqual(additions[item['id']], item)
                self.assertNotIn(item['id'], held_ids)
                self.assertEqual(len(item['cyrillic'].split()), 2)
                self.assertNotIn('-', item['transliteration'])
                self.assertNotIn('\u202f', item['mongolian'])
                self.assertRegex(item['source'], r'^https://mongoltoli\.mn/dictionary/detail/[0-9]+$')
        self.assertNotIn('entry-0ad15bad-9951-5469-acb6-027a272db66a', additions)
        for eid, expected in [
            ('entry-09862e0f-037b-5bb0-a25b-71402058a467', 'Ази тив'),
            ('entry-c5b48645-f19d-5610-9b84-8acde3a47f24', 'Алс Дорнод'),
            ('entry-806cb710-11f2-58d2-bd9a-50778c062044', 'Ар Монгол'),
            ('entry-85394401-23a7-5f8b-bde5-7a547b7f49a7', 'Сүмбэр уул'),
        ]:
            self.assertEqual(additions[eid]['cyrillic'], expected)

    def test_batch_049_tier3a_3to4_word_toli_prose(self):
        from review_dictionary import ASSETS
        overlay = json.loads((ASSETS / 'cyrillic-additions.json').read_text())
        additions = {item['id']: item for item in overlay}
        self.assertEqual(len(additions), len(overlay))
        held_ids = {item['id'] for item in json.loads((OUT / 'held-033.json').read_text())}
        batch = json.loads((OUT / 'cyrillic-049.json').read_text())
        self.assertEqual(len(batch), 54)
        self.assertEqual(len({r['id'] for r in batch}), 54)
        for item in batch:
            self.assertEqual(additions[item['id']], item)
            self.assertNotIn(item['id'], held_ids)
            self.assertIn(len(item['cyrillic'].split()), (3, 4))
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertRegex(item['source'], r'^https://mongoltoli\.mn/dictionary/detail/[0-9]+$')
        self.assertEqual(additions['entry-ab1e6781-058d-5112-aebe-b5240d6b33b6']['cyrillic'], 'Бүгд найрамдах нам')
        self.assertEqual(additions['entry-1a515487-38bf-5b82-ad41-3d43a8db2fad']['cyrillic'], 'Цагаан Дар эх')

    def test_batches_050_to_059_tier3b1_zero_hidden_n_composition(self):
        from review_dictionary import ASSETS
        overlay = json.loads((ASSETS / 'cyrillic-additions.json').read_text())
        additions = {item['id']: item for item in overlay}
        self.assertEqual(len(additions), len(overlay))
        held_ids = {item['id'] for item in json.loads((OUT / 'held-033.json').read_text())}
        expected_counts = [
            ('050', 500), ('051', 500), ('052', 500), ('053', 500), ('054', 500),
            ('055', 500), ('056', 500), ('057', 500), ('058', 500), ('059', 390),
        ]
        total = 0
        for bnum, count in expected_counts:
            batch = json.loads((OUT / f'cyrillic-{bnum}.json').read_text())
            self.assertEqual(len(batch), count)
            self.assertEqual(len({r['id'] for r in batch}), count)
            total += count
            for item in batch:
                self.assertEqual(additions[item['id']], item)
                self.assertNotIn(item['id'], held_ids)
                self.assertEqual(len(item['cyrillic'].split()), 2)
                self.assertNotIn('-', item['transliteration'])
                self.assertNotIn('\u202f', item['mongolian'])
                self.assertEqual(item['source'], 'toli_verified_component_composition_2026-12-17')
                # This phrase was subsequently attested as a whole in batch 097.
                self.assertNotEqual(item['id'], 'entry-62773cb4-0180-55ce-b4b6-9b040fcabae5')
        phrase = additions['entry-62773cb4-0180-55ce-b4b6-9b040fcabae5']
        self.assertEqual(phrase['cyrillic'], 'анхан шат')
        self.assertEqual(phrase['source'], 'https://mongoltoli.mn/dictionary/detail/130948')
        self.assertEqual(total, 4890)
        for excl_id in [
            'entry-2d8f2470-e624-55bd-a3bc-544fb66b2798',
            'entry-afd450bf-bf41-5242-9a4a-fc4c26a33830',
            'entry-1a87ad54-2dc4-5a60-ae52-37f040baa914',
            'entry-3927d8ca-cfef-56ea-bf1e-7e9b00969769',
            'entry-0458b214-c92b-5759-b46d-8c93a6291d6d',
        ]:
            self.assertNotIn(excl_id, additions)
        # Entries excluded in 050-059 due to upstream component bugs were later unlocked cleanly after Batch 060-061 fixes
        for eid, expected_fixed in [
            ('entry-eeaedfa2-a0bf-50c6-8a91-2658ba435088', 'долш долоолгох'),
            ('entry-6dceb597-0409-50fc-aa2b-bb5a3c4eefb4', 'ороомол чий'),
            ('entry-4637e93f-36c9-5605-8d4a-ac4817d676cc', 'эвхмэл чий'),
            ('entry-7743e51a-4b41-5bc8-8ab1-8f60c521d1bd', 'цээлбэр тавих'),
            ('entry-d4bd5a68-8188-5cb9-bc33-466ede7a579a', 'Жанжу өөдөн'),
        ]:
            self.assertEqual(additions[eid]['cyrillic'], expected_fixed)
        for eid, expected in [
            ('entry-2cde0780-b9fd-53f5-9a4f-19c4c4e09bcc', 'анагаах ухаан'),
            ('entry-34492ddc-2638-5435-8389-81c9fa8a023a', 'зарга мэдүүлэх'),
            ('entry-bdcd20a4-bc19-5f16-8b70-bf3e07bc4da2', 'юм бодох'),
            ('entry-715f7864-ee0c-532c-a7fb-776953fd6ef7', 'номхон дөлгөөн'),
            ('entry-051536da-f80f-5056-ab7b-e6fd840cafbb', 'Тайвань арал'),
            ('entry-7d5a27c2-c918-5942-851a-2eabfb22976d', 'Хөх мөрөн'),
            ('entry-22c170fa-3f45-5aaf-9ae8-47e38fe6a341', 'Хатан гол'),
        ]:
            self.assertEqual(additions[eid]['cyrillic'], expected)

    def test_batch_060_cyrillic_and_pronunciation_corrections(self):
        import sqlite3
        from review_dictionary import ASSETS
        cyr_corr = json.loads((ASSETS / 'cyrillic-corrections.json').read_text())
        self.assertGreaterEqual(len(cyr_corr), 87)
        self.assertEqual(len({r['id'] for r in cyr_corr}), len(cyr_corr))
        self.assertNotIn('entry-aaa7453b-c140-5e7d-b1a5-35568cb0a2fc', {r['id'] for r in cyr_corr})
        pron_corr = {r['id']: r for r in json.loads((ASSETS / 'pronunciation-corrections.json').read_text())}
        # Converged to single IPA 'nʊm' in Batch 110 after printed dictionary check.
        self.assertEqual(pron_corr['entry-74dfec07-5b10-5530-9676-ccc2589b89e8']['to'], 'nʊm')
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for item in cyr_corr:
                row = db.execute('SELECT payload FROM entries WHERE id=?', (item['id'],)).fetchone()
                self.assertIsNotNone(row)
                payload = json.loads(row[0])
                self.assertEqual(payload['pronunciation_extra'], item['to'])
            # Verify old corrupted OCR/misalignment strings are gone from search_values field=3
            for bad in ('ггэрэлтүүлэг', 'ззуваа', 'ннял', 'шүлэпнин', '¯үхай', 'nɔm'):
                cnt = db.execute('SELECT COUNT(*) FROM search_values WHERE field=3 AND c=?', (bad,)).fetchone()[0]
                self.assertEqual(cnt, 0, f'Corrupted value still indexed: {bad}')
            zargui_ids = {r[0] for r in db.execute(
                'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                ('заргуй',),
            )}
            self.assertNotIn('entry-ea2e38a9-e52b-5b45-b4ec-3085ab0459c5', zargui_ids)
            # Verify corrected entries are indexed
            for good, eid in [
                ('юм(ан)', 'entry-aab5835c-ea67-54ea-8e7c-5e010fb73186'),
                ('зарга', 'entry-ea2e38a9-e52b-5b45-b4ec-3085ab0459c5'),
                ('заяа(н)', 'entry-b246d80e-3192-52da-b8aa-8c9ba3088d17'),
                ('цуглаа(н)', 'entry-ac843ee6-d5ac-515e-a9ac-ebe3044f81c7'),
                ('үхай', 'entry-48339ee1-3a2e-56ed-a3c2-91603d900dea'),
                ('шүлэгчин', 'entry-4d2ebb56-41da-5ae9-8b88-a0c1852cfaf9'),
                ('чий', 'entry-bb970c23-0135-509f-b559-6fc30debe7c7'),
                ('цүүрс', 'entry-1931f112-264f-530b-86e5-41a8028fc3d2'),
                ('чишүй', 'entry-8cee93bc-acb8-5067-bf66-0e4c0e342571'),
                ('цээлбэр', 'entry-0a383124-674b-5984-8beb-ce7acd1ef0f1'),
                ('зөвшөөрлөг', 'entry-1b2aaff1-db91-50aa-855a-734d5b48cab4'),
                ('явлага', 'entry-43682be5-b501-5ac9-8073-6b6a78451d37'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (good,),
                )]
                self.assertIn(eid, hits)
        finally:
            db.close()

    def test_batch_062_high_freq_single_senses(self):
        import sqlite3
        from review_dictionary import ASSETS
        corrections = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        senses017 = json.loads((OUT / 'definition-senses-017.json').read_text())
        self.assertEqual(len(senses017), 40)
        self.assertEqual(len({r['id'] for r in senses017}), 40)
        for item in senses017:
            self.assertEqual(corrections[item['id']]['definition'], item['definition'])
            self.assertEqual(corrections[item['id']]['original'], item['original'])
        # User edited цэцэрлэг to remove 〈蒙古国〉
        self.assertNotIn('〈蒙古国〉', corrections['entry-f6bbdd1a-4a68-5c5a-920c-66eb5638615d']['definition'])
        self.assertIn('幼儿园', corrections['entry-f6bbdd1a-4a68-5c5a-920c-66eb5638615d']['definition'])
        # Verify U+180E preserved in examples
        for eid in (
            'entry-4bae763f-f68e-50a6-9818-8f3e641ca3f4',
            'entry-dfdcfa81-b5d8-5714-a7aa-70b53b361291',
            'entry-7a25360a-3c7a-5c6b-abc6-9478cc0060ea',
        ):
            self.assertIn('\u180e', corrections[eid]['definition'])
        # Verify Chinese search index hits for both regional and pan-Mongolian additions
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for zh, eid in [
                ('幼儿园', 'entry-f6bbdd1a-4a68-5c5a-920c-66eb5638615d'),
                ('市辖区', 'entry-912a80a2-481e-59e2-8170-2b495082fc22'),
                ('养老金', 'entry-1f6682f6-770b-5511-adeb-ae218e957d71'),
                ('法院', 'entry-c5630b91-f01a-5fc4-9dc9-86961736796e'),
                ('视频', 'entry-6c681085-68ed-5985-b868-b26050da8ead'),
                ('广场', 'entry-c1915837-b08b-5606-9543-583c53f0bad8'),
                ('上尉', 'entry-9b8fcabb-fa59-5589-81bf-57e82e45e384'),
                ('暖气', 'entry-63545dcb-9edd-5493-8258-32bafccbeecc'),
                ('银行账户', 'entry-ba13d36e-6733-54eb-8e55-326ba991be3f'),
                ('转账', 'entry-5916e720-d0c2-59d1-9a1f-3c7c46b50f63'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=4 AND sv.c=?',
                    (zh,),
                )]
                self.assertIn(eid, hits, f'Chinese gloss {zh} not indexed for {eid}')
        finally:
            db.close()

    def test_batches_063_to_066_tier3c_and_tier3b_expansion(self):
        from review_dictionary import ASSETS
        overlay = json.loads((ASSETS / 'cyrillic-additions.json').read_text())
        additions = {item['id']: item for item in overlay}
        self.assertEqual(len(additions), len(overlay))
        held_ids = {item['id'] for item in json.loads((OUT / 'held-033.json').read_text())}
        expected = [('063', 592), ('064', 238), ('065', 500), ('066', 447)]
        total = 0
        for bnum, count in expected:
            batch = json.loads((OUT / f'cyrillic-{bnum}.json').read_text())
            self.assertEqual(len(batch), count)
            self.assertEqual(len({r['id'] for r in batch}), count)
            total += count
            for item in batch:
                self.assertEqual(additions[item['id']], item)
                self.assertNotIn(item['id'], held_ids)
                self.assertNotIn('-', item['transliteration'])
                self.assertNotIn('\u202f', item['mongolian'])
        self.assertEqual(total, 1777)
        for eid, expected_cyr in [
            ('entry-62d02cb1-24e6-556c-9dd3-49768a2e54d1', 'Номхон дөлгөөн далай'),
            ('entry-5bdb7412-30aa-5911-855e-9b4764e3ea03', 'Дундад иргэн улс'),
            ('entry-1a187eb6-cf0e-5ec1-8f82-07345353d7a2', 'Бяруу хот'),
            ('entry-e294b18a-a8b6-5ee5-80e6-e1012ef4bdd5', 'Ойр Дорнод'),
            ('entry-750d8624-5660-5455-a4c4-70c086d5360a', 'арга ухаан'),
            ('entry-1411c898-a5fe-5b26-a648-1fc06fc3406e', 'зарга заалдаан'),
            ('entry-9adceac5-983e-5ef7-8bae-404782504103', 'Австрали тив'),
            ('entry-60165b96-ccea-52a6-b140-db3bdebeebf6', 'Байгал тэнгис'),
            ('entry-2d85c44c-aafa-56cc-ae92-461d16aa1224', 'Үхай хот'),
            ('entry-c2631982-b1a6-525b-8fd9-b36961c16fc4', 'Хар тэнгис'),
        ]:
            self.assertEqual(additions[eid]['cyrillic'], expected_cyr)

    def test_batch_067_ugei_sweep(self):
        import sqlite3
        from review_dictionary import ASSETS
        overlay = json.loads((ASSETS / 'cyrillic-additions.json').read_text())
        additions = {item['id']: item for item in overlay}
        self.assertEqual(len(additions), len(overlay))
        held_ids = {item['id'] for item in json.loads((OUT / 'held-033.json').read_text())}
        batch = json.loads((OUT / 'cyrillic-067.json').read_text())
        self.assertEqual(len(batch), 301)
        self.assertEqual(len({r['id'] for r in batch}), 301)
        for item in batch:
            self.assertEqual(additions[item['id']], item)
            self.assertNotIn(item['id'], held_ids)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
        for eid, expected_cyr in [
            ('entry-3d0daddf-7989-51f4-b397-bc4ed7899ccd', 'юу ч үгүй'),
            ('entry-efee762c-f115-56dc-9b34-ddb9a421a6ce', 'өөр ч үгүй'),
            ('entry-ad60e503-58c8-5bf0-ac37-2efecea2ae66', 'тэртэй тэргүй'),
            ('entry-9c380aef-9fc3-5e83-a950-e4bfbe7c2e68', 'хүчингүй'),
            ('entry-383f027d-ca07-51e9-bc15-2145c266e0ec', 'хөдөлгөөнгүй'),
            ('entry-159a8553-0433-58e3-b8b6-a4d9b377c076', 'санаачилгагүй'),
            ('entry-94869245-7089-5f4d-82b8-aa082595f01c', 'илүүдэхгүй'),
            ('entry-5a2b2e35-e5d6-5ab4-a679-0acb91ae5ec2', 'ум хумгүй'),
            ('entry-f118dc8d-4dcf-5a1a-b239-db9983584552', 'учир начиргүй'),
            ('entry-3b976978-f52e-5a71-9d79-399b841d657f', 'ний нуугүй'),
            ('entry-315b01ca-30e4-5479-a6d3-591a95bb8517', 'аягүй'),
        ]:
            self.assertEqual(additions[eid]['cyrillic'], expected_cyr)
        # Held dialectal reduplications remain absent
        for held_eid in (
            'entry-4b0a3c96-b7dc-5ec6-a8f1-8630dba6595e',
            'entry-0dceba83-02d9-583e-a31d-98c7c27ac608',
            'entry-8ff59146-e4d0-5136-8374-98227fa3a0fc',
        ):
            self.assertNotIn(held_eid, additions)
        # Verify search index hits in dictionary.db
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for cyr, eid in [
                ('юу ч үгүй', 'entry-3d0daddf-7989-51f4-b397-bc4ed7899ccd'),
                ('тэртэй тэргүй', 'entry-ad60e503-58c8-5bf0-ac37-2efecea2ae66'),
                ('хөдөлгөөнгүй', 'entry-383f027d-ca07-51e9-bc15-2145c266e0ec'),
                ('санаачилгагүй', 'entry-159a8553-0433-58e3-b8b6-a4d9b377c076'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr,),
                )]
                self.assertIn(eid, hits)
        finally:
            db.close()

    def test_batch_068_90_high_freq_senses(self):
        import sqlite3
        from review_dictionary import ASSETS
        corrections = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        senses018 = json.loads((OUT / 'definition-senses-018.json').read_text())
        self.assertEqual(len(senses018), 90)
        self.assertEqual(len({r['id'] for r in senses018}), 90)
        self.assertGreaterEqual(len(corrections), 457)
        for item in senses018:
            self.assertEqual(corrections[item['id']]['definition'], item['definition'])
            self.assertEqual(corrections[item['id']]['original'], item['original'])
        # Verify final audit polishes
        self.assertIn('公报', corrections['entry-996fe618-510a-537b-beba-b7643708e45c']['definition'])
        self.assertNotIn('〈蒙古国〉', corrections['entry-226c5880-40cc-5be1-a7ef-2b1fa927c892']['definition'])
        self.assertIn('奖杯', corrections['entry-226c5880-40cc-5be1-a7ef-2b1fa927c892']['definition'])
        # Verify Chinese search index hits across all 5 categories
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for zh, eid in [
                ('省', 'entry-aa012852-eae0-586f-aeda-e69f545e7966'),
                ('议员', 'entry-4693d305-ef25-584a-80d5-53c6f19083d2'),
                ('辞职', 'entry-2f74ccb1-d6f8-5087-92e9-b16bc1d26b31'),
                ('口岸', 'entry-f9e76a21-9b3f-514f-9ed8-bbc894c1bc19'),
                ('化肥', 'entry-f8708745-e271-52f1-b5fc-7aca9e57a30a'),
                ('教育', 'entry-bf92912f-e52f-5939-ad1b-c02c91bce95f'),
                ('鼠标', 'entry-92962e6d-3611-5106-84d7-5fd8e6adb2a7'),
                ('奶奶', 'entry-2d1f7ff4-6732-5076-90f9-7cd5f2577cf7'),
                ('家具', 'entry-a49d6387-aaee-5e8d-8b8c-249829124c20'),
                ('中风', 'entry-8cd1a543-861b-5f14-bac0-854a3045e0ef'),
                ('导演', 'entry-1bcd5b27-fe41-57c4-a66d-2ccbd57ea013'),
                ('呼麦', 'entry-044f2bf3-5e18-5639-adb2-a6618f16a18f'),
                ('打电话', 'entry-1353ac2d-ad5a-5324-bce6-9da5e7c8ce00'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=4 AND sv.c=?',
                    (zh,),
                )]
                self.assertIn(eid, hits, f'Chinese gloss {zh} not indexed for {eid}')
        finally:
            db.close()

    def test_batch_069_130_combined_senses(self):
        import sqlite3
        from review_dictionary import ASSETS
        corrections = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        senses019 = json.loads((OUT / 'definition-senses-019.json').read_text())
        self.assertEqual(len(senses019), 130)
        self.assertEqual(len({r['id'] for r in senses019}), 130)
        self.assertGreaterEqual(len(corrections), 587)
        for item in senses019:
            self.assertEqual(corrections[item['id']]['definition'], item['definition'])
            self.assertEqual(corrections[item['id']]['original'], item['original'])
        # Verify final audit polishes & upstream typo fixes
        self.assertIn('〔形〕〈蒙古国〉〈口〉假冒的', corrections['entry-b3c0d732-09f5-54c7-aaa6-e47d5556fc22']['definition'])
        self.assertIn('〔形〕〈蒙古国〉〈口〉糟糕的', corrections['entry-02005ea6-e641-5a58-a151-77cf44013142']['definition'])
        self.assertIn('①〈数〉半径', corrections['entry-68efd8f5-71f7-578f-9c56-bd38295ba92f']['definition'])
        self.assertTrue(corrections['entry-2af67c44-0476-5156-b6dc-c05ae2536cd3']['definition'].startswith('〔名〕①柯尔克孜(族)'))
        self.assertNotIn('〈蒙古国〉', corrections['entry-fa0056e6-d797-5867-a00e-3846884a1326']['definition'])
        # Verify Chinese search index hits across all 5 categories
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for zh, eid in [
                ('胡萝卜', 'entry-648cc04b-3748-58de-b82b-0c9be30cb861'),
                ('李子', 'entry-d463beea-506a-5f33-afc7-41e35f52ea48'),
                ('蒲公英', 'entry-71471315-007b-5136-96e5-43e27a173109'),
                ('癌症', 'entry-24b4135d-c544-5680-a764-9d8fcc2f4992'),
                ('拉链', 'entry-81c12d26-23f8-5e9c-8ec3-24592f09e31d'),
                ('打印机', 'entry-c169b440-0df8-5a16-b8cb-bdfd4101b3e4'),
                ('地球', 'entry-672ee08c-5156-54e9-a909-8605f48c68db'),
                ('少校', 'entry-7b1e70fb-6910-5763-a161-5fbe9c2cabac'),
                ('供应商', 'entry-fdd7fda6-fa18-5257-9a81-1f317d23d8b6'),
                ('百分比', 'entry-e8027522-2a01-5624-99eb-4ebaf3d2b640'),
                ('小提琴', 'entry-65eb65f6-a581-57c6-80ae-40f4f6afe666'),
                ('韩国', 'entry-787a06fb-6ea2-5d9b-99ab-428e34902af1'),
                ('谈恋爱', 'entry-73419a04-2f57-5fb5-98e8-7959ef81195a'),
                ('堵车', 'entry-a99ff8e2-1297-5df7-bf58-b2394a1daf24'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=4 AND sv.c=?',
                    (zh,),
                )]
                self.assertIn(eid, hits, f'Chinese gloss {zh} not indexed for {eid}')
        finally:
            db.close()

    def test_batches_070_071_tier1_attributive_n_phrases(self):
        import sqlite3
        from review_dictionary import ASSETS
        overlay = json.loads((ASSETS / 'cyrillic-additions.json').read_text())
        additions = {item['id']: item for item in overlay}
        self.assertEqual(len(additions), len(overlay))
        held_ids = {item['id'] for item in json.loads((OUT / 'held-033.json').read_text())}
        b070 = json.loads((OUT / 'cyrillic-070.json').read_text())
        b071 = json.loads((OUT / 'cyrillic-071.json').read_text())
        self.assertEqual(len(b070), 312)
        self.assertEqual(len(b071), 768)
        combined = b070 + b071
        self.assertEqual(len({r['id'] for r in combined}), 1080)
        for item in combined:
            self.assertEqual(additions[item['id']], item)
            self.assertNotIn(item['id'], held_ids)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            toks = item['cyrillic'].split()
            self.assertNotIn('үгүй', toks)
            self.assertNotIn('дэвэл', toks)
            self.assertNotIn('харангуй', toks)
            self.assertNotIn('сүн', toks)
        for eid, expected_cyr in [
            ('entry-92b1500f-bd25-502c-8fee-8cfc5dfac0cb', 'морин хуур'),
            ('entry-cff3a90f-a2fe-557e-8ea0-59c2bb40a38c', 'үндсэн хууль'),
            ('entry-c2c54e4e-5507-5295-b523-418853ab718b', 'Алтан гадас'),
            ('entry-7874ea67-fc02-5286-b4ca-5e66b5c2e816', 'Алтан улс'),
            ('entry-d888380e-bf0d-53af-ac58-e274f95a6082', 'морин бөмбөг'),
            ('entry-039d22f3-17c5-5f53-86ca-9464b71d415b', 'нуман шугам'),
            ('entry-c2db78ae-de24-5210-911b-b238d93f0f7b', 'Бээжин хүн сармагчин'),
            ('entry-9df5a228-a570-5952-9500-86366b6462a8', 'Өмнөд Америк тив'),
        ]:
            self.assertEqual(additions[eid]['cyrillic'], expected_cyr)
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for cyr, eid in [
                ('морин хуур', 'entry-92b1500f-bd25-502c-8fee-8cfc5dfac0cb'),
                ('үндсэн хууль', 'entry-cff3a90f-a2fe-557e-8ea0-59c2bb40a38c'),
                ('алтан гадас', 'entry-c2c54e4e-5507-5295-b523-418853ab718b'),
                ('морин бөмбөг', 'entry-d888380e-bf0d-53af-ac58-e274f95a6082'),
                ('усан хүч', 'entry-5235cebc-5b6b-5161-9ede-0279decb4173'),
                ('өдөн бөмбөг', 'entry-76887b38-ba8c-5146-bea9-dd06ca554ff3'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr,),
                )]
                self.assertIn(eid, hits, f'Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batch_072_orthography_and_unlocked_phrases(self):
        import sqlite3
        from review_dictionary import ASSETS
        cc = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-corrections.json').read_text())}
        cc003 = json.loads((OUT / 'cyrillic-corrections-003.json').read_text())
        self.assertEqual(len(cc003), 69)
        self.assertEqual(len({r['id'] for r in cc003}), 69)
        self.assertGreaterEqual(len(cc), 156)
        for item in cc003:
            self.assertEqual(cc[item['id']], item)
        b072 = json.loads((OUT / 'cyrillic-072.json').read_text())
        self.assertEqual(len(b072), 89)
        self.assertEqual(len({r['id'] for r in b072}), 89)
        ca = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        for item in b072:
            self.assertEqual(ca[item['id']], item)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for cyr, eid in [
                ('байгууллага', 'entry-1a90ea57-ce3c-5b1e-8338-c7c3b50252ec'),
                ('мэргэжил', 'entry-429841ae-516c-5dba-82d4-2ed987676886'),
                ('аварга', 'entry-98151a3e-c19d-54a8-9091-f6488976a2b8'),
                ('шударга', 'entry-6f7490bb-0241-57bf-93ed-1749c6c1e131'),
                ('дунд', 'entry-db9525fe-8bc3-56f9-8912-803a8ec35440'),
                ('илжиг(илжгэн)', 'entry-f5095611-a080-59e9-b0d5-2f7886dab84a'),
                ('томьёо', 'entry-46213012-fc7c-5a0c-9010-d6f6f6267324'),
                ('эсгий', 'entry-4d7832ca-ecec-57e2-8213-a61848cfad09'),
                ('олонх', 'entry-b708ace2-8fc4-5501-86aa-8c6f4a25d951'),
                ('азарга', 'entry-fda886c8-fe78-5fd9-97b8-af3a95ab47a5'),
                ('албан байгууллага', 'entry-bdef5b55-e019-5725-8cff-155ebbe44b3c'),
                ('газар доорх ус', 'entry-453f3d62-d81a-5067-8671-d41c914b7d9b'),
                ('дараа нь', 'entry-404dcb47-5d6d-5d70-8532-484b9bf57dd2'),
                ('сүнс нь зайлах', 'entry-e865f91e-4fbe-53d6-a67d-f2640cfaee65'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr,),
                )]
                self.assertIn(eid, hits, f'Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batches_073_to_075_converb_and_ugei_compounds(self):
        import sqlite3
        from review_dictionary import ASSETS
        ca = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        held_ids = {r['id'] for r in json.loads((OUT / 'held-033.json').read_text())}
        b073 = json.loads((OUT / 'cyrillic-073.json').read_text())
        b074 = json.loads((OUT / 'cyrillic-074.json').read_text())
        b075 = json.loads((OUT / 'cyrillic-075.json').read_text())
        self.assertEqual(len(b073), 199)
        self.assertEqual(len(b074), 1176)
        self.assertEqual(len(b075), 80)
        combined = b073 + b074 + b075
        self.assertEqual(len({r['id'] for r in combined}), 1455)
        for item in combined:
            self.assertEqual(ca[item['id']], item)
            self.assertNotIn(item['id'], held_ids)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertNotIn('үгүй', item['cyrillic'].split())
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for cyr, eid in [
                ('бууж өгөх', 'entry-ae630b77-1438-599a-b20c-06cd596d2761'),
                ('ардчилсан хувьсгал', 'entry-7d73f8d9-36f2-561a-9ed7-d0e0a07c32a3'),
                ('морилон ирэх', 'entry-56a6451e-968a-5a98-ad2e-c7d000abb640'),
                ('ангигүй нийгэм', 'entry-48c67aca-6cf3-550a-b7ca-ca633550f171'),
                ('аюулгүй үйлдвэрлэл', 'entry-d665f392-a400-5be2-af4f-92e496ea0ed5'),
                ('хөдлөхгүй хөрөнгө', 'entry-ab2cb7cd-d88b-5091-b3db-165e4d0b119f'),
                ('хүчингүй болгох', 'entry-8c4dd653-d426-5c02-93b9-cbf4ee4dde70'),
                ('хоргүй хавдар', 'entry-6bed8c5b-9498-5ab1-b920-a4ad62a2da5d'),
                ('утаагүй нүүрс', 'entry-0589483a-3954-57c5-9ea4-48e3e3b3bc6e'),
                ('ёсгүй тоо', 'entry-41b16c84-5e18-52bb-8010-3cf647c3b7c7'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr,),
                )]
                self.assertIn(eid, hits, f'Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batches_076_to_078_derivational_and_homonym_phrases(self):
        import sqlite3
        from review_dictionary import ASSETS
        ca = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        held_ids = {r['id'] for r in json.loads((OUT / 'held-033.json').read_text())}
        b076 = json.loads((OUT / 'cyrillic-076.json').read_text())
        b077 = json.loads((OUT / 'cyrillic-077.json').read_text())
        b078 = json.loads((OUT / 'cyrillic-078.json').read_text())
        self.assertEqual(len(b076), 141)
        self.assertEqual(len(b077), 509)
        self.assertEqual(len(b078), 146)
        combined = b076 + b077 + b078
        self.assertEqual(len({r['id'] for r in combined}), 796)
        for item in combined:
            self.assertEqual(ca[item['id']], item)
            self.assertNotIn(item['id'], held_ids)
            self.assertNotIn('-', item['transliteration'])
            self.assertNotIn('\u202f', item['mongolian'])
            self.assertNotIn('үгүй', item['cyrillic'].split())
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for cyr, eid in [
                ('албан хаагч', 'entry-1908ba13-11fe-5961-975c-7b1c2ba6be98'),
                ('цөөн тоот үндэстэн', 'entry-265ad607-6aff-5a7a-ba91-622b60c2417c'),
                ('буцлах цэг', 'entry-b1574247-8e25-5209-b1df-4d5251537954'),
                ('хамтарсан албан мэдээ', 'entry-4ab3220e-1c77-5ee8-97ee-e576305b2a36'),
                ('хийморьтой', 'entry-294d6297-98a8-5a12-8ee2-d26d17e8412f'),
                ('уйгуржин монгол үсэг', 'entry-6292b262-04dd-5758-8c73-79f82b0f3b51'),
                ('яршиг түвэгтэй гүн ухаан', 'entry-a5eb1f4e-dc89-5a3b-8cac-a42c59e3739e'),
                ('буцалсан ус', 'entry-9d4820f2-d9e6-56a5-91a8-4f7f9805d8a9'),
                ('эрх баригчид', 'entry-77831204-edc1-578e-9b65-fda6dcff2a58'),
                ('агаар сорох машин', 'entry-5fa90810-3a5f-5ce8-a80f-78a607ae15ae'),
                ('ая зохиогч', 'entry-eb54a896-b649-5e39-b60b-af8306835426'),
                ('сүүн хүчил', 'entry-fed44796-7459-5b5a-b411-586f6e8ea317'),
                ('болд шөрмөс', 'entry-08166238-dfb7-5abc-96fe-2b9f10d4ec61'),
                ('усан цоор', 'entry-6fdfe3b2-28db-5af3-ae9d-6ba7862ae3c2'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr.lower(),),
                )]
                self.assertIn(eid, hits, f'Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_khalkha_declension_engine(self):
        from khalkha_declension import decline_word
        for cyr, ks, suf, exp in [
            ('мод', 'modun', '-u', 'модны'),
            ('мод', 'modun', '-du', 'модонд'),
            ('мод', 'modun', '-aca', 'модноос'),
            ('мод', 'modu', '-bar', 'модоор'),
            ('далай', 'dalai', '-yin', 'далайн'),
            ('сан', 'sang', '-un', 'сангийн'),
            ('газар', 'gajar', '-un', 'газрын'),
            ('арга', 'arG_a', '-yin', 'аргын'),
            ('цаг', 'caG', '-un', 'цагийн'),
            ('гэр', 'ger', '-tegen', 'гэртээ'),
            ('бие', 'bey_e', '-ber-iyen', 'биеэрээ'),
            ('феодал', 'fEodal', '-un', 'феодалын'),
            ('нүүр', 'niGur', '-un', 'нүүрийн'),
            ('нүүр', 'niGur', '-iyan', 'нүүрээ'),
            ('бөөр', 'bOger_e', '-yin', 'бөөрний'),
            ('ая', 'ay_a', '-bar', 'аяар'),
            ('дэлхий', 'delekei', '-yin', 'дэлхийн'),
            ('хий', 'kei', '-yin', 'хийн'),
            ('зөгий', 'jOgei', '-yin', 'зөгийн'),
        ]:
            self.assertIn(exp, decline_word(cyr, ks, suf), f'Missing {exp} for {cyr}/{ks}{suf}')
        self.assertNotIn('номт', decline_word('ном', 'nom', '-du'))
        self.assertNotIn('уст', decline_word('ус', 'usun', '-du'))
        self.assertNotIn('мөнгөөр', decline_word('мөн', 'mOn', '-iyer'))
        self.assertNotIn('ичээд', decline_word('ичээ', 'icegen', '-dU'))
        self.assertNotIn('улаан', decline_word('улаа', 'ulaG_a', '-yin'))

    def test_batches_079_to_081_case_marked_phrases(self):
        import sqlite3
        from review_dictionary import ASSETS
        ca = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        held_ids = {r['id'] for r in json.loads((OUT / 'held-033.json').read_text())}
        b079 = json.loads((OUT / 'cyrillic-079.json').read_text())
        b080 = json.loads((OUT / 'cyrillic-080.json').read_text())
        b081 = json.loads((OUT / 'cyrillic-081.json').read_text())
        self.assertEqual(len(b079), 1555)
        self.assertEqual(len(b080), 3747)
        self.assertEqual(len(b081), 313)
        combined = b079 + b080 + b081
        self.assertEqual(len({r['id'] for r in combined}), 5615)
        for item in combined:
            self.assertEqual(ca[item['id']], item)
            self.assertNotIn(item['id'], held_ids)
            ws = item['cyrillic'].lower().split()
            self.assertNotIn('үгүй', ws)
            self.assertNotIn('үгүйн', ws)
            self.assertNotIn('ухаа', ws)
            self.assertNotIn('аягаар', ws)
            self.assertNotIn('ичээд', ws)
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for cyr, eid in [
                ('хэргээс гарах', 'entry-0727ff37-d5d4-47de-a588-69f0d0d34d27'),
                ('Өвөр Монголын Өөртөө Засах Орон', 'entry-a82c7779-7ca1-52fd-b83d-c3637134e18b'),
                ('байгалийн шинжлэх ухаан', 'entry-b4c37fdb-49e9-5923-abe1-1544162dfa39'),
                ('уурын машин', 'entry-eaff3ba8-5cc3-554e-99e2-196ea2de8691'),
                ('Цагаагчин гахай жилийн хувьсгал', 'entry-c1a3e76a-191a-5505-b38a-4f8a87f7eca3'),
                ('уургийн чулуу', 'entry-3003e24a-cfd4-58de-b8c8-c0375556f5c6'),
                ('улааны бичиг', 'entry-fe7dd5bc-f669-5621-bd7b-9071c7f2e8b5'),
                ('үнэн мөнөөр', 'entry-dce79fe2-3c17-5349-b5a7-3d671c00247c'),
                ('үндсийн дугтуй', 'entry-c715e781-76cc-5681-bd0d-e3e98fa24b74'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr.lower(),),
                )]
                self.assertIn(eid, hits, f'Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batches_082_to_083_case_round2(self):
        import sqlite3
        from review_dictionary import ASSETS
        ca = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        held_ids = {r['id'] for r in json.loads((OUT / 'held-033.json').read_text())}
        b082 = json.loads((OUT / 'cyrillic-082.json').read_text())
        b083 = json.loads((OUT / 'cyrillic-083.json').read_text())
        self.assertEqual(len(b082), 248)
        self.assertEqual(len(b083), 355)
        combined = b082 + b083
        self.assertEqual(len({r['id'] for r in combined}), 603)
        for item in combined:
            self.assertEqual(ca[item['id']], item)
            self.assertNotIn(item['id'], held_ids)
            ws = item['cyrillic'].lower().split()
            self.assertNotIn('үгүй', ws)
            self.assertNotIn('үгүйн', ws)
            self.assertNotIn('ухаа', ws)
            self.assertNotIn('аягаар', ws)
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for cyr, eid in [
                ('дэлхийн бөмбөрцөг', 'entry-bcc6ed78-6306-5da0-aa3f-0e37b72525b9'),
                ('зөгийн бал', 'entry-12775ab5-838c-58e2-9d8e-453bc98afd97'),
                ('цаг уурын урьдчилсан мэдээ', 'entry-1a0b4c21-b21a-5b55-b83b-020b01c6ea6b'),
                ('усанд унасан нохой', 'entry-957113be-ce40-5d08-aaa6-87edbff50c07'),
                ('аюулгүй ажиллагааны дүрэм', 'entry-447e902d-2bc1-5675-b8d9-9b752c48be4f'),
                ('санаандгүй', 'entry-be241e78-71d5-5a67-b44c-eee4e5613e65'),
                ('одоо үеийн монгол хэл', 'entry-91264aaf-2a5b-5e95-aeb5-deb2f957bf42'),
                ('эрүүгийн хэрэг', 'entry-b24767aa-23f2-5436-b709-7fa5b4776769'),
                ('сарны гадаргуу', 'entry-a7b693b7-8c27-5c8b-ad34-ecfdd8f2321d'),
                ('сарын сэтгүүл', 'entry-aea550ec-ffb5-50ed-bc64-7aab95e5154f'),
                ('нарийнаас нарийн', 'entry-639ebcde-9d7c-55dc-958e-fd4dc2306bd1'),
                ('оймсны ул', 'entry-65c6b0b4-1011-5898-b2cb-d9a02136e641'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr.lower(),),
                )]
                self.assertIn(eid, hits, f'Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batches_084_to_086_tail_cyrillic(self):
        import sqlite3
        from review_dictionary import ASSETS
        ca = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        held_ids = {r['id'] for r in json.loads((OUT / 'held-033.json').read_text())}
        b084 = json.loads((OUT / 'cyrillic-084.json').read_text())
        b085 = json.loads((OUT / 'cyrillic-085.json').read_text())
        b086 = json.loads((OUT / 'cyrillic-086.json').read_text())
        self.assertEqual(len(b084), 54)
        self.assertEqual(len(b085), 171)
        self.assertEqual(len(b086), 273)
        combined = b084 + b085 + b086
        self.assertEqual(len({r['id'] for r in combined}), 498)
        for item in combined:
            self.assertEqual(ca[item['id']], item)
            self.assertNotIn(item['id'], held_ids)
            low = item['cyrillic'].lower()
            ws = low.split()
            for bad in ('үгүй', 'үгүйн', 'үгүйтэн', 'ухаа', 'эсэл', 'эсхүүл', 'шастар', 'бодосч', 'логика', 'логикын', 'тангис'):
                self.assertNotIn(bad, ws, f'Forbidden token {bad} in {item}')
            for sub in ('хөмүүж', 'муу тэргүүлэгч', 'хүврэл', 'залмагай', 'гэрчилгээгийн', 'тариалангийг', 'хоорондохь', 'хойгуурхь'):
                self.assertNotIn(sub, low, f'Forbidden substring {sub} in {item}')
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for cyr, eid in [
                ('харьцангуйн онол', 'entry-2f5c13bf-fad7-5b99-a7b7-24c68c25d456'),
                ('ичээнд орох', 'entry-0262527c-2629-57bd-b877-4e29ba96e490'),
                ('түүхээс аваад', 'entry-23c062f3-669c-5891-a986-e57455749e62'),
                ('Ньютоны хууль', 'entry-a4c2208d-0c0e-5dd2-9a5f-67c56312d135'),
                ('сурган хүмүүжил', 'entry-216d2de5-555b-50bc-9232-820c6a430fc2'),
                ('буюу эсхүл', 'entry-62763889-08ed-5d29-a195-a5d99a053b1d'),
                ('газар хөдлөлт', 'entry-fc352143-7d03-540e-9a47-b0fdb7d18880'),
                ('хятадч эрдэмтэд', 'entry-75cb0620-81d6-5693-909b-741fd0573fbc'),
                ('илбэн тохинуулах', 'entry-0632fc14-ba9d-5fcb-9155-5cdad6e172ac'),
                ('Мао тэргүүлэгчийн зохиол', 'entry-7c10cb12-5e81-5357-9a8e-087026d6e004'),
                ('нүүрстөрөгчийн давхар исэл', 'entry-16d53583-d185-5c86-a42a-5e21116086d0'),
                ('хөврөлийн үндэс', 'entry-4746cd85-36b7-5c0d-a26f-b04c728db7ee'),
                ('заламгайн хөндий', 'entry-64526125-ce05-5ec5-8841-dde4836dc9a9'),
                ('Газрын дундад тэнгис', 'entry-d655e468-4149-5323-b187-04486691926b'),
                ('албан гэрчилгээний дүрэм', 'entry-143f5c8d-5d1b-59a7-a134-2d64a5571cf1'),
                ('тариаланг нийгэмчлэх', 'entry-82455421-0649-528f-8c98-efd826b8b23f'),
                ('бусдад үйлдэгдэх хэв', 'entry-22af7597-212f-5449-834a-a77622eb0e92'),
                ('үзэгчдэд талархах', 'entry-106b47e5-37e6-5eab-91bf-5712cd3318ff'),
                ('колоничлолын байгуулал', 'entry-ccba0396-6c80-5f1d-b67e-d31ad398349a'),
                ('үйлдвэрлэлээс салах', 'entry-d9377379-9636-5c13-974e-6fcaf61117c9'),
                ('Шинжааны Уйгурын өөртөө засах орон', 'entry-c904c598-fd8a-5065-a124-42a3a2f1783b'),
                ('ердөө', 'entry-c63f4025-c306-5d1d-a52d-ae556137f2a8'),
                ('ерөөс', 'entry-83b9a7d9-8f94-5fc8-be6c-5c61b2c77b8f'),
                ('тахарын алба', 'entry-1f4f67cb-258a-50ad-851d-7b9aa1292ed7'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr.lower(),),
                )]
                self.assertIn(eid, hits, f'Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batch_087_case_tail_gems(self):
        import sqlite3
        from review_dictionary import ASSETS
        ca = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        held_ids = {r['id'] for r in json.loads((OUT / 'held-033.json').read_text())}
        b087 = json.loads((OUT / 'cyrillic-087.json').read_text())
        self.assertEqual(len(b087), 115)
        self.assertEqual(len({r['id'] for r in b087}), 115)
        for item in b087:
            self.assertEqual(ca[item['id']], item)
            self.assertNotIn(item['id'], held_ids)
            ws = item['cyrillic'].lower().split()
            for bad in ('үгүй', 'үгүйн', 'ухаа', 'урдуурхь', 'доорхи'):
                self.assertNotIn(bad, ws, f'Forbidden token {bad} in {item}')
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for cyr, eid in [
                ('сайд нарын зөвлөл', 'entry-1de6f3df-6148-587d-ae43-754a8e899cb9'),
                ('улсын оршуулга', 'entry-f6eaf306-c6c9-5c65-a4da-1b72236a2e53'),
                ('ерөнхий консулын газар', 'entry-431a8dd5-8429-5cd9-abea-71ab3755709e'),
                ('тийм ч учраас', 'entry-889236c2-0b57-5e79-af06-6e250436bea4'),
                ('урьдчилан сэргийлэх тарилга', 'entry-54d7bbe0-d18e-5f69-a6ef-fc67a32344ef'),
                ('танин мэдэхүйн онол', 'entry-f9038ef7-235e-58af-a215-16e147f2f33d'),
                ('хувьсгалын зэвсэгт хүчин', 'entry-ec27845d-6c71-5ac3-b3f1-a4e67cc02d49'),
                ('үйлдвэрлэлийн хэрэгслийн өмчлөл', 'entry-42fccdb1-33a2-5e94-b0f7-ba3770276d97'),
                ('феодалын мухар сүсэг', 'entry-0018b84d-715e-53ca-b87d-d6ef3b9a07a3'),
                ('дорно дахины судлал', 'entry-ca63bd8f-659d-5e8d-a7a9-77b66f185b1d'),
                ('Мао Зэдуны үзэл санаа', 'entry-1711ecf0-abfc-5bbf-a4cf-0ab555a49fdf'),
                ('нарсны боргоцой', 'entry-182fab76-e778-57ee-8873-7d601827c1ac'),
                ('ойн гүзээлзгэнэ', 'entry-44edcd0a-a193-53d9-b321-3e6b2aacd5d8'),
                ('хөрсний ялзмаг', 'entry-209d7f0a-64e6-5d35-a9f1-acb854d5cee4'),
                ('элгээ хөштөл инээх', 'entry-14847bab-be63-5292-a87c-407bf9d08568'),
                ('ум хумаа алдах', 'entry-204f2b56-09a5-5699-a858-54c7058c0c85'),
                ('шүдний бүрхэвч', 'entry-83c0c5e0-bf8e-584c-ace2-7b1fb9270593'),
                ('тооны компьютер', 'entry-2ea0109f-1bf1-5c32-aed3-80381f449a56'),
                ('тонн-километр', 'entry-be6a34e0-b0f6-5f10-a564-3cd668ecf127'),
                ('ёслол зочлолын товчоо', 'entry-6ab8099a-0cd6-5948-885e-719bf63dcf8c'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr.lower(),),
                )]
                self.assertIn(eid, hits, f'Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batch_088_humuujil_orthography(self):
        import sqlite3
        from review_dictionary import ASSETS
        cc = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-corrections.json').read_text())}
        cc004 = json.loads((OUT / 'cyrillic-corrections-004.json').read_text())
        self.assertEqual(len(cc004), 5)
        for item in cc004:
            self.assertEqual(cc[item['id']], item)
        ca = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-additions.json').read_text())}
        b088 = json.loads((OUT / 'cyrillic-088.json').read_text())
        self.assertEqual(len(b088), 1)
        self.assertEqual(ca[b088[0]['id']], b088[0])
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            bad = db.execute("SELECT COUNT(*) FROM search_values WHERE field=3 AND c LIKE '%хөмүүж%'").fetchone()[0]
            self.assertEqual(bad, 0)
            for cyr, eid in [
                ('хүмүүжил', 'entry-35b76d91-a670-59e2-a02c-46dd7b93040b'),
                ('хүмүүжих', 'entry-70d65421-c6ed-5766-9a60-4bf5bcbe1389'),
                ('хүмүүжүүлэх', 'entry-9c65a5e6-1a24-56b7-9c4d-18a2843deb33'),
                ('хүмүүжүүлэгч', 'entry-cdb6d096-8a84-5b6e-9e19-8ad37ed8e3b0'),
                ('хүмүүжүүлэл', 'entry-8bfbb818-70a9-57b7-9244-91d11cfa1e7d'),
                ('боолчлох хүмүүжил', 'entry-0f2c23e7-1385-5c2f-b276-3675fac6fff0'),
                ('соёл хүмүүжил', 'entry-db26039f-62eb-5728-b8cc-66611cf8979f'),
                ('хичээл хүмүүжил', 'entry-eb3219fd-241c-5166-ab46-afac1515f92f'),
                ('чиглэлтэй хүмүүжүүлэх', 'entry-55a7bd04-fe9c-5b35-a28f-b3b178eeb646'),
                ('цахилгаанчилсан сурган хүмүүжил', 'entry-5b6ad100-4a22-52ef-8f88-c2a19ca5fdc6'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr.lower(),),
                )]
                self.assertIn(eid, hits, f'Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batch_089_systemic_orthography_cleanup(self):
        import sqlite3
        from review_dictionary import ASSETS
        cc = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-corrections.json').read_text())}
        cc005 = json.loads((OUT / 'cyrillic-corrections-005.json').read_text())
        self.assertEqual(len(cc005), 61)
        for item in cc005:
            self.assertEqual(cc[item['id']], item)
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            # Verify major old spellings are completely gone from exact headword index
            for bad in ('тангис', 'махвод', 'хөмсөгө', 'өрөгдөл', 'хүүхэлдий', 'говчуур', 'хүннүү', 'ухиралт', 'шастар', 'үгийгүү', 'үгийсгэл', 'логика', 'хоорондохь', 'гаднахь', 'дараахь'):
                cnt = db.execute('SELECT COUNT(*) FROM search_values WHERE field=3 AND c=?', (bad,)).fetchone()[0]
                self.assertEqual(cnt, 0, f'Old spelling still indexed: {bad}')
            for cyr, eid in [
                ('тэнгис', 'entry-1f6127be-80f5-5c9d-954d-56b17f6a8685') if False else ('хөмсөг', 'entry-ddcdaab0-17ea-5efd-82c1-c6237c570a38'),
                ('махбод', 'entry-e6d14a25-bdaa-50c4-ae8b-7e42197cd9de'),
                ('өргөдөл', 'entry-d00a86d3-7356-5cdc-b624-26632a3b566d'),
                ('хүүхэлдэй', 'entry-f00a337d-1388-5bcf-8442-9c39b19b7fb3') if False else ('хүүхэлдэй кино', 'entry-f00a337d-1388-5bcf-8442-9c39b19b7fb3'),
                ('гэрлийн тэнхлэг', 'entry-32c53737-af54-5f83-bd46-64c1b7d92f86'),
                ('логик сэтгэхүй', 'entry-ac1dd1cc-a073-5b9e-9be0-3bfd5cd00ac1'),
                ('үгээгүй анги', 'entry-d1dc607f-a6ed-57bd-8c49-f8cc07a2ad72'),
                ('хоорондох өнцөг', 'entry-083064ba-e752-5841-9e5a-1702713c2fb9'),
                ('исэлдэх урвал', 'entry-2f356e36-9416-579a-8850-d21ed4173ed6'),
                ('өвдөг шороодох', 'entry-7bc4ee17-9e6a-5f12-8e41-8e6c2657db77'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr.lower(),),
                )]
                self.assertIn(eid, hits, f'Corrected Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batch_090_systemic_orthography_round2(self):
        import sqlite3
        from review_dictionary import ASSETS
        cc = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-corrections.json').read_text())}
        cc006 = json.loads((OUT / 'cyrillic-corrections-006.json').read_text())
        self.assertEqual(len(cc006), 155)
        for item in cc006:
            self.assertEqual(cc[item['id']], item)
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for bad in ('судлагаа', 'харцгай', 'бэлэгшээх', 'бэлэгдэх', 'бэлэгдэл', 'нүцэглэх', 'нөмөглөх', 'одоохь', 'цаашхи', 'дуурьсах', 'сальс', 'хатиг', 'шөвөгрөх', 'төлөгдөх', 'худрагагүй', 'нудрагалах', 'шувтрага', 'шавхрага', 'хомрого', 'цоровгор', 'сээтэгнэх', 'бүлтэгнэх', 'мэлтэгнэх', 'бөртөгнөх', 'адсага', 'шулмас'):
                cnt = db.execute('SELECT COUNT(*) FROM search_values WHERE field=3 AND c=?', (bad,)).fetchone()[0]
                self.assertEqual(cnt, 0, f'Old spelling still indexed: {bad}')
            for cyr, eid in [
                ('судалгаа', 'entry-f1e78f0a-ca33-561c-98b3-4fd08df0e540'),
                ('харцага', 'entry-39756f20-f92e-596a-8ec9-aeeb6a344442'),
                ('бэлгэшээх', 'entry-87efd770-ff7a-5021-9174-07df410073b4'),
                ('бэлгэдэл', 'entry-58086cd6-00c0-5545-bb18-391ecdd6b9bb'),
                ('нүцгэлэх', 'entry-263a471c-8acc-5016-990f-0219fa23a148'),
                ('одоох байдал', 'entry-d22b2a89-3b1a-54aa-b39d-f498cc5443ac'),
                ('нэр дуурсах', 'entry-c4084f0d-f2e5-584e-8b38-49ee770a4c1e'),
                ('авын харцага', 'entry-99010789-b1e3-56ff-b5da-b0f32e8c72c8'),
                ('битүү хатги', 'entry-67a6fd2e-4735-52df-8af1-d48bde884e3a'),
                ('хударгагүй', 'entry-fb996c15-5cfe-55ab-bd0e-f87d73994102'),
                ('эжүүхэй хажуухай', 'entry-0bd264f4-b4f6-5bc3-be92-4ef97c243777'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr.lower(),),
                )]
                self.assertIn(eid, hits, f'Corrected Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batch_091_systemic_orthography_round3(self):
        import sqlite3
        from review_dictionary import ASSETS
        cc = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-corrections.json').read_text())}
        cc007 = json.loads((OUT / 'cyrillic-corrections-007.json').read_text())
        self.assertEqual(len(cc007), 235)
        for item in cc007:
            self.assertEqual(cc[item['id']], item)
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for bad in (
                'зургадугаар', 'нилээд', 'нилээн', 'үмхий', 'дэгдээхий',
                'төвд', 'түмд', 'эрлийс', 'эрлийсжүүлэг', 'тулдуйдах',
                'мэдэмхийрэх', 'сүршүүр', 'хуралтай', 'мандариваа', 'монополи',
                'холера', 'дуурьсгал', 'сулдаа', 'торгуул', 'чанадахь',
                'хавтга', 'чагтга', 'дүүпүү', 'өслөх', 'өстөн', 'үртэс',
            ):
                cnt = db.execute('SELECT COUNT(*) FROM search_values WHERE field=3 AND c=?', (bad,)).fetchone()[0]
                self.assertEqual(cnt, 0, f'Old spelling still indexed: {bad}')
            for cyr, eid in [
                ('зургаадугаар', 'entry-a9234527-74fa-54a5-918f-b6f6af3db579'),
                ('зургаадугаар сар', 'entry-8aa7848e-c5c8-5599-a3ec-76accee4c3c9'),
                ('нэлээд', 'entry-3c21684d-f9ba-58e2-b7bc-921d8895865a'),
                ('өмхий', 'entry-b964ba6f-f475-55fe-bdb7-bcd05e8a507b'),
                ('дэгдээхэй', 'entry-aa4c9256-9456-5551-b235-dd86f91694dc'),
                ('Төвөд', 'entry-844375b3-7984-562c-9c16-c566c78e7a37'),
                ('Төвөд хэл', 'entry-f344ccf2-e00f-5884-8937-7d3d3de96f84'),
                ('түмэд', 'entry-8c90f374-277c-5167-8740-285b576c1acd'),
                ('эрлийз', 'entry-6dd35c6b-72bc-562a-93ce-5e44ee2c04b5'),
                ('бэлгэт эрлийзжүүлэг', 'entry-056b8e09-3e3e-5038-8a72-78cd31d38f76'),
                ('дулдуйдах', 'entry-7bbc6c4e-68d9-5e3f-96aa-9a3f52f91d79'),
                ('шүршүүр', 'entry-f507e79f-9ef9-5b02-a438-7dacae853ee1'),
                ('гал шүршүүр', 'entry-0c7b2302-56f5-5a87-9605-b16348687939'),
                ('мандарваа цэцэг', 'entry-80dc72fe-164d-5e1d-bc78-829829d606c5'),
                ('хуралдай', 'entry-da193cb7-0e5d-5a29-b2a0-6ad7429df190'),
                ('төвд тэмүүлэх хүч', 'entry-7bc17062-d04e-541d-9b21-b5d9c34b6f0b'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr.lower(),),
                )]
                self.assertIn(eid, hits, f'Corrected Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batch_092_systemic_orthography_round4_and_phrase_sync(self):
        import sqlite3
        from review_dictionary import ASSETS
        cc = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-corrections.json').read_text())}
        cc008 = json.loads((OUT / 'cyrillic-corrections-008.json').read_text())
        self.assertEqual(len(cc008), 60)
        for item in cc008:
            self.assertEqual(cc[item['id']], item)
        db = sqlite3.connect(ASSETS / 'dictionary.db')
        try:
            for bad in (
                'олонтаа', 'хоринтаа', 'номуун', 'номуухан', 'салангад',
                'бужгир', 'бужгиртах', 'онивчих', 'цуврил', 'хучиас',
                'амьсгаллуур', 'мэдүүллэг', 'шастарч', 'шоомай', 'моотуу',
                'нэр томъёо', 'үлгэр дууриал', 'үгийсгэх эрх', 'тусгай мэрэгжилтэн',
                'шүдний палан', 'азрага тавих', 'бор бургаас', 'номуун тогтуун',
            ):
                cnt = db.execute('SELECT COUNT(*) FROM search_values WHERE field=3 AND c=?', (bad,)).fetchone()[0]
                self.assertEqual(cnt, 0, f'Old spelling still indexed: {bad}')
            for cyr, eid in [
                ('олонтоо', 'entry-72286fa5-5ddc-53d8-910b-95161e06c173'),
                ('намуун', 'entry-fd03bee9-2cf9-5a7b-bf48-bc86294a35c9'),
                ('намуун тогтуун', 'entry-e496ae9a-9108-5183-9bea-e0755e407bb8'),
                ('салангид', 'entry-8d6e64ab-8768-5d98-b78d-a6515fcda8bb'),
                ('бужгар', 'entry-3529514a-62e9-5cea-9050-5d8cb9b88042'),
                ('анивчих', 'entry-c2974beb-0f28-5c28-adbd-5383b26eef9b'),
                ('цуврал', 'entry-601fd190-36cc-5bac-b4bb-1f0e64bd18c4'),
                ('нэр томьёо', 'entry-5874a5a8-25ae-56ec-88a4-5b083cf4c4c4'),
                ('үлгэр дуурайл', 'entry-dbc95e05-bd59-5c6c-89b3-ab9a4b0c268b'),
                ('үгүйсгэх эрх', 'entry-38930183-9008-538f-a4da-0b5c24610986'),
                ('тусгай мэргэжилтэн', 'entry-8c5c8f95-4a35-5a6d-9cc7-acd4325a6456'),
                ('шүдний паалан', 'entry-b4cddde1-19d8-5ec6-9181-0f20a7d190f9'),
                ('азарга тавих', 'entry-8a69c76b-7512-575e-9156-f055dcb38f9a'),
                ('бэлгэт үржил', 'entry-6093f63c-ff10-5606-ba72-c3ca8c2e66ab'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr.lower(),),
                )]
                self.assertIn(eid, hits, f'Corrected Cyrillic {cyr} not indexed for {eid}')
        finally:
            db.close()

    def test_batch_093_quality_leap_definitions_and_modern_entries(self):
        import re
        import sqlite3
        from review_dictionary import ASSETS
        dc_all = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        dc093 = json.loads((OUT / 'definition-corrections-093.json').read_text())
        self.assertEqual(len(dc093), 289)
        for item in dc093:
            self.assertEqual(dc_all[item['id']], item)
        sup_all = json.loads((ASSETS / 'supplemental-entries.json').read_text())
        sup093 = [r for r in sup_all if r['id'].startswith('entry-modern-093-')]
        self.assertEqual(len(sup093), 56)

        db = sqlite3.connect(f"file:{ASSETS / 'dictionary.db'}?mode=ro", uri=True)
        try:
            rows = {r[0]: json.loads(r[1]) for r in db.execute('SELECT id, payload FROM entries')}
            self.assertEqual(len(rows), 52749 + len(sup_all))
            self.assertTrue({r['id'] for r in sup_all}.issubset(rows))
            # Refined 089-092 cards & Pan-Mongolian de-overtagging
            self.assertIn('〈蒙古国〉议会，呼拉尔', rows['entry-4436933f-36cc-5dac-aacf-b36d0caaeb3d']['resolved_definition'])
            self.assertIn('〔形〕〈蒙古国〉〈口〉截然不同的', rows['entry-f3e58847-c349-5208-9e39-9752d88038d0']['resolved_definition'])
            self.assertNotIn('〈蒙古国〉', rows['entry-3b976978-f52e-5a71-9d79-399b841d657f']['resolved_definition'])
            self.assertNotIn('〈蒙古国〉', rows['entry-02cb7e89-3be4-5af0-af25-9ce0ec163910']['resolved_definition'])
            self.assertIn('〈蒙古国〉〈医〉宫内节育器', rows['entry-8243369f-c4e7-5c6a-8994-f197b234c98c']['resolved_definition'])
            # Hard OCR / blank-def / broken-bracket / missing-① repairs
            self.assertEqual(rows['entry-5df7b342-dc58-5b84-9f0f-88d6b15c9317']['resolved_definition'], '〔名〕〈动〉美洲豹，美洲虎。')
            self.assertIn('〔语〕不(表示否定、否认)', rows['entry-7b61d08a-0b5a-5499-896b-c27b66636d89']['resolved_definition'])
            self.assertIn('①肾，腰子', rows['entry-cbf5d36a-5f22-5f21-930f-eb6642f0edba']['resolved_definition'])
            self.assertIn('②睾丸', rows['entry-cbf5d36a-5f22-5f21-930f-eb6642f0edba']['resolved_definition'])
            self.assertIn('②〈生〉核：', rows['entry-0c53375b-8fa3-5e21-bb87-e7afdeb78325']['resolved_definition'])
            self.assertIn('既宽敞又明亮', rows['entry-1c277c72-466f-577d-8b7c-818d02ba6ab0']['resolved_definition'])
            self.assertEqual(rows['entry-8897eb9d-fa57-5149-9b3d-aed170657e5e']['pronunciation_extra'], 'сурталчилгаа')
            # Zero empty-before-colon and zero blank-POS definitions across the entire DB
            for eid, e in rows.items():
                disp = e.get('resolved_definition') or e.get('definition') or ''
                self.assertIsNone(re.search(r'[①②③④⑤⑥⑦⑧⑨⑩](?:〈[^〉]+〉)?[：:]', disp), f'Empty gloss before colon: {eid}')
                self.assertIsNone(re.search(r'〔[^〕]+〕[。；]$', disp), f'Blank POS def: {eid}')
            # Modern supplemental headwords indexed in Cyrillic
            for cyr, eid in [
                ('интернэт', 'entry-modern-093-internet'),
                ('цахим', 'entry-modern-093-tsakhim'),
                ('хиймэл оюун ухаан', 'entry-modern-093-khiimel-oyuun-ukhaan'),
                ('ухаалаг утас', 'entry-modern-093-ukhaalag-utas'),
                ('түгжрэл', 'entry-modern-093-tugjrel'),
                ('иргэний үнэмлэх', 'entry-modern-093-irgenii-unemlekh'),
                ('вакцин', 'entry-modern-093-vaktsin'),
                ('эмийн сан', 'entry-modern-093-emiin-san'),
                ('зочид буудал', 'entry-modern-093-zochid-buudal'),
                ('агааржуулагч', 'entry-modern-093-agaarjuulagch'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr,),
                )]
                self.assertIn(eid, hits, f'Modern supplemental Cyrillic {cyr} not indexed')
        finally:
            db.close()

    def test_batch_094_polysemy_and_modern_wave2(self):
        import sqlite3
        from review_dictionary import ASSETS
        dc_all = {r['id']: r for r in json.loads((ASSETS / 'definition-corrections.json').read_text())}
        dc094 = json.loads((OUT / 'definition-corrections-094.json').read_text())
        self.assertEqual(len(dc094), 117)
        for item in dc094:
            self.assertEqual(dc_all[item['id']], item)
        cc_all = {r['id']: r for r in json.loads((ASSETS / 'cyrillic-corrections.json').read_text())}
        cc009 = json.loads((OUT / 'cyrillic-corrections-009.json').read_text())
        self.assertEqual(len(cc009), 2)
        for item in cc009:
            self.assertEqual(cc_all[item['id']], item)
        sup_all = json.loads((ASSETS / 'supplemental-entries.json').read_text())
        sup094 = [r for r in sup_all if r['id'].startswith('entry-modern-094-')]
        self.assertEqual(len(sup094), 74)

        db = sqlite3.connect(f"file:{ASSETS / 'dictionary.db'}?mode=ro", uri=True)
        try:
            rows = {r[0]: json.loads(r[1]) for r in db.execute('SELECT id, payload FROM entries')}
            self.assertTrue({r['id'] for r in sup094}.issubset(rows))
            # Representative polysemy upgrades (single words & phrases)
            self.assertIn('生育，生孩子', rows['entry-579b18dc-0411-571c-8354-df930df62e5b']['resolved_definition'])
            self.assertIn('装模作样，做戏', rows['entry-9cb76bd9-d2f3-5435-91a1-d5b279cd1712']['resolved_definition'])
            self.assertIn('卡住，卡壳', rows['entry-0a620550-1947-5cdf-8f15-9378fea24db9']['resolved_definition'])
            self.assertIn('亲吻，贴面嗅吻', rows['entry-ecc5c1f4-47c3-53fd-a37b-14683d02659a']['resolved_definition'])
            self.assertIn('〈医〉结石', rows['entry-7bd84219-adad-5183-9e30-c0c3e3b40ab6']['resolved_definition'])
            self.assertIn('〈电〉电源', rows['entry-49bdfd43-cc1f-553b-b61c-c60f709035f4']['resolved_definition'])
            self.assertIn('跑题，离题', rows['entry-7ad4b885-962c-59b7-803a-466e1a14b601']['resolved_definition'])
            self.assertIn('拿乔，摆架子', rows['entry-23203817-98f8-5706-8c16-1ad5ee0124e8']['resolved_definition'])
            # Synced Cyrillic + sense fixes caught during collision audit
            self.assertEqual(rows['entry-6bdc41cd-4108-5504-a8e8-5055bb43d712']['pronunciation_extra'], 'өмгөөлөгч')
            self.assertIn('律师', rows['entry-6bdc41cd-4108-5504-a8e8-5055bb43d712']['resolved_definition'])
            self.assertEqual(rows['entry-c94c7263-d06f-5fe0-9384-f33f28b7cf6c']['pronunciation_extra'], 'үсчин')
            self.assertIn('理发店', rows['entry-c94c7263-d06f-5fe0-9384-f33f28b7cf6c']['resolved_definition'])
            # Wave 2 modern headwords indexed in Cyrillic
            for cyr, eid in [
                ('цаг агаар', 'entry-modern-094-tsag-agaar'),
                ('сэтгүүлч', 'entry-modern-094-setguulch'),
                ('хөтлөгч', 'entry-modern-094-khotlogch'),
                ('шүүх хурал', 'entry-modern-094-shuukh-khural'),
                ('элчин сайдын яам', 'entry-modern-094-elchin-saidiin-yaam'),
                ('хөрөнгийн бирж', 'entry-modern-094-khorongiin-birj'),
                ('дархлаа', 'entry-modern-094-darkhlaa'),
                ('мэс засал', 'entry-modern-094-mes-zasal'),
                ('цэнэглэгч', 'entry-modern-094-tseneglegch'),
                ('нийгмийн сүлжээ', 'entry-modern-094-niigmiin-suljee'),
                ('хямдрал', 'entry-modern-094-khyamdral'),
                ('супермаркет', 'entry-modern-094-supermarket'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=3 AND sv.c=?',
                    (cyr,),
                )]
                self.assertIn(eid, hits, f'Wave 2 modern Cyrillic {cyr} not indexed')
        finally:
            db.close()

    def test_batch_095_orthography_round5_and_single_gaps(self):
        import sqlite3
        from pathlib import Path
        root = Path(__file__).resolve().parents[1]
        assets = root / 'app/src/main/assets'
        corr = json.loads((root / 'data/review/cyrillic-corrections-013.json').read_text())
        gaps = json.loads((root / 'data/review/cyrillic-098.json').read_text())
        self.assertEqual(len(corr), 113)
        self.assertEqual(len(gaps), 4)
        published = json.loads((assets / 'cyrillic-corrections.json').read_text())
        self.assertEqual(published[-len(corr):], corr)
        db = sqlite3.connect(f"file:{assets / 'dictionary.db'}?mode=ro", uri=True)
        try:
            rows = {r[0]: json.loads(r[1]) for r in db.execute('SELECT id, payload FROM entries')}
            for item in corr:
                self.assertEqual(rows[item['id']]['pronunciation_extra'], item['to'])
            withdrawn = {
                'entry-5954ec9d-241f-58d4-8783-21dd07f3247e',
                'entry-ced57e07-2953-57f4-9ea4-4ffe08a53a13',
                'entry-a5b56762-f8b3-5487-ba1c-c4d35e76b467',
                'entry-eeb9ef6f-2476-5179-bbb3-d0def1c6fc68',
                'entry-cd5c20d7-e3bd-5f37-9f39-c34936a1324c',
                'entry-6ae57762-24df-5bd5-9aa8-5b1585ab6004',
                'entry-a97085af-35aa-51f1-bb46-a4f55bbc769b',
                'entry-7b9dad08-d111-55c6-8d99-e1d8c9b0267d',
            }
            additions = {r['id']: r for r in json.loads((assets / 'cyrillic-additions.json').read_text())}
            for eid in withdrawn:
                self.assertNotIn(eid, additions)
                self.assertFalse(rows[eid].get('pronunciation_extra'))
                self.assertFalse(db.execute(
                    'SELECT 1 FROM entries JOIN search_values USING(pos) WHERE id=? AND field=3 AND n<>?', (eid, '')
                ).fetchone())
            for gap in gaps:
                self.assertEqual(additions[gap['id']]['source'], gap['source'])
                if gap['source'].startswith('entry-'):
                    self.assertEqual(rows[gap['source']]['pronunciation_extra'], gap['cyrillic'])
                else:
                    self.assertRegex(gap['source'], r'^https://mongoltoli\.mn/dictionary/detail/\d+$')
            for item in gaps:
                self.assertEqual(rows[item['id']]['pronunciation_extra'], item['cyrillic'])
            indexed = {r[0] for r in db.execute('SELECT n FROM search_values WHERE field=3')}
            for old in ['санаачлага', 'сурвалжлага', 'хувиарлалт', 'будлиантай', 'бөхжүүлэх',
                        'уйгаржин', 'түвэгшээх', 'цоморлиг', 'өгөлгө', 'ичингүүрэх', 'аньсга',
                        'хөхүүлэл', 'цув дэвэл', 'захт дэвэл', 'балар будлиантай']:
                self.assertNotIn(old, indexed, old)
            for new in ['санаачилга', 'сурвалжилга', 'хуваарилалт', 'будилаантай', 'бэхжүүлэх',
                        'уйгуржин', 'төвөгшөөх', 'цоморлог', 'өглөг', 'ичингүйрэх', 'аньсага',
                        'хөхиүлэл', 'цув дээл', 'захт дээл', 'магадалгаа', 'дэлхий дахин',
                        'манайхан', 'танайхан', 'цугаар']:
                self.assertIn(new, indexed, new)
            # Independent MongolToli words must not be cascaded
            self.assertEqual(rows['entry-c6ee9509-9977-57a1-ad5d-43a76e9c52b5']['pronunciation_extra'], 'дэвэл')
            self.assertIn('агсганах', indexed)
            self.assertIn('дунхалзах', indexed)
        finally:
            db.close()

    def test_suffix_hyphen_and_particle_uu_search(self):
        import sqlite3
        from pathlib import Path
        assets = Path(__file__).resolve().parents[1] / 'app/src/main/assets'
        db = sqlite3.connect(f"file:{assets / 'dictionary.db'}?mode=ro", uri=True)
        try:
            row_uu = json.loads(db.execute("SELECT payload FROM entries WHERE id=?", ('entry-question-particle-uu',)).fetchone()[0])
            self.assertEqual(row_uu['transliteration'], '-uu / -UU')
            for term, expected_id in [
                ('-uu', 'entry-question-particle-uu'),
                ('uu', 'entry-question-particle-uu'),
                ('-UU', 'entry-question-particle-uu'),
                ('UU', 'entry-question-particle-uu'),
                ('-dUger', 'entry-a1-supplement-a1-195-1'),
                ('dUger', 'entry-a1-supplement-a1-195-1'),
                ('-duGar', 'entry-a1-supplement-a1-195-1'),
                ('duGar', 'entry-a1-supplement-a1-195-1'),
            ]:
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=2 AND sv.n=?',
                    (term,),
                )]
                self.assertIn(expected_id, hits, term)
        finally:
            db.close()

    def test_batch_110_komu_headword_convergence(self):
        import re
        import sqlite3
        from pathlib import Path
        root = Path(__file__).resolve().parents[1]
        assets = root / 'app/src/main/assets'
        batch = json.loads((root / 'data/review/headword-corrections-110.json').read_text())
        prons = json.loads((root / 'data/review/pronunciation-corrections-110.json').read_text())
        self.assertEqual(len(batch), 369)
        self.assertEqual(len(prons), 356)
        db = sqlite3.connect(f"file:{assets / 'dictionary.db'}?mode=ro", uri=True)
        try:
            rows = {r[0]: json.loads(r[1]) for r in db.execute('SELECT id, payload FROM entries')}
            expected_cyr = {
                'entry-7b5b5cf4-9443-54f5-8351-86256f9758c5': 'хүмүүс',
                'entry-70d65421-c6ed-5766-9a60-4bf5bcbe1389': 'хүмүүжих',
                'entry-cdb6d096-8a84-5b6e-9e19-8ad37ed8e3b0': 'хүмүүжүүлэгч',
                'entry-8bfbb818-70a9-57b7-9244-91d11cfa1e7d': 'хүмүүжүүлэл',
                'entry-9c65a5e6-1a24-56b7-9c4d-18a2843deb33': 'хүмүүжүүлэх',
                'entry-35b76d91-a670-59e2-a02c-46dd7b93040b': 'хүмүүжил',
                'entry-74dfec07-5b10-5530-9676-ccc2589b89e8': 'нум',
                'entry-273dfce2-17d2-5da8-bb58-3fe2f03b42be': 'нум',
                'entry-1f58405f-66ed-5d4e-adc7-69df855a51b1': 'нумавч',
                'entry-2b1e6043-3af1-593f-890a-0723bdaa2724': 'нумлах',
                'entry-33868f3f-eeba-5609-afdf-5f593c56d4d7': 'нумалжин',
                'entry-2e85ce93-4d2b-5218-82f2-6b6e8fa5eb11': 'нумдах',
                'entry-0fc6ca38-00a2-50a6-95c5-c894364ef41e': 'нумдуур',
                'entry-e4be2f3e-bf2d-5bd1-9d9a-462e886db266': 'нумч',
                'entry-2277eca8-01ea-56bc-9a92-ce084fadcb6f': 'бөлгөө',
                'entry-b8e4d1c8-ea04-523b-a3bb-849323040497': 'дөхөм',
                'entry-86e0d8ec-c72f-59cb-bafc-a26c327a6af3': 'совин',
                'entry-f518f192-2433-595a-9b8e-791f9271ac41': 'төвөгшөөх',
                'entry-848ef29f-64d9-5973-9290-b6ec1b89b0d3': 'гоёч',
                'entry-26b11aa9-03ce-523d-9d2e-10a4b410b934': 'бүс(эн)',
                'entry-0be347e7-a87d-5ecb-8524-0555915d59b5': 'хувь',
                'entry-16e80178-d399-5517-a39c-92890d58d613': 'сүв',
                'entry-189313a2-5321-532b-a3d9-847d3c0eca71': 'өмөн',
            }
            expected_ipa = {p['id']: p['to'] for p in prons}
            expected_ipa['entry-273dfce2-17d2-5da8-bb58-3fe2f03b42be'] = ''
            expected_ipa['entry-d25f66b0-736a-5f78-ad22-7cccf413584a'] = 'gɔjtʃlɔ̆x'
            expected_ipa['entry-8de3b723-c17e-5b9b-9ca3-e7be3786ac61'] = 'xʏbɪlmɑ̆l'
            for item in batch:
                eid = item['id']
                row = rows[eid]
                self.assertEqual(row['transliteration'], item['transliteration'])
                self.assertEqual(row['mongolian'], item['mongolian'])
                self.assertNotIn('～', row['transliteration'])
                self.assertNotIn('transliteration_aliases', row)
                if eid in expected_cyr:
                    self.assertEqual(row['pronunciation_extra'], expected_cyr[eid])
                if eid in expected_ipa:
                    self.assertEqual(row.get('pronunciation', ''), expected_ipa[eid])
                    self.assertNotIn('～', row.get('pronunciation', ''))
                exact_key = item['transliteration'][:-3] if item['transliteration'].endswith('(n)') else item['transliteration']
                hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=2 AND sv.n=?',
                    (exact_key,),
                )]
                self.assertIn(eid, hits)
                prefix_term = re.sub(r'\(n\)', '', re.sub(r'\s*/\d+$', '', item['transliteration']))
                prefix_hits = [r[0] for r in db.execute(
                    'SELECT e.id FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE sv.field=2 AND sv.c LIKE ?',
                    (prefix_term.lower() + '%',),
                )]
                self.assertIn(eid, prefix_hits)
            # Added IPAs on previously empty-IPA G2b entries + kept harmonic particle la～le
            self.assertEqual(rows['entry-0be347e7-a87d-5ecb-8524-0555915d59b5']['pronunciation'], 'xuwʲ')
            self.assertEqual(rows['entry-16e80178-d399-5517-a39c-92890d58d613']['pronunciation'], 'suw')
            self.assertEqual(rows['entry-c2143ef1-168e-5ef7-9e0e-eeadebc83050']['pronunciation'], 'suwəː')
            self.assertEqual(rows['entry-975e4457-fbf5-52cf-b8e8-9ba3c0eb0f62']['pronunciation'], 'sulwəː')
            self.assertEqual(rows['entry-87484696-f288-5792-b7aa-2cdcdbcc7304']['transliteration'], 'la～le')
            self.assertEqual(rows['entry-87484696-f288-5792-b7aa-2cdcdbcc7304']['pronunciation'], 'l')
            # Related bUgg* family fix (all 8 entries converged from bUgk/bOgk)
            for eid_bg, tr_bg, ipa_bg in [
                ('entry-ee5becbd-cd89-50ae-98d2-97c5fd62fadd', 'bUggUlte(n)', 'bugə̆lt'),
                ('entry-7000369a-2c07-5401-9a10-726c5e9152ac', 'bUggUlte(n)', 'bugə̆lt'),
                ('entry-a8c2b899-7ba2-5526-8c00-96f2c859a5fd', 'bUggUkU', 'bugə̆x'),
                ('entry-c5592b04-5890-509d-a2b6-045588514ae6', 'bUggUmel', 'bugmə̆l'),
                ('entry-eea1119f-8f4e-5294-ba03-1b1cd8bcf599', 'bUggUn daGariqu', ''),
                ('entry-b2fbf8da-7963-5915-b631-52c7bfcb972a', 'bUggUgsen cerig', ''),
                ('entry-606f50f4-5258-5b7f-96d0-63a1ec3a30f4', 'bUggUlte-yin bailduGan', ''),
                ('entry-88ec5521-c2d6-5c4e-80c8-86b5c1f9aa3a', 'cerig bUggUkU', ''),
            ]:
                self.assertEqual(rows[eid_bg]['transliteration'], tr_bg)
                self.assertEqual(rows[eid_bg].get('pronunciation', ''), ipa_bg)
            self.assertFalse(any(re.search(r'b[UO]gk', r['transliteration']) for r in rows.values()))
            # Round 5: soyol* family, non-palatalized -ljekU/-cekU/-ceg reduced vowels, and sUmbUrlekU missing-m fix
            for eid_r5, tr_r5, ipa_r5 in [
                ('entry-935fd818-b20c-5abe-8f62-9c15980d03c3', 'soyol', 'sɔjɔ̆l'),
                ('entry-74289c45-5398-5656-baca-580ceb96b0da', 'soyoltan', 'sɔjɔ̆ltɔ̆n'),
                ('entry-d5e2865f-5d15-5a98-93cb-13102cca3fad', 'soyoljiqu', 'sɔjɔ̆ldʒɪx'),
                ('entry-540c314a-5486-5069-8d5e-d74f9a573d38', 'soyoljiGulqu', 'sɔjɔ̆ldʒʊːlɑ̆x'),
                ('entry-3fde89e0-67a3-5e50-9be1-4e5dafbc6c7d', 'gUberceg', 'gubə̆rtʃə̆g'),
                ('entry-99e06e07-edf3-579d-b14b-55ed482890bb', 'bUrUljekU', 'burə̆ldʒə̆x'),
                ('entry-b43df82c-cf83-542c-9964-760d95ba73a9', 'bUlkUljekU', 'bulxə̆ldʒə̆x'),
                ('entry-1590698e-5a6b-5126-ae0c-2d77b9fb7318', 'bUlteljekU', 'bultə̆ldʒə̆x'),
                ('entry-ec999797-3de5-5591-baa0-19fb49444510', 'bUrUgeljekU', 'burgə̆ldʒə̆x'),
                ('entry-23f7f811-3ef7-5d7b-8d22-9f88851a1de7', 'kelmegeljekU', 'xələ̆mgə̆ldʒə̆x'),
                ('entry-8078613b-5192-5376-bb47-6af72ad7618b', 'bUliyecekU', 'buliətʃə̆x'),
                ('entry-6f2c18f2-384b-59b6-a31e-b3f489b9540c', 'sUmbUrlekU', 'sumbə̆rlə̆x'),
            ]:
                self.assertEqual(rows[eid_r5]['transliteration'], tr_r5)
                self.assertEqual(rows[eid_r5].get('pronunciation', ''), ipa_r5)
                self.assertNotIn(' ', rows[eid_r5].get('pronunciation', ''))
            self.assertIn('用弓弹羊毛的人', rows['entry-e4be2f3e-bf2d-5bd1-9d9a-462e886db266'].get('resolved_definition', ''))
            defs = {x['id']: x for x in json.loads((assets / 'definition-corrections.json').read_text())}
            cyrs = {x['id']: x for x in json.loads((assets / 'cyrillic-corrections.json').read_text())}
            adds = {x['id']: x for x in json.loads((assets / 'cyrillic-additions.json').read_text())}
            self.assertEqual(defs['entry-3ac5ff1a-e930-5351-bc97-8afc4d7c5d6b']['transliteration'], 'sobilal')
            self.assertEqual(cyrs['entry-f518f192-2433-595a-9b8e-791f9271ac41']['transliteration'], 'tObegsikU')
            self.assertEqual(adds['entry-ee5becbd-cd89-50ae-98d2-97c5fd62fadd']['transliteration'], 'bUggUlte(n)')
        finally:
            db.close()

    def test_batch_111_palatal_assimilation_normalization(self):
        import sqlite3
        from pathlib import Path
        root = Path(__file__).resolve().parents[1]
        assets = root / 'app/src/main/assets'
        prons111 = json.loads((root / 'data/review/pronunciation-corrections-111.json').read_text())
        self.assertEqual(len(prons111), 1374)
        runtime_prons = json.loads((assets / 'pronunciation-corrections.json').read_text())
        runtime_ids = [x['id'] for x in runtime_prons]
        self.assertEqual(len(runtime_ids), len(set(runtime_ids)))
        db = sqlite3.connect(f"file:{assets / 'dictionary.db'}?mode=ro", uri=True)
        try:
            rows = {r[0]: json.loads(r[1]) for r in db.execute('SELECT id, payload FROM entries')}
            for eid, tr, ipa in [
                ('entry-4ec457cb-9d50-50f2-8baf-742d80469129', 'soyombo', 'sɔjɔ̆mbɔ̆'),
                ('entry-56883f42-7458-55af-bcc9-a700aaf97248', 'soyoqu', 'sɔjɔ̆x'),
                ('entry-1856232c-25ee-5431-a369-01e19dc6d061', 'ebUcel', 'obtʃə̆l'),
                ('entry-fac4f84b-cf1e-5339-881d-4db9cd6ff5ce', 'ebUceldUkU', 'obtʃŏldŏx'),
                ('entry-aab8c8ff-188a-5a6e-ac79-3a75c7b1134c', 'qoyadaGci', 'xojɔ̆rdɔ̆gtʃ'),
                ('entry-de425c51-b202-5bea-b237-0f9597799baf', 'Goyolkilaqu', 'gɔjɔ̆lxiːlə̆x'),
                ('entry-104aa13e-90e0-536d-afc0-4b1ae18b60e2', 'cen_e', 'tʃən'),
                ('entry-c16e2662-8d99-5b81-a614-dcd24d9763ba', 'ceceg', 'tʃətʃə̆ɡ'),
                ('entry-45ad344f-9d4b-5a24-8a9b-eb71603d9a17', 'cembeljekU', 'tʃəmbə̆ldʒə̆x'),
                ('entry-81234b77-e9ad-5b9f-bad8-1ad684975f0c', 'cacuqu', 'tʃɑtʃɑ̆x'),
                ('entry-9a3cb391-eeae-5a13-a045-5c8f6c7d48a5', 'ecUs', 'ətʃə̆s'),
                ('entry-800bbc2f-ba0e-5561-bf19-c71572bcf884', 'ayancin', 'ɑjɑ̆ntʃɪn'),
                ('entry-bab2af50-ed3b-5145-9960-aab1f9bac716', 'barciljaqu', 'bɑrtʃɪldʒɑ̆x'),
                ('entry-a5147667-3eb5-54ae-bb95-0756f63e1006', 'Ujegcid', 'udʒə̆ɡtʃid'),
                ('entry-6fdebe07-f2fb-5c36-b4c3-315b1ee5211b', 'bOjOng', 'bodʒiŋ'),
                ('entry-d2c24a22-c909-5531-9d66-4eb426a58fec', 'buljaqu', 'bʊldʒɪx'),
                ('entry-7a139d87-7919-51a0-bab0-29341875518e', 'rabjung', 'rɑbdʒɪŋ'),
            ]:
                self.assertEqual(rows[eid]['transliteration'], tr)
                self.assertEqual(rows[eid].get('pronunciation', ''), ipa)
        finally:
            db.close()
