"""Stage a full offline asset tree from the pinned v2 pack, never from raw MP3s."""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import sqlite3
import subprocess
import sys
from zipfile import ZipFile

from build_dictionary_db import merged_base

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
OUTPUT = ROOT / "app/build/full-assets"
DEFAULT_PACK = ROOT / "app/build/outputs/voice/toli-voice-v2.zip"


def verify_pack(stream, pin, database):
    digest = hashlib.sha256()
    for chunk in iter(lambda: stream.read(1024 * 1024), b""):
        digest.update(chunk)
    if stream.tell() != pin["bytes"] or digest.hexdigest() != pin["sha256"]:
        raise ValueError("Voice v2 checksum mismatch. Check TOLI_VOICE_V2 and data/voice-v2.json.")
    with ZipFile(stream) as archive:
        names = archive.namelist()
        if len(names) != pin["files"] or any(
            not re.fullmatch(r"audio/[a-f0-9]{64}\.(ogg|mp3)", name) for name in names
        ):
            raise ValueError("Invalid voice v2 inventory")
        ids = {Path(name).stem + ".mp3" for name in names}
        if len(ids) != len(names):
            raise ValueError("Duplicate voice IDs")
    with sqlite3.connect(database.as_uri() + "?mode=ro", uri=True) as db:
        for (row,) in db.execute("SELECT payload FROM entries"):
            name = json.loads(row).get("audio_file")
            if name and name not in ids:
                raise ValueError("Missing voice v2 recording: " + name)


def stage():
    pack = Path(os.environ.get("TOLI_VOICE_V2", DEFAULT_PACK)).expanduser()
    if not pack.is_file():
        if "TOLI_VOICE_V2" in os.environ:
            raise FileNotFoundError(pack)
        print("No cached voice pack. Set TOLI_VOICE_V2 to the official ZIP or install "
              "tools/requirements-voice.txt and FFmpeg with libopus to encode locally.", flush=True)
        subprocess.run([sys.executable, str(ROOT / "tools/build_voice_v2.py"),
                        "--ffmpeg", os.environ.get("FFMPEG", "ffmpeg")], check=True)
    pin = json.loads((ROOT / "data/voice-v2.json").read_text())
    with pack.open("rb") as stream:
        verify_pack(stream, pin, ASSETS / "dictionary.db")
        if OUTPUT.exists():
            shutil.rmtree(OUTPUT)
        shutil.copytree(ASSETS, OUTPUT, ignore=shutil.ignore_patterns(
            "audio", "dictionary.json", "dictionary.db-*", "dictionary.db.tmp", ".DS_Store"))
        # Keep intermediate reference targets for the independent Android JSON loader.
        rows, _, _ = merged_base()
        with (OUTPUT / "dictionary.json").open("w", encoding="utf-8") as out:
            json.dump(rows, out, ensure_ascii=False, separators=(",", ":"))
        # Direct assets allow playback without unpacking the entire ZIP on the phone.
        with ZipFile(stream) as archive:
            archive.extractall(OUTPUT)
    print("Staged", pin["files"], "verified v2 recordings")


if __name__ == "__main__":
    stage()
