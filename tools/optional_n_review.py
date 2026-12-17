"""Local-only review of optional-n forms. Never update dictionary assets."""
import argparse
import json
import re
import sqlite3
import threading
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit, parse_qs

from review_workstation import ROOT, DICT_DB, REVIEW, load_json, save_json_atomic, lookup_local

ASSETS = DICT_DB.parent
PAGE = Path(__file__).with_suffix('.html')
RECORDS = REVIEW / 'optional-n-decisions.json'
MARK = '(᠊ᠨ)'
NA = 'ᠨ'


def queue(db=DICT_DB):
    result = []
    with sqlite3.connect(db.resolve().as_uri() + '?mode=ro', uri=True) as conn:
        for payload, in conn.execute("SELECT payload FROM entries ORDER BY pos"):
            row = json.loads(payload)
            head = row['mongolian']
            current = row.get('with_n', '')
            if not (current or head.endswith(MARK)):
                continue
            base = head.removesuffix(MARK)
            kind = ('missing' if not current else 'append' if current == base + NA else
                    'mvs' if '\u180e' in base and current == base.replace('\u180e', '') + NA else 'special')
            audio = row.get('audio_file', '')
            if not re.fullmatch(r'[a-f0-9]{64}\.mp3', audio) or not (ASSETS/'audio'/audio).is_file():
                audio = ''
            result.append(dict(id=row['id'], head=head, base=base, current=current, kind=kind,
                               tr=row['transliteration'], cy=row.get('pronunciation_extra', ''),
                               gloss=row.get('resolved_definition') or row['definition'],
                               page=row.get('source_page', ''), audio=audio))
    order = ['missing', 'special', 'mvs', 'append']
    return sorted(result, key=lambda x: order.index(x['kind']))


def decision(row, obj):
    state = obj.get('state')
    value = obj.get('value')
    note = obj.get('note')
    if state not in ('draft', 'accept', 'hold', 'keep'):
        raise ValueError('未知状态')
    if not isinstance(value, str) or len(value) > 160 or not isinstance(note, str) or len(note) > 3000:
        raise ValueError('请检查输入长度')
    if state == 'accept' and not re.fullmatch('[ᠠ-ᡂ][᠋-᠏ᠠ-ᡂ]*ᠨ[᠋-᠍᠏]?', value):
        raise ValueError('请核实完整的带 n 蒙古文，去掉空格或拉丁字母。')
    return dict(head=row['head'], tr=row['tr'], before=row['current'],
                value=value, state=state, note=note)


class ReviewServer(ThreadingHTTPServer):
    def __init__(self, port, items, path=RECORDS):
        self.rows = {x['id']: x for x in items}
        self.audio = {x['audio'] for x in items if x['audio']}
        self.path = path
        self.log = load_json(path, {})
        self.lock = threading.Lock()
        super().__init__(('127.0.0.1', port), Handler)
        self.host = f'127.0.0.1:{self.server_port}'


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass

    def reply(self, obj, mime='application/json; charset=utf-8', code=200):
        data = obj if isinstance(obj, bytes) else json.dumps(obj, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header('Content-Type', mime)
        self.send_header('Content-Length', str(len(data)))
        self.send_header('Cache-Control', 'no-cache')
        self.send_header('X-Content-Type-Options', 'nosniff')
        self.send_header('Content-Security-Policy', "default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'")
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.headers.get('Host') != self.server.host:
            return self.send_error(403)
        url = urlsplit(self.path)
        if url.path == '/':
            return self.reply(PAGE.read_bytes(), 'text/html; charset=utf-8')
        if url.path == '/favicon.ico':
            return self.reply(b'', 'image/x-icon', code=204)
        if url.path == '/font.ttf':
            return self.reply((ASSETS/'fonts/MongolianUniversalWhite.ttf').read_bytes(), 'font/ttf')
        if url.path == '/queue':
            return self.reply(dict(items=list(self.server.rows.values()), log=self.server.log))
        if url.path == '/lookup':
            q = parse_qs(url.query).get('q', [''])[0][:100]
            try:
                return self.reply(lookup_local(q))
            except (sqlite3.Error, OverflowError):
                return self.reply({'error': '请检查查询内容或本地词库'}, code=400)
        if url.path.startswith('/audio/') and url.path[7:] in self.server.audio:
            return self.reply((ASSETS/url.path[1:]).read_bytes(), 'audio/mpeg')
        self.send_error(404)

    def do_POST(self):
        srv = self.server
        if (self.path != '/save' or self.headers.get('Host') != srv.host or
                self.headers.get('Origin') != 'http://' + srv.host or
                self.headers.get_content_type() != 'application/json'):
            return self.send_error(403)
        try:
            length = int(self.headers.get('Content-Length', '0'))
            if not 0 < length <= 32768:
                raise ValueError('记录过长')
            obj = json.loads(self.rfile.read(length))
            if not isinstance(obj, dict):
                raise ValueError('无效记录')
            key = obj['id']
            item = decision(srv.rows[key], obj)
            with srv.lock:
                if obj.get('previous') != srv.log.get(key):
                    return self.reply({'error': '另一窗口已更改记录，请先备份输入并刷新。'}, code=409)
                updated = dict(srv.log)
                if item['state'] == 'draft' and not (item['value'] or item['note']):
                    updated.pop(key, None)
                else:
                    updated[key] = item
                save_json_atomic(srv.path, updated)
                srv.log = updated
            self.reply({'saved': updated.get(key)})
        except (KeyError, ValueError, TypeError, OSError) as exc:
            self.reply({'error': str(exc)}, code=400)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--port', type=int, default=8776)
    parser.add_argument('--open', action='store_true')
    args = parser.parse_args()
    if not DICT_DB.exists():
        parser.error('请先在项目目录运行 python3 tools/build_dictionary_db.py')
    records = queue()
    if not any(x['current'] for x in records):
        parser.error('词库中没有带 n 的记录，请先重新构建词库')
    try:
        server = ReviewServer(args.port, records)
    except OSError as e:
        if e.errno not in (48, 98):
            raise
        from urllib.request import urlopen
        address = f'http://127.0.0.1:{args.port}/'
        with urlopen(address, timeout=2) as response:
            if b'optional-n-review' not in response.read(1024):
                raise
        print('工作台已启动', address)
        if args.open:
            webbrowser.open(address)
    else:
        print(f'核词工作台  http://{server.host}/  共 {len(records)} 条，按 Ctrl+C 结束', flush=True)
        if args.open:
            webbrowser.open(f'http://{server.host}/')
        with server:
            try:
                server.serve_forever()
            except KeyboardInterrupt:
                pass
