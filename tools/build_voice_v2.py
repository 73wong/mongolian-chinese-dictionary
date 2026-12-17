"""Build an independently pinned Opus pack, keeping the original audio IDs."""

import argparse
import csv
import hashlib
import io
import json
import math
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path
import sqlite3
import subprocess
import tempfile
from zipfile import ZipFile, ZipInfo

import numpy as np
import soundfile as sf
from scipy.signal import resample_poly
from voice_pilot import AUDIO, ROOT, OUT, inventory, protected_files, trimmed

OUTPUT = ROOT / "app/build/outputs/voice"
PIN = ROOT / "data/voice-v2.json"


def encode(job):
    row, protected, ffmpeg = job
    src = AUDIO / row["file"]
    data = src.read_bytes()
    if not data or hashlib.sha256(data).hexdigest() != src.stem:
        raise ValueError("Source mismatch " + src.name)
    name = src.name
    front = back = 0
    reason = "protected" if protected else ""
    if not protected:
        x, sr, left, right = trimmed(row)
        g = math.gcd(sr, 24000)
        pcm = resample_poly(x[left:right], 24000 // g, sr // g)
        cmd = [
            ffmpeg,
            "-v",
            "error",
            "-nostdin",
            "-f",
            "f32le",
            "-ar",
            "24000",
            "-ac",
            "1",
            "-i",
            "pipe:0",
            "-map_metadata",
            "-1",
            "-c:a",
            "libopus",
            "-b:a",
            "48k",
            "-vbr",
            "on",
            "-application",
            "audio",
            "-threads",
            "1",
            "-bitexact",
            "-f",
            "ogg",
            "pipe:1",
        ]
        ogg = subprocess.run(
            cmd, input=pcm.astype("<f4").tobytes(), stdout=subprocess.PIPE, check=True
        ).stdout
        decoded, rate = sf.read(io.BytesIO(ogg))
        if (
            decoded.ndim != 1
            or not np.isfinite(decoded).all()
            or abs(len(decoded) / rate - len(pcm) / 24000) > 0.001
            or b"OpusHead" not in ogg[:64]
        ):
            raise ValueError("Decode mismatch " + src.name)
        if np.max(np.abs(decoded)) >= 1 or not np.any(decoded):
            reason = "unsafe peak"
        else:
            data, name = ogg, src.stem + ".ogg"
            front, back = round(left / sr, 5), round((len(x) - right) / sr, 5)
    return data, dict(
        file=name,
        bytes=len(data),
        start_cut=front,
        end_cut=back,
        original_reason=reason,
    )


def specification(path, count):
    digest = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1048576), b""):
            digest.update(chunk)
    return dict(bytes=path.stat().st_size, sha256=digest.hexdigest(), files=count)


def build(args):
    OUTPUT.mkdir(parents=True, exist_ok=True)
    OUT.mkdir(parents=True, exist_ok=True)
    rows = inventory(args.jobs)
    protected = protected_files(rows)
    names = {r["file"] for r in rows}
    if (
        len(names)
        != json.loads((ROOT / "data/manifest.json").read_text())["audio_files"]
    ):
        raise ValueError("Incomplete audio folder")
    with sqlite3.connect(
        (AUDIO.parent / "dictionary.db").as_uri() + "?mode=ro", uri=True
    ) as db:
        required = {
            json.loads(row).get("audio_file")
            for (row,) in db.execute("SELECT payload FROM entries")
        }
    if required - {None, ""} - names:
        raise ValueError("Missing audio references")
    target = OUTPUT / "toli-voice-v2.zip"
    if not args.candidate and not args.rebuild and target.is_file():
        if specification(target, len(rows)) == json.loads(PIN.read_text()):
            with ZipFile(target) as archive:
                if {Path(n).stem + ".mp3" for n in archive.namelist()} != names:
                    raise ValueError("Cached pack does not match source IDs")
            print("Reusing verified", target)
            return
    jobs = [(r, r["file"] in protected, args.ffmpeg) for r in rows]
    with tempfile.TemporaryDirectory(dir=OUTPUT) as folder:
        path = Path(folder) / "voice.zip"
        report = []
        with (
            ZipFile(path, "w") as archive,
            ProcessPoolExecutor(max_workers=args.jobs) as pool,
        ):
            for data, record in pool.map(encode, jobs, chunksize=12):
                entry = ZipInfo("audio/" + record["file"])
                entry.create_system = 3
                entry.external_attr = 0o100644 << 16
                archive.writestr(entry, data)
                report.append(record)
                if len(report) % 2000 == 0:
                    print(len(report), "of", len(rows), flush=True)
        with ZipFile(path) as archive:
            if archive.testzip() is not None:
                raise ValueError("Corrupt voice ZIP")
        spec = specification(path, len(rows))
        text = json.dumps(spec, indent=2) + "\n"
        with (OUT / "v2.csv").open("w", newline="") as f:
            w = csv.DictWriter(f, fieldnames=report[0].keys())
            w.writeheader()
            w.writerows(report)
        print(text, "MP3 retained:", sum(bool(r["original_reason"]) for r in report))
        if args.candidate:
            (OUT / "voice-v2.json").write_text(text)
            path.replace(OUTPUT / "candidate-v2.zip")
        elif spec == json.loads(PIN.read_text()):
            path.replace(target)
        else:
            raise ValueError(
                "Voice v2 pin mismatch. Check encoder versions and input files."
            )


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--candidate",
        action="store_true",
        help="Write a separate candidate without changing release pins",
    )
    parser.add_argument("--ffmpeg", default="ffmpeg")
    parser.add_argument(
        "--rebuild",
        action="store_true",
        help="Re-encode even when a verified pack is available",
    )
    parser.add_argument("--jobs", type=int, default=4)
    build(parser.parse_args())
