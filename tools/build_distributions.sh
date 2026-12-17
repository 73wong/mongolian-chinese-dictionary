#!/bin/sh
# Local debug builds only. No upload, signing key changes or Git operations.
set -eu
cd "$(dirname "$0")/.."
out=release/local-audit
mkdir -p "$out"
./gradlew :app:assembleDebug :app:buildVoicePack "$@"
cp app/build/outputs/apk/debug/app-debug.apk "$out/toli-full.apk"
cp app/build/outputs/voice/toli-voice-v1.zip "$out/"
cp "${TOLI_VOICE_V2:-app/build/outputs/voice/toli-voice-v2.zip}" "$out/toli-voice-v2.zip"
./gradlew --project-cache-dir .gradle/lite-project -Plite :app:assembleDebug "$@"
cp app/build/lite/outputs/apk/debug/app-debug.apk "$out/toli-lite.apk"
cd "$out"
python3 - <<'PY'
import hashlib
from pathlib import Path
from zipfile import ZipFile

with ZipFile('toli-voice-v2.zip') as pack:
    expected = {'assets/' + entry.filename: (entry.file_size, entry.CRC) for entry in pack.infolist()}

with Path('SHA256SUMS').open('w') as output:
    for name in ('toli-full.apk', 'toli-lite.apk', 'toli-voice-v1.zip', 'toli-voice-v2.zip'):
        with ZipFile(name) as archive:
            if name.endswith('.apk'):
                lite = name == 'toli-lite.apk'
                audio = {e.filename: (e.file_size, e.CRC) for e in archive.infolist()
                         if e.filename.startswith('assets/audio/')}
                if audio != ({} if lite else expected) or ('assets/dictionary.json' in archive.namelist()) == lite:
                    raise ValueError('Wrong assets in '+name)
                archive.getinfo('assets/dictionary.db')
        digest = hashlib.sha256()
        with open(name, 'rb') as stream:
            for chunk in iter(lambda:stream.read(1024*1024), b''):
                digest.update(chunk)
        print(digest.hexdigest(), name, sep='  ', file=output)
PY
cat SHA256SUMS
