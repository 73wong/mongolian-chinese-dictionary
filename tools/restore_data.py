"""Restore a verified text baseline without touching existing audio or local edits."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import tempfile
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"


def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def verify_input(assets, manifest):
    path = assets / "dictionary.json"
    actual = digest(path)
    if actual == manifest["source_dictionary_sha256"]:
        return  # Original lab input. All overlays are applied from scratch.
    if actual != manifest["dictionary_sha256"]:
        raise ValueError("Unrecognized dictionary.json. See docs/building.md for the pinned base.")
    for name, expected in manifest["merged_inputs"].items():
        if digest(assets / name) != expected:
            raise ValueError(f"{name} changed since the snapshot. Rebuild from the lab source "
                             "or restore from the v1.6.0 full APK in a clean checkout.")


def restore(archive, assets, manifest):
    # The signed full APK also contains the original pre-merge source for maintainers.
    source = archive.suffix.lower() == ".apk"
    name = "assets/dictionary.json" if source else "dictionary.json"
    key = "source_dictionary_sha256" if source else "dictionary_sha256"
    if not source and (archive.stat().st_size != manifest["archive_bytes"] or
                       digest(archive) != manifest["archive_sha256"]):
        raise ValueError("Base ZIP checksum mismatch. See data/manifest.json.")
    with ZipFile(archive) as z:
        if z.namelist().count(name) != 1 or (not source and len(z.infolist()) != 1):
            raise ValueError("Unexpected dictionary archive contents")
        if z.getinfo(name).file_size > 100 * 1024 * 1024:
            raise ValueError("Dictionary too large")
        data = z.read(name)
    if hashlib.sha256(data).hexdigest() != manifest[key]:
        raise ValueError("Dictionary checksum mismatch")
    rows = json.loads(data)
    if not source and (len(rows) != manifest["entries"] or
                       sum(bool(r.get("audio_file")) for r in rows) != manifest["audio_entries"]):
        raise ValueError("Dictionary inventory mismatch")
    assets.mkdir(parents=True, exist_ok=True)
    target = assets / "dictionary.json"
    with tempfile.TemporaryDirectory(dir=assets) as tmp:
        stage = Path(tmp) / target.name
        stage.write_bytes(data)
        try:
            os.link(stage, target)
        except FileExistsError:
            if digest(target) != manifest[key]:
                raise FileExistsError("Existing dictionary differs. Use a fresh checkout.") from None
    print(f"Verified {len(rows)} base records. Audio is supplied separately.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    args = parser.parse_args()
    restore(args.archive, ASSETS, json.loads((ROOT / "data/manifest.json").read_bytes()))
