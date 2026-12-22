"""Read-only voice inventory + optional local compression pilot. No dictionary writes.

Requires Python with numpy, soundfile, mutagen. For the pilot also scipy and
FFmpeg with libopus. From the repo root run
python3 tools/voice_pilot.py --pilot 240 --ffmpeg /path/to/ffmpeg
"""

import argparse
import csv
import json
import math
from pathlib import Path
import random
import subprocess
from collections import Counter
from concurrent.futures import ProcessPoolExecutor, ThreadPoolExecutor

import numpy as np
import soundfile as sf
from mutagen.mp3 import MP3

ROOT = Path(__file__).resolve().parents[1]
AUDIO = ROOT / "app/src/main/assets/audio"
OUT = ROOT / "verification/voice-study"
FIELDS = "file bytes mtime_ns rate channels kbps identical duration lead tail active_db peak_db floor_db gain_db".split()


def db(p):
    return round(10 * math.log10(max(1e-12, float(p))), 2)


def inspect(path):
    samples, sr = sf.read(path, dtype="float32", always_2d=True)
    n, channels = samples.shape
    same = channels == 2 and np.array_equal(samples[:, 0], samples[:, 1])
    x = samples[:, 0] if same or channels == 1 else np.max(abs(samples), axis=1)
    # 10 ms frame energy; quiet margins are estimates, not word boundaries.
    size = sr // 100
    energy = np.mean(np.square(x[: n // size * size].reshape(-1, size)), axis=1)
    peak = db(float(np.max(abs(x))) ** 2)
    floor = db(np.percentile(energy, 10))
    gate = max(-55, min(-42, peak - 36))
    active = np.flatnonzero(energy >= 10 ** (gate / 10))
    lead = tail = 0
    if active.size:
        lead = active[0] * size / sr
        tail = max(0, n - (active[-1] + 1) * size) / sr
    level = db(energy[active].mean()) if active.size else -120
    gain = round(min(9, -2 - peak, max(-6, -21 - level)), 2)
    stat = path.stat()
    return dict(
        zip(
            FIELDS,
            [
                path.name,
                stat.st_size,
                stat.st_mtime_ns,
                sr,
                channels,
                round(MP3(path).info.bitrate / 1000),
                int(same),
                round(n / sr, 5),
                round(lead, 4),
                round(tail, 4),
                level,
                peak,
                floor,
                gain,
            ],
        )
    )


def inventory(workers):
    dest = OUT / "inventory.csv"
    cache = {}
    if dest.exists():
        with dest.open() as f:
            reader = csv.DictReader(f)
            if reader.fieldnames == FIELDS:
                cache = {r["file"]: r for r in reader}
    todo = []
    rows = []
    for p in sorted(AUDIO.glob("*.mp3")):
        stat = p.stat()
        old = cache.get(p.name)
        if (
            old
            and int(old["mtime_ns"]) == stat.st_mtime_ns
            and int(old["bytes"]) == stat.st_size
        ):
            rows.append(old)
        else:
            todo.append(p)
    if todo:
        with ProcessPoolExecutor(max_workers=workers) as executor:
            rows.extend(executor.map(inspect, todo, chunksize=64))
        rows.sort(key=lambda r: r["file"])
        tmp = dest.with_suffix(".tmp")
        with tmp.open("w", newline="") as f:
            w = csv.DictWriter(f, fieldnames=FIELDS)
            w.writeheader()
            w.writerows(rows)
        tmp.replace(dest)

    def col(c):
        return np.array([float(r[c]) for r in rows])

    dur = col("duration")
    margins = col("lead") + col("tail")
    summary = dict(
        files=len(rows),
        rescanned=len(todo),
        bytes=int(col("bytes").sum()),
        hours=round(dur.sum() / 3600, 3),
        identical=int(col("identical").sum()),
        formats=Counter(
            f"{r['rate']} Hz / {r['channels']} ch / {r['kbps']} kbps" for r in rows
        ),
        margin_percent=round(100 * margins.sum() / dur.sum(), 2),
        percentiles_10_50_90={
            k: np.percentile(col(k), [10, 50, 90]).round(2).tolist()
            for k in ("duration", "lead", "tail", "active_db", "floor_db", "peak_db")
        },
    )
    print(json.dumps(summary), flush=True)
    (OUT / "summary.json").write_text(json.dumps(summary, indent=2))
    return rows


def review_flags():
    with (ROOT / "data/voice-v2-protected.csv").open(encoding="utf-8-sig") as f:
        return {r["file"] for r in csv.DictReader(f)}


def trimmed(row):
    x, sr = sf.read(AUDIO / row["file"], always_2d=True)
    if x.shape[1] == 2 and not int(row["identical"]):
        raise ValueError("Do not downmix different channels without listening")
    x = x[:, 0]
    # Stricter trimming gate than the survey. Keep 120 ms before and 180 ms after.
    n = sr // 100
    e = np.mean(x[: len(x) // n * n].reshape(-1, n) ** 2, axis=1)
    idx = np.flatnonzero(e > 10 ** (-55 / 10))
    start, end = 0, len(x)
    if len(idx):
        left = max(0, (int(idx[0]) - 12) * n)
        right = min(len(x), (int(idx[-1]) + 19) * n)
        if right - left >= 0.38 * sr and right - left >= 0.25 * len(x):
            start, end = left, right

    return x, sr, start, end


def processed(row):
    from scipy.signal import resample_poly, sosfilt, butter

    x, sr, start, end = trimmed(row)
    # Gentle presence boost for listening comparison only; never infer phonemes.
    def equalize(v):
        y = sosfilt(butter(2, 62, fs=sr, btype="highpass", output="sos"), v)
        band = sosfilt(
            butter(
                1, [1500, min(4000, 0.43 * sr)], fs=sr, btype="bandpass", output="sos"
            ),
            y,
        )
        y = y + 0.24 * band
        return y * np.sqrt((v @ v) / max(1e-12, y @ y))

    def convert(v):
        g = math.gcd(sr, 24000)
        return resample_poly(v, 24000 // g, sr // g)

    frames = x[: len(x) // 2048 * 2048].reshape(-1, 2048)
    ps = np.sum(abs(np.fft.rfft(frames * np.hanning(2048))) ** 2, axis=0)
    freq = np.fft.rfftfreq(2048, 1 / sr)
    high = db(ps[freq >= 9000].sum() / max(ps.sum(), 1e-14))
    original = convert(x)
    cut = convert(x[start:end])
    enhanced = convert(equalize(x[start:end]))
    gain = min(
        10 ** (float(row["gain_db"]) / 20), 0.78 / max(np.max(abs(enhanced)), 0.001)
    )
    return [original, cut, enhanced * gain], (start / sr, (len(x) - end) / sr, high)


def protected_files(rows):
    flagged = review_flags()
    protected = {
        r["file"]
        for r in rows
        if r["file"] in flagged
        or int(r["rate"]) != 44100
        or not int(r["identical"])
        or int(r["kbps"]) != 128
    }
    return protected


def pilot(rows, args):
    import tempfile

    protected = protected_files(rows)
    candidates = [r for r in rows if r["file"] not in protected]
    keep = sum(int(r["bytes"]) for r in rows if r["file"] in protected)
    sample = random.Random(73).sample(candidates, min(args.pilot, len(candidates)))
    preview = ["292fa6e4be", "3ecc39b840", "8a7b643493", "2d9f29b938"]
    by_id = {r["file"][:10]: r for r in candidates}
    chosen = [by_id[k] for k in preview if k in by_id]
    modes = ["whole48", "trim48", "trim32", "bright48"]

    def encode(r):
        signals, edges = processed(r)
        with tempfile.TemporaryDirectory() as folder:
            paths = [Path(folder) / f"{m}.ogg" for m in modes]
            cmd = [args.ffmpeg, "-v", "error", "-nostdin"]
            for j, signal in enumerate(signals):
                wav = Path(folder) / f"{j}.wav"
                sf.write(wav, signal, 24000, subtype="PCM_24")
                cmd += ["-i", str(wav)]
            for path, track, rate in zip(paths, [0, 1, 1, 2], [48, 48, 32, 48]):
                cmd += [
                    "-map",
                    f"{track}:a",
                    "-map_metadata",
                    "-1",
                    "-c:a",
                    "libopus",
                    "-b:a",
                    f"{rate}k",
                    "-vbr",
                    "on",
                    "-application",
                    "audio",
                    "-threads",
                    "1",
                    str(path),
                ]
            subprocess.run(cmd, check=True)
            res = dict(
                file=r["file"],
                original=int(r["bytes"]),
                cut_front=round(edges[0], 3),
                cut_back=round(edges[1], 3),
                above_9k_db=edges[2],
            )
            for j, (m, path) in enumerate(zip(modes, paths)):
                dec, rate = sf.read(path)
                if (
                    not np.all(np.isfinite(dec))
                    or abs(len(dec) / rate - len(signals[[0, 1, 1, 2][j]]) / 24000)
                    > 0.01
                ):
                    raise ValueError("Decode length mismatch " + r["file"])
                res[m] = path.stat().st_size
                res[m + "_peak_db"] = db(float(np.max(abs(dec))) ** 2)
                if r in chosen:
                    (OUT / (r["file"][:10] + "-" + m + ".ogg")).write_bytes(
                        path.read_bytes()
                    )
            return res

    with ThreadPoolExecutor(max_workers=args.jobs) as pool:
        results = list(pool.map(encode, sample))
        list(pool.map(encode, [r for r in chosen if r not in sample]))
    with (OUT / "pilot.csv").open("w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=results[0].keys())
        w.writeheader()
        w.writerows(results)

    def total(key):
        return sum(r[key] for r in results)

    # Match the existing stored ZIP, with the same ASCII hash length and folder prefix.
    overhead = sum(76 + 2 * len(("audio/" + r["file"]).encode()) for r in rows) + 22
    total_bytes = sum(int(r["bytes"]) for r in rows)
    out = dict(
        files=len(results),
        protected=len(protected),
        sample_bytes=total("original"),
        sizes={m: total(m) for m in modes},
        projected_zip_MB={
            m: round(
                ((total_bytes - keep) * total(m) / total("original") + keep + overhead)
                / 1e6,
                1,
            )
            for m in modes
        },
        high_band_median_db=float(np.median([r["above_9k_db"] for r in results])),
        trim_seconds=round(total("cut_front") + total("cut_back"), 2),
        peaks_above_zero={
            m: sum(r[m + "_peak_db"] > 0 for r in results) for m in modes
        },
    )
    with (OUT / "review.csv").open("w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=FIELDS)
        w.writeheader()
        w.writerows(r for r in rows if r["file"] in protected)
    print(out)
    (OUT / "pilot.json").write_text(json.dumps(out, indent=2))
    if chosen:
        # Decoded A/B/C clips at matched word energy, no second lossy encoding.
        playlist = []
        for r in chosen:
            x, s = sf.read(AUDIO / r["file"], always_2d=True)
            from scipy.signal import resample_poly

            g = math.gcd(s, 48000)
            originals = resample_poly(x[:, 0], 48000 // g, s // g)
            clips = [originals]
            for m in ("trim48", "bright48"):
                data, sr = sf.read(OUT / (r["file"][:10] + "-" + m + ".ogg"))
                g = math.gcd(sr, 48000)
                clip = resample_poly(data, 48000 // g, sr // g)
                if abs(len(clip) / 48000 - len(data) / sr) > 0.001:
                    raise ValueError("Unexpected preview speed")
                clips.append(clip)
            for clip in clips:
                level = np.sqrt(np.sum(clip**2) / np.sum(originals**2))
                playlist.extend([clip / level, np.zeros(14000)])
            playlist.append(np.zeros(26500))
        samples = np.concatenate(playlist)
        sf.write(OUT / "compare.wav", samples * 0.88 / np.max(np.abs(samples)), 48000)


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--jobs", type=int, default=3)
    ap.add_argument("--pilot", type=int, default=0)
    ap.add_argument("--ffmpeg", default="ffmpeg")
    args = ap.parse_args()
    OUT.mkdir(parents=True, exist_ok=True)
    records = inventory(args.jobs)
    if args.pilot > 0:
        pilot(records, args)
