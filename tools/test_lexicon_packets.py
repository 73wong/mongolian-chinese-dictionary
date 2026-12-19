import csv
from pathlib import Path
import sqlite3
from tempfile import TemporaryDirectory
import unittest

from lexicon_packets import (read, screen, short_ids, pointer_target,
                             export, excerpt, expand, record, classify)
from benchmark_lexicon import measure


class PacketTests(unittest.TestCase):
    def setUp(self):
        work = TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        self.row = dict(id='entry-abcdef1', mongolian='ᠠ', transliteration='a',
                        pronunciation_extra='малгай', definition='〔名〕ᠮᠠᠯᠠᠭᠠᠢ (本段:808a)')
        self.peer = dict(id='entry-abcdef2', mongolian='ᠮᠠᠯᠠᠭᠠᠢ', transliteration='malaGai',
                         pronunciation_extra='малгай', definition='〔名〕帽子。', source_page='808a')
        self.db = self.root/'input.db'
        self.source = self.root/'source.db'
        self.tsv = self.root/'leads.tsv'
        import json
        con = sqlite3.connect(self.db)
        con.execute('CREATE TABLE entries(id,payload)')
        con.executemany('INSERT INTO entries VALUES (?,?)',
                        [(r['id'],json.dumps(r)) for r in (self.row,self.peer)])
        con.commit()
        con.close()
        con = sqlite3.connect(self.source)
        con.execute('CREATE TABLE gloss(id,word,text)')
        con.execute("INSERT INTO gloss VALUES (1,'малгай','1. Малгай: жишээ; 2. [шилжсэн] Орой')")
        con.commit()
        con.close()
        lead = {k:self.row[k] for k in ('id','mongolian','transliteration','definition')}
        lead.update(current='малгай',flags='sense_gap',current_sense_ids='1',
                    candidates_with_ids='',zh_title_leads='')
        with self.tsv.open('w',newline='',encoding='utf8') as f:
            writer = csv.DictWriter(f,fieldnames=lead,delimiter='\t')
            writer.writeheader()
            writer.writerow(lead)

    def run_screen(self, cache=None):
        return screen(self.tsv,self.db,{self.row['id']},cache,self.source)

    def test_only_unambiguous_reference(self):
        self.assertEqual(pointer_target(self.row,[self.peer]),self.peer['id'])
        self.assertIsNone(pointer_target(self.row,[self.peer,dict(self.peer,id='ambiguous')]))
        for change in (dict(source_page='808b'),dict(pronunciation_extra='ном'),
                       dict(definition='〔名〕→ ᠠ'),dict(definition='〔名〕■'),
                       dict(definition='〔形〕好的。')):
            self.assertIsNone(pointer_target(self.row,[dict(self.peer,**change)]))
        self.assertEqual(classify(dict(flags='sense_gap'),dict(definition='〔名〕子，糜子。'),{}),'字形编号')

    def test_no_auto_approval_or_label_leak(self):
        before = self.db.read_bytes()
        data = self.run_screen()
        eid = self.row['id']
        self.assertEqual(data[0][eid]['target'], self.peer['id'])
        self.assertEqual(export(self.root,data,{eid:1.0})[0],[eid])
        self.assertEqual(before,self.db.read_bytes())
        with self.assertRaises(ValueError):
            screen(self.tsv,self.db,{eid,self.peer['id']},source=self.source)
        self.assertEqual(len(set(short_ids([eid,self.peer['id']]).values())),2)

    def test_invalidations_and_open_cases(self):
        eid = self.row['id']
        data = self.run_screen()
        export(self.root,data)
        path = self.root/'cache.json'
        d = dict(id=eid,key=data[0][eid]['ev']['key'],status='deferred',reason='查证')
        for wrong in (dict(key='bad'),dict(reason=''),dict(status='changed')):
            with self.assertRaises(ValueError):
                record(self.root,[dict(d,**wrong)],path)
            self.assertFalse(path.exists())
        record(self.root,[d],path)
        self.assertEqual(self.run_screen(read(path))[0][eid]['state'],'deferred')
        con = sqlite3.connect(self.source)
        con.execute("UPDATE gloss SET text=text||' шинэ'")
        con.commit()
        con.close()
        self.assertEqual(self.run_screen(read(path))[0][eid]['state'],'next')

    def test_delta_keeps_missing_context(self):
        items, rows, gloss = self.run_screen()
        eid = self.row['id']
        detail = dict(code='abc',**expand(eid,items[eid],rows,gloss))
        self.assertIn('帽子',excerpt(detail,True))
        self.assertNotIn('жишээ',excerpt(detail))
        self.assertIn('жишээ',detail['senses']['1'][1])
        detail['senses']['1'] = ['малгай','А'*150+' сүүл']
        self.assertIn('сүүл',excerpt(detail,True))
        self.assertEqual(measure(['a','b','c'],{'a','c'})['mean_position'],2)
