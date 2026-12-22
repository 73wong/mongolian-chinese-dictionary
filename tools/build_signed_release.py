#!/usr/bin/env python3
"""Build both release APKs and apply the maintainer's Android 13 key rotation."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
from zipfile import ZipFile

from build_full_assets import ASSETS, DEFAULT_PACK, verify_pack
from check_asset_limits import preflight_summary

ROOT = Path(__file__).resolve().parents[1]
KEYS = Path.home() / '.android/toli-signing'
SDK = Path(os.environ.get('ANDROID_HOME', Path.home() / 'Library/Android/sdk'))
SIGNER = SDK / 'build-tools/36.0.0/apksigner'
OUT = ROOT / 'release/signed-local'
OLD = '9e6d94a013d323e9a30df9a282bc38c173de98b3ca38a489f6715c743ef912bf'
NEW = 'd32d03244a4cc2f6f48647c0dd2e06c4719a501e6c3a33b58dafe103959b4a0e'
VOICE = 'toli-voice-v2.zip'


def check_audio(apk, pack, *, lite):
    """Check final APK contents, even when Gradle reuses a cached build."""
    with ZipFile(apk) as archive:
        names = archive.namelist()
        audio = [n for n in names if n.startswith('assets/audio/')
                 or n.lower().endswith(('.mp3', '.ogg', '.wav', '.m4a', '.zip'))]
        expected = [] if lite else ['assets/' + n for n in pack.namelist()]
        if sorted(audio) != sorted(expected):
            raise ValueError(f'Wrong audio inventory in {apk.name}')
        for name in expected:
            if archive.read(name) != pack.read(name[len('assets/'):]):
                raise ValueError(f'Audio mismatch in {apk.name}: {name}')


def prepare_assets(directory, voice):
    pin = json.loads((ROOT / 'data/voice-v2.json').read_text())
    shutil.copyfile(voice, directory / VOICE)
    with (directory / VOICE).open('rb') as stream:
        verify_pack(stream, pin, ASSETS / 'dictionary.db')
        with ZipFile(stream) as pack:
            sums = []
            for variant in ('full', 'lite'):
                apk = directory / f'toli-{variant}.apk'
                sums.append(verify(apk))
                check_audio(apk, pack, lite=variant == 'lite')
                print(f'{apk.name}: {apk.stat().st_size / 1e6:.1f} MB, audio verified')
    sums.append(f"{pin['sha256']}  {VOICE}\n")
    (directory / 'SHA256SUMS').write_text(''.join(sums), encoding='ascii')


def sign(unsigned, signed):
    password = subprocess.check_output([
        '/usr/bin/security', 'find-generic-password', '-s',
        'org.example.mongoldictionary.release', '-a', 'toli-signing', '-w'
    ]).rstrip(b'\n')
    if not password:
        raise SystemExit('Empty signing password')
    # apksigner reads one line per store. Never put credentials in argv or Gradle.
    subprocess.run([
        SIGNER, 'sign', '--debuggable-apk-permitted', 'false',
        '--v4-signing-enabled', 'false', '--rotation-min-sdk-version', '33',
        '--lineage', KEYS / 'lineage.bin',
        '--ks', KEYS / 'legacy.p12', '--ks-key-alias', 'legacy', '--ks-pass', 'stdin',
        '--next-signer',
        '--ks', KEYS / 'release.p12', '--ks-key-alias', 'toli', '--ks-pass', 'stdin',
        '--out', signed, unsigned
    ], input=(password + b'\n') * 2, check=True)


def verify(apk):
    # Build Tools 36 prints both v3 and v3.1 ranges even with --min-sdk-version 33.
    certs = subprocess.check_output([SIGNER, 'verify', '--print-certs', apk], text=True)
    actual = sorted(line for line in certs.splitlines()
                    if line.startswith('Signer ') and 'certificate SHA-256 digest:' in line)
    expected = [
        f'Signer (minSdkVersion=24, maxSdkVersion=32) certificate SHA-256 digest: {OLD}',
        f'Signer (minSdkVersion=33, maxSdkVersion=2147483647) certificate SHA-256 digest: {NEW}',
    ]
    if actual != expected:
        raise SystemExit(f'Unexpected signing certificates for {apk.name}: {actual}')
    print(apk.name, *actual, sep='\n')
    digest = hashlib.sha256()
    with apk.open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    return f'{digest.hexdigest()}  {apk.name}\n'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--offline', action='store_true', help='Use only cached Gradle dependencies')
    args = parser.parse_args()
    for path in (SIGNER, KEYS / 'legacy.p12', KEYS / 'release.p12', KEYS / 'lineage.bin'):
        if not path.is_file():
            raise SystemExit(f'Missing {path}. See docs/signing.md')
    _, preflight_errors, preflight_lines = preflight_summary(ASSETS, verify_java=True, show_all=False)
    for line in preflight_lines:
        print('Preflight:', line)
    if preflight_errors:
        raise SystemExit('\n'.join(preflight_errors))
    gradle = [ROOT / 'gradlew'] + (['--offline'] if args.offline else [])
    subprocess.run([*gradle, ':app:assembleRelease'], cwd=ROOT, check=True)
    subprocess.run([*gradle, '--project-cache-dir', '.gradle/lite-project',
                    '-Plite', ':app:assembleRelease'], cwd=ROOT, check=True)
    OUT.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=OUT) as temp:
        for variant, folder in [('full', 'app/build'), ('lite', 'app/build/lite')]:
            signed = Path(temp) / f'toli-{variant}.apk'
            sign(ROOT / folder / 'outputs/apk/release/app-release-unsigned.apk', signed)
        voice = Path(os.environ.get('TOLI_VOICE_V2', DEFAULT_PACK)).expanduser()
        prepare_assets(Path(temp), ROOT / voice)
        for name in ('toli-full.apk', 'toli-lite.apk', VOICE, 'SHA256SUMS'):
            (Path(temp) / name).replace(OUT / name)
    print(f'Verified release assets in {OUT}')


if __name__ == '__main__':
    main()
