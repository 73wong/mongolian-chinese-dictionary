import bz2
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest

import lexicon_index as idx


class LocalIndexTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.path = Path(temp.name) / 'sample'
        self.db = sqlite3.connect(':memory:')
        self.addCleanup(self.db.close)
        idx.initialize(self.db)

    def test_distinct_heads_and_sources(self):
        item = {'word':'амаргүй','lang_code':'mn','forms':[
            {'tags':['Mongolian'],'form':'ᠠᠮᠠᠷ ᠦᠭᠡᠢ'},
            {'tags':['error-unknown-tag'],'form':'ᠠᠮᠤᠷ ᠦᠭᠡᠢ'}]}
        self.path.write_text(json.dumps(item))
        idx.import_snapshot(self.db,'kaikki',self.path)
        self.assertEqual(idx.evidence(self.db,'амаргүй','ᠠᠮᠠᠷ ᠦᠭᠡᠢ')[1], 'kaikki')
        mismatch = idx.evidence(self.db,'амаргүй','ᠠᠮᠤᠷ ᠦᠭᠡᠢ')
        self.assertEqual(mismatch[1],'')
        self.assertIn('ᠠᠮᠠᠷ',mismatch[2])
        self.assertEqual(idx.import_snapshot(self.db,'kaikki',self.path),'cached')
        self.path.write_text('{"lang_code":"wrong","word":"a"}')
        with self.assertRaises(ValueError):
            idx.import_snapshot(self.db,'kaikki',self.path)
        self.assertEqual(idx.evidence(self.db,'амаргүй','ᠠᠮᠠᠷ ᠦᠭᠡᠢ')[1], 'kaikki')

    def test_whole_token_and_page_count(self):
        sample = """<mediawiki xmlns="urn:test"><siteinfo><dbname>mnwiktionary</dbname></siteinfo>
        <page><ns>0</ns><title>амар</title><revision><text>амаргүй амаргүй нэргүйд</text></revision></page>
        <page><ns>0</ns><title>амаргүй</title><redirect/><revision><text>нэргүй</text></revision></page>
        </mediawiki>"""
        self.path.write_bytes(bz2.compress(sample.encode()))
        idx.import_snapshot(self.db,'mnwiktionary',self.path)
        self.assertEqual(idx.evidence(self.db,'амаргүй','x')[:5],['','','',1,'амар'])
        self.assertEqual(idx.evidence(self.db,'нэргүй','x')[3],0)

    def test_no_case_suffix(self):
        self.assertFalse(idx.MONG.fullmatch('ᠠᠮᠠᠷ\u202fᠳᠤ'))
        self.assertNotEqual(idx.nfc('ᠥ᠌'),idx.nfc('ᠥ'))


try:
    import scrapy
except ImportError:
    scrapy = None


@unittest.skipUnless(scrapy, 'Use the crawler virtual environment')
class SnapshotTest(unittest.TestCase):
    def test_fail_closed(self):
        from lexicon_fetch import permitted
        url = 'https://kaikki.org/dictionary/Mongolian/test'
        rule = 'User-agent: *\nDisallow: /dictionary/search/'
        self.assertTrue(permitted(200,rule,url))
        self.assertFalse(permitted(503,rule,url))
        self.assertFalse(permitted(200,'<html>offline</html>',url))
        self.assertFalse(permitted(200,rule+'\nDisallow: /dictionary/',url))
        self.assertFalse(permitted(200,rule+'\nCrawl-delay: 90',url))

    def test_update_staged_and_validator_bound_to_content(self):
        from lexicon_fetch import URLS, save_snapshot, validators
        from scrapy.http import Response
        url = URLS['kaikki']
        def reply(word):
            return Response(url, body=json.dumps({'lang_code':'mn','word':word}).encode(),
                            headers={'ETag':'"test"'})
        with tempfile.TemporaryDirectory() as folder:
            target,meta = Path(folder)/'data',Path(folder)/'meta'
            self.assertEqual(save_snapshot('kaikki',reply('амаргүй'),target,meta),'validated')
            self.assertEqual(validators(meta,target,url),{'If-None-Match':'"test"'})
            self.assertEqual(save_snapshot('kaikki',reply('нэргүй'),target,meta),'staged')
            self.assertEqual(json.loads(target.read_text())['word'],'амаргүй')
            self.assertEqual(json.loads(Path(folder,'data.next').read_text())['word'],'нэргүй')
            target.write_text('corrupt')
            self.assertFalse(validators(meta,target,url))
