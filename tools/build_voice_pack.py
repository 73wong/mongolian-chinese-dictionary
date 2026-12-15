"""Build the pinned offline voice ZIP from the restored source archive."""
import hashlib
import json
import sqlite3
from pathlib import Path
from zipfile import ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT/'app/src/main/assets'
OUTPUT = ROOT/'app/build/outputs/voice'


def build():
    OUTPUT.mkdir(parents=True, exist_ok=True)
    target = OUTPUT/'toli-voice-v1.zip'
    temp = target.with_suffix('.tmp')
    files = sorted((ASSETS/'audio').glob('*.mp3'))
    if len(files) != json.loads((ROOT/'data/manifest.json').read_text())['audio_files']:
        raise ValueError('Restore the complete audio folder before building')
    with sqlite3.connect((ASSETS/'dictionary.db').as_uri()+'?mode=ro', uri=True) as db:
        required = {json.loads(row).get('audio_file') for row, in db.execute('SELECT payload FROM entries')}
    if required - {None, ''} - {p.name for p in files}:
        raise ValueError('Missing recording referenced by compiled dictionary')
    with ZipFile(temp, 'w') as archive:
        for path in files:
            data = path.read_bytes()
            if not data or hashlib.sha256(data).hexdigest() != path.stem:
                raise ValueError('Bad recording: '+path.name)
            entry = ZipInfo('audio/'+path.name, (1980,1,1,0,0,0))
            entry.create_system = 3
            entry.external_attr = 0o100644 << 16
            archive.writestr(entry, data)
    digest = hashlib.sha256()
    with temp.open('rb') as stream:
        for chunk in iter(lambda:stream.read(1024*1024), b''):
            digest.update(chunk)
    spec = {'bytes':temp.stat().st_size, 'sha256':digest.hexdigest(), 'files':len(files)}
    print(json.dumps(spec, indent=2))
    if spec != json.loads((ROOT/'data/voice-v1.json').read_text()):
        raise ValueError('Unexpected voice ZIP. Check input data and pack version.')
    temp.replace(target)


if __name__ == '__main__':
    build()
