"""Stage an APK asset tree without the raw dictionary, audio, or SQLite indexes."""
import hashlib
import shutil
import sqlite3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT/'app/src/main/assets'
OUTPUT = ROOT/'app/build/lite-assets'


def stage():
    if OUTPUT.exists():
        shutil.rmtree(OUTPUT)
    shutil.copytree(ASSETS, OUTPUT, ignore=shutil.ignore_patterns(
        'audio', 'dictionary.json', 'dictionary.db*', 'dictionary-db-version.txt', '.DS_Store'))
    target = OUTPUT/'dictionary.db'
    shutil.copyfile(ASSETS/'dictionary.db', target)
    with sqlite3.connect(target, isolation_level=None) as db:
        for column in ('n','c','f','fc'):
            db.execute('DROP INDEX search_'+column)
        db.execute('VACUUM')
    db.close()
    digest = hashlib.sha256(target.read_bytes()).hexdigest()
    (OUTPUT/'dictionary-db-version.txt').write_text(digest+'\n')


if __name__ == '__main__':
    stage()
