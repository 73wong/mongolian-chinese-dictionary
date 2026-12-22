import json
from pathlib import Path
import tempfile
import unittest

import check_asset_limits as cal


class AssetLimitsTests(unittest.TestCase):
    def test_java_caps_match_registry(self):
        errors = cal.verify_java_caps()
        self.assertEqual(errors, [], f'Java cap mismatch: {errors}')
        caps = {item['asset']: item['limit'] for item in cal.scan_java_asset_caps()}
        for streamed in ('supplemental-entries.json', 'headword-corrections.json',
                         'pronunciation-corrections.json', 'cyrillic-additions.json',
                         'cyrillic-corrections.json', 'reference-resolutions.json',
                         'definition-corrections.json'):
            self.assertNotIn(streamed, caps)
        self.assertEqual(caps['optional-n-forms.json'], 1024 * 1024)
        self.assertEqual(caps['ui-en.json'], 200_000)
        self.assertEqual(caps['input-guide.json'], 200_000)
        self.assertEqual(caps['dictionary-db-version.txt'], 1024)

    def test_threshold_classification_and_candidate_guard(self):
        self.assertEqual(cal.classify(1000, 799, 10)[0], 'OK')
        self.assertEqual(cal.classify(1000, 800, 10)[0], 'WARN')
        self.assertEqual(cal.classify(1000, 850, 200)[0], 'CRITICAL')  # rem 150 < delta 200
        self.assertEqual(cal.classify(1000, 900, 10)[0], 'CRITICAL')
        self.assertEqual(cal.classify(1000, 1001, 10)[0], 'BLOCKED')
        self.assertEqual(cal.classify(None, 5_000_000, 2_000_000)[0], 'STREAMING')

        with tempfile.TemporaryDirectory() as tmp:
            assets = Path(tmp)
            (assets / 'definition-corrections.json').write_bytes(b'x' * 950_000)
            (assets / 'ui-en.json').write_bytes(b'x' * 195_000)
            over_1mib = cal.check_candidate_write(
                'definition-corrections.json', b'y' * 1_200_000,
                assets_dir=assets, baseline_sizes={'definition-corrections.json': 950_000},
            )
            self.assertEqual(over_1mib.status, 'STREAMING')
            self.assertEqual(over_1mib.delta_bytes, 250_000)
            with self.assertRaises(ValueError):
                cal.check_candidate_write(
                    'ui-en.json', b'y' * 200_001,
                    assets_dir=assets, baseline_sizes={'ui-en.json': 195_000},
                )
            with self.assertRaises(ValueError):
                cal.check_candidate_write(
                    'ui-en.json', b'y' * 198_000,
                    assets_dir=assets, baseline_sizes={'ui-en.json': 195_000},
                )  # 99% >= 90% and rem 2000 < delta 3000


if __name__ == '__main__':
    unittest.main()
