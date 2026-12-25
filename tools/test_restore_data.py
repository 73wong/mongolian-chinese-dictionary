import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile

from restore_data import digest, restore, verify_input


class RestoreTests(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        root = Path(folder.name)
        self.assets = root / "assets"
        self.assets.mkdir()
        self.target = self.assets / "dictionary.json"
        self.archive = root / "base.zip"
        self.data = json.dumps([{"id": "test"}]).encode()
        with ZipFile(self.archive, "w") as z:
            z.writestr("dictionary.json", self.data)
        self.overlay = self.assets / "example.json"
        self.overlay.write_text("[]")
        self.pin = dict(archive_bytes=self.archive.stat().st_size,
                        archive_sha256=digest(self.archive),
                        dictionary_sha256=hashlib.sha256(self.data).hexdigest(),
                        source_dictionary_sha256=hashlib.sha256(b"[]").hexdigest(),
                        entries=1, audio_entries=0,
                        merged_inputs={self.overlay.name: digest(self.overlay)})

    def test_restore_is_repeatable_and_rejects_stale_inputs(self):
        for _ in range(2):
            restore(self.archive, self.assets, self.pin)
        verify_input(self.assets, self.pin)
        self.overlay.write_text("[1]")
        with self.assertRaisesRegex(ValueError, "changed"):
            verify_input(self.assets, self.pin)
        self.target.write_text("local")
        with self.assertRaises(FileExistsError):
            restore(self.archive, self.assets, self.pin)
        self.assertEqual(self.target.read_text(), "local")

    def test_corrupt_and_legacy_data_do_not_install(self):
        self.archive.write_bytes(b"invalid")
        with self.assertRaisesRegex(ValueError, "checksum"):
            restore(self.archive, self.assets, self.pin)
        self.assertFalse(self.target.exists())

    def test_only_pinned_source_is_read_from_apk(self):
        apk = self.archive.with_suffix(".apk")
        with ZipFile(apk, "w") as z:
            z.writestr("assets/dictionary.json", b"[]")
            z.writestr("../unexpected", b"ignored")
        restore(apk, self.assets, self.pin)
        verify_input(self.assets, self.pin)
        self.assertEqual(len(list(self.assets.iterdir())), 2)
        self.assertFalse((self.assets.parent / "unexpected").exists())
