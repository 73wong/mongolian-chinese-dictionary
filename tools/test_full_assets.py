import hashlib
import io
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest
from zipfile import ZipFile

from build_full_assets import verify_pack
from build_signed_release import check_audio


class FullAssetsTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.db = Path(folder.name) / "dictionary.db"
        with sqlite3.connect(self.db) as db:
            db.execute("CREATE TABLE entries (payload TEXT)")
            for stem in ("a", "b"):
                db.execute("INSERT INTO entries VALUES (?)", (
                    json.dumps({"audio_file": stem * 64 + ".mp3"}),))

    @staticmethod
    def create(names):
        stream = io.BytesIO()
        with ZipFile(stream, "w") as archive:
            for name in names:
                archive.writestr("audio/" + name, b"clip")
        content = stream.getvalue()
        return io.BytesIO(content), dict(bytes=len(content), files=len(names),
                                         sha256=hashlib.sha256(content).hexdigest())

    def test_opus_and_mp3_share_source_id_scheme(self):
        stream, pin = self.create(["a" * 64 + ".ogg", "b" * 64 + ".mp3"])
        verify_pack(stream, pin, self.db)
        with self.assertRaisesRegex(ValueError, "checksum"):
            verify_pack(io.BytesIO(b"!" + stream.getvalue()[1:]), pin, self.db)

    def test_invalid_or_incomplete_packs(self):
        for first, second, error in (
            ("a" * 64 + ".ogg", "../b.mp3", "inventory"),
            ("a" * 64 + ".ogg", "a" * 64 + ".mp3", "Duplicate"),
            ("a" * 64 + ".ogg", "c" * 64 + ".mp3", "Missing"),
        ):
            with self.subTest(error=error), self.assertRaisesRegex(ValueError, error):
                stream, pin = self.create([first, second])
                verify_pack(stream, pin, self.db)

    def test_final_apk_must_match_the_selected_edition(self):
        stem = 'a' * 64
        clip = 'assets/audio/' + stem + '.ogg'
        original = 'assets/audio/' + stem + '.mp3'
        stream, _ = self.create([stem + '.ogg'])
        apk = self.db.parent / 'test.apk'
        with ZipFile(stream) as pack:
            for lite, files, error in [
                (True, {}, None),
                (False, {clip: b'clip'}, None),
                (False, {original: b'old MP3'}, 'inventory'),
                (False, {clip: b'clip', original: b'old MP3'}, 'inventory'),
                (False, {clip: b'clip', 'assets/toli-voice-v2.zip': b'copy'}, 'inventory'),
                (False, {clip: b'edit'}, 'mismatch'),
                (True, {clip: b'clip'}, 'inventory'),
            ]:
                with self.subTest(lite=lite, files=files):
                    with ZipFile(apk, 'w') as out:
                        for name, data in files.items():
                            out.writestr(name, data)
                    if error:
                        with self.assertRaisesRegex(ValueError, error):
                            check_audio(apk, pack, lite=lite)
                    else:
                        check_audio(apk, pack, lite=lite)
