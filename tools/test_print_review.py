"""Regression checks for reviewed spellings and the bundled search index."""
import json
import sqlite3
import unittest

from build_dictionary_db import ASSETS, read


class PrintReviewTests(unittest.TestCase):
    def setUp(self):
        path = ASSETS / 'dictionary.db'
        self.db = sqlite3.connect(path.as_uri() + '?mode=ro', uri=True)
        self.addCleanup(self.db.close)

    def lookup(self, term):
        return {entry_id: json.loads(payload) for entry_id, payload in self.db.execute(
            'SELECT e.id,e.payload FROM search_values s JOIN entries e USING(pos) '
            'WHERE s.field=2 AND s.n=?', (term,))}

    def test_print_choices_only_index_the_approved_spelling(self):
        reviewed = {r['transliteration']: r for r in read('headword-corrections.json')
                    if r.get('source') == '蒙汉词典 p. 713'}
        for term in ('qubisumataGai', 'qubisul', 'qubisulta', 'qubisqaqu', 'qubisqal', 'qubisqaltu'):
            correction = reviewed[term]
            old = term + '～qo' + term[2:]
            self.assertEqual(correction['original_transliteration'], old)
            row = self.lookup(term)[correction['id']]
            self.assertNotIn('transliteration_aliases', row)
            self.assertEqual(row['transliteration'], term)
            self.assertEqual(row['mongolian'], correction['original_mongolian'])
            self.assertTrue(row['pronunciation_extra'])
            for query in (old, old.split('～')[1]):
                self.assertNotIn(correction['id'], self.lookup(query))

    def test_homonyms_and_references(self):
        for term in ('duGurmaG', 'duGurmaGlaqu'):
            rows = self.lookup(term)
            self.assertEqual({r['transliteration'] for r in rows.values()},
                             {term + ' /1', term + ' /2'})
            self.assertEqual(len({r['mongolian'] for r in rows.values()}), 1)
            self.assertEqual(len({r['definition'] for r in rows.values()}), 2)
        for term in ('duGtuciqu', 'duGturkilaqu'):
            row, = self.lookup(term).values()
            self.assertIn('拽、扽、掣 ②(频频)蹾', row['resolved_definition'])
        for term, target in [('duGulGaburi', 'duGulGar'), ('duGulGaburitai', 'duGulGartai')]:
            row, = self.lookup(term).values()
            other, = self.lookup(target).values()
            self.assertIn(other['mongolian'], row['definition'])
