#!/usr/bin/env python3
"""Zero-dependency local interactive review workstation for the Mongolian-Chinese dictionary.

Features:
- Serves a clean, responsive web UI on http://127.0.0.1:8765 (configurable via --port).
- Loads pending items from data/review/workstation-queue.json.
- Persists every review decision immediately to data/review/workstation-decisions.json.
- Provides live offline lookup across dictionary.db (52,904 entries) and toli-glosses.sqlite (138,615 entries).
"""
import argparse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import sqlite3
import tempfile
import unicodedata
from urllib.parse import parse_qs, urlparse

ROOT = Path(__file__).resolve().parents[1]
REVIEW = ROOT / 'data/review'
QUEUE_FILE = REVIEW / 'workstation-queue.json'
DECISIONS_FILE = REVIEW / 'workstation-decisions.json'
DICT_DB = ROOT / 'app/src/main/assets/dictionary.db'
TOLI_DB = ROOT / 'collection/lexicon/public-pairs/toli-glosses.sqlite'


def load_json(path, default):
    if not path.exists():
        return default
    return json.loads(path.read_text(encoding='utf-8'))


def save_json_atomic(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile('w', encoding='utf-8', dir=path.parent, delete=False) as tmp:
        json.dump(obj, tmp, ensure_ascii=False, indent=2)
        tmp.write('\n')
        tmp_path = Path(tmp.name)
    tmp_path.replace(path)


def lookup_local(query):
    q = unicodedata.normalize('NFC', (query or '').strip())
    if not q:
        return {'dictionary': [], 'toli': []}

    dict_hits = []
    if DICT_DB.exists():
        db = sqlite3.connect(DICT_DB.resolve().as_uri() + '?mode=ro', uri=True)
        try:
            q_low = q.lower()
            rows = db.execute(
                '''SELECT DISTINCT e.payload FROM search_values s
                   JOIN entries e ON e.pos = s.pos
                   WHERE s.c = ? OR s.n = ?
                   LIMIT 8''',
                (q_low, q),
            ).fetchall()
            if len(rows) < 6:
                more = db.execute(
                    '''SELECT DISTINCT e.payload FROM search_values s
                       JOIN entries e ON e.pos = s.pos
                       WHERE s.c LIKE ?
                       LIMIT 8''',
                    (q_low + '%',),
                ).fetchall()
                seen = {r[0] for r in rows}
                rows.extend(r for r in more if r[0] not in seen)
            for (payload,) in rows[:8]:
                d = json.loads(payload)
                dict_hits.append({
                    'id': d.get('id', ''),
                    'mongolian': d.get('mongolian', ''),
                    'transliteration': d.get('transliteration', ''),
                    'cyrillic': d.get('pronunciation_extra', ''),
                    'definition': d.get('resolved_definition') or d.get('definition', ''),
                })
        finally:
            db.close()

    toli_hits = []
    if TOLI_DB.exists():
        tdb = sqlite3.connect(TOLI_DB.resolve().as_uri() + '?mode=ro', uri=True)
        try:
            if q.isascii() and q.isdigit():
                rows = tdb.execute('SELECT id, title, substr(text, 1, 360) FROM gloss WHERE id = ?', (int(q),)).fetchall()
            else:
                q_low = q.casefold()
                rows = tdb.execute(
                    'SELECT id, title, substr(text, 1, 360) FROM gloss WHERE word = ? ORDER BY id LIMIT 8',
                    (q_low,),
                ).fetchall()
                if not rows:
                    rows = tdb.execute(
                        'SELECT id, title, substr(text, 1, 240) FROM gloss WHERE word LIKE ? ORDER BY id LIMIT 8',
                        (q_low + '%',),
                    ).fetchall()
            for hid, title, text in rows:
                toli_hits.append({
                    'id': hid,
                    'title': title,
                    'text': text,
                    'url': f'https://mongoltoli.mn/dictionary/detail/{hid}',
                })
        finally:
            tdb.close()

    return {'dictionary': dict_hits, 'toli': toli_hits}


HTML_PAGE = r"""<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>蒙汉词典 · 审校工作站</title>
<style>
  :root {
    --bg: #f6f4ef;
    --surface: #ffffff;
    --surface-2: #f0ece3;
    --border: #e2dccf;
    --text: #1f2421;
    --muted: #656a66;
    --primary: #21574a;
    --primary-text: #ffffff;
    --accent: #b86f24;
    --success: #1f7a4c;
    --warning: #b86f24;
    --link: #1c5e7a;
    --shadow: 0 2px 10px rgba(24, 30, 26, 0.05);
  }
  [data-theme="dark"] {
    --bg: #151817;
    --surface: #1d2220;
    --surface-2: #252b28;
    --border: #313935;
    --text: #eceee9;
    --muted: #9aa39d;
    --primary: #3b8d77;
    --primary-text: #ffffff;
    --accent: #e09f4a;
    --success: #45b378;
    --warning: #e09f4a;
    --link: #66b8d9;
    --shadow: 0 2px 12px rgba(0, 0, 0, 0.28);
  }
  * { box-sizing: border-box; }
  body {
    margin: 0;
    background: var(--bg);
    color: var(--text);
    font-family: -apple-system, BlinkMacSystemFont, "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", sans-serif;
    font-size: 14px;
    line-height: 1.6;
  }
  .mn {
    font-family: "Mongolian Baiti", "Noto Sans Mongolian", "PingFang SC", serif;
    line-height: 1.5;
  }
  .mn-v {
    writing-mode: vertical-lr;
    text-orientation: sideways;
    max-height: 170px;
    line-height: 1.45;
  }
  .mono { font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace; }
  header {
    position: sticky; top: 0; z-index: 30;
    background: var(--surface);
    border-bottom: 1px solid var(--border);
    padding: 12px 20px;
    box-shadow: var(--shadow);
  }
  .header-inner {
    max-width: 1360px; margin: 0 auto;
    display: flex; align-items: center; justify-content: space-between; gap: 14px; flex-wrap: wrap;
  }
  .brand { display: flex; align-items: center; gap: 12px; }
  .logo {
    width: 38px; height: 38px; border-radius: 10px;
    background: var(--primary); color: var(--primary-text);
    display: flex; align-items: center; justify-content: center; font-size: 20px; font-weight: 700;
  }
  .brand h1 { margin: 0; font-size: 16px; font-weight: 700; }
  .brand p { margin: 0; font-size: 12px; color: var(--muted); }
  .toolbar { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
  .pill-stat {
    display: inline-flex; align-items: center; gap: 8px;
    padding: 6px 12px; border-radius: 8px; background: var(--bg); border: 1px solid var(--border); font-size: 12px;
  }
  .bar-track { width: 84px; height: 6px; border-radius: 99px; background: var(--border); overflow: hidden; }
  .bar-fill { height: 100%; background: var(--primary); transition: width 0.25s ease; }
  button {
    cursor: pointer; font-family: inherit; font-size: 13px; border-radius: 8px;
    padding: 7px 12px; border: 1px solid var(--border); background: var(--surface); color: var(--text);
    transition: all 0.15s ease;
  }
  button:hover:not(:disabled) { background: var(--surface-2); }
  button:disabled { opacity: 0.45; cursor: default; }
  button.primary { background: var(--primary); color: var(--primary-text); border-color: var(--primary); font-weight: 600; }
  button.primary:hover { opacity: 0.92; background: var(--primary); }
  .layout {
    max-width: 1360px; margin: 18px auto; padding: 0 18px 40px;
    display: grid; grid-template-columns: 330px 1fr; gap: 18px; align-items: start;
  }
  @media (max-width: 900px) { .layout { grid-template-columns: 1fr; } }
  .panel {
    background: var(--surface); border: 1px solid var(--border); border-radius: 14px;
    box-shadow: var(--shadow); overflow: hidden;
  }
  .sidebar { position: sticky; top: 78px; max-height: calc(100vh - 96px); display: flex; flex-direction: column; }
  .sidebar-head { padding: 14px; border-bottom: 1px solid var(--border); display: flex; flex-direction: column; gap: 10px; }
  input[type="text"], input[type="search"], textarea {
    width: 100%; padding: 8px 11px; border-radius: 8px;
    border: 1px solid var(--border); background: var(--bg); color: var(--text);
    font-family: inherit; font-size: 13px; outline: none;
  }
  input:focus, textarea:focus { border-color: var(--primary); }
  .filters { display: flex; gap: 6px; flex-wrap: wrap; }
  .filter-btn { font-size: 12px; padding: 4px 10px; border-radius: 99px; }
  .filter-btn.active { background: var(--primary); color: var(--primary-text); border-color: var(--primary); }
  .queue-list { overflow-y: auto; flex: 1; }
  .queue-item {
    width: 100%; text-align: left; border: none; border-bottom: 1px solid var(--border); border-radius: 0;
    padding: 12px 14px; background: transparent; display: flex; justify-content: space-between; gap: 10px;
  }
  .queue-item:hover { background: var(--bg); }
  .queue-item.active { background: var(--surface-2); border-left: 3px solid var(--primary); padding-left: 11px; }
  .q-title { font-weight: 700; font-size: 15px; display: flex; align-items: center; gap: 6px; }
  .tag { font-size: 11px; padding: 1px 7px; border-radius: 99px; background: var(--bg); border: 1px solid var(--border); color: var(--muted); font-weight: 500; }
  .q-sub { font-size: 12px; color: var(--muted); margin-top: 2px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 215px; }
  .detail-card { padding: 22px 24px; display: flex; flex-direction: column; gap: 18px; }
  .detail-top { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; flex-wrap: wrap; padding-bottom: 16px; border-bottom: 1px solid var(--border); }
  .headword-box { display: flex; align-items: flex-start; gap: 16px; }
  .mn-badge {
    padding: 12px 18px; border-radius: 12px; background: var(--bg); border: 1px solid var(--border);
    font-size: 28px; display: flex; align-items: center; justify-content: center; min-width: 90px;
  }
  .cyr-big { font-size: 24px; font-weight: 800; letter-spacing: -0.01em; margin: 0; }
  .meta-row { display: flex; gap: 14px; flex-wrap: wrap; font-size: 12px; color: var(--muted); margin-top: 6px; }
  .compare-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
  @media (max-width: 760px) { .compare-grid { grid-template-columns: 1fr; } }
  .box { padding: 14px 16px; border-radius: 12px; background: var(--bg); border: 1px solid var(--border); }
  .box-label { font-size: 12px; font-weight: 700; color: var(--muted); margin-bottom: 8px; display: flex; justify-content: space-between; align-items: center; }
  .focus-box { padding: 14px 16px; border-radius: 12px; background: var(--surface-2); border: 1px solid var(--border); }
  .links { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 10px; }
  .ext-link {
    display: inline-flex; align-items: center; gap: 4px; font-size: 12px;
    padding: 4px 9px; border-radius: 6px; background: var(--surface); border: 1px solid var(--border);
    color: var(--link); text-decoration: none;
  }
  .ext-link:hover { text-decoration: underline; }
  .actions { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
  .act-btn { padding: 9px 16px; font-weight: 600; }
  .act-btn.selected { background: var(--primary); color: var(--primary-text); border-color: var(--primary); }
  .form-grid { display: grid; grid-template-columns: 220px 1fr; gap: 12px; }
  @media (max-width: 700px) { .form-grid { grid-template-columns: 1fr; } }
  label.field-lbl { display: block; font-size: 12px; font-weight: 600; color: var(--muted); margin-bottom: 5px; }
  .lookup-panel { padding: 18px 22px; margin-top: 18px; }
  .lookup-bar { display: flex; gap: 8px; margin-top: 8px; }
  .lookup-results { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; margin-top: 12px; }
  @media (max-width: 760px) { .lookup-results { grid-template-columns: 1fr; } }
  .hit { padding: 10px 12px; border-radius: 8px; background: var(--bg); border: 1px solid var(--border); margin-bottom: 8px; font-size: 12px; }
  .toast {
    position: fixed; bottom: 20px; right: 20px; z-index: 60;
    background: var(--primary); color: var(--primary-text);
    padding: 9px 15px; border-radius: 10px; font-size: 13px; font-weight: 600;
    opacity: 0; pointer-events: none; transition: opacity 0.2s ease; box-shadow: var(--shadow);
  }
  .toast.show { opacity: 1; }
  .modal-bg {
    position: fixed; inset: 0; z-index: 50; background: rgba(0,0,0,0.5);
    display: none; align-items: center; justify-content: center; padding: 16px;
  }
  .modal-bg.open { display: flex; }
  .modal { background: var(--surface); border: 1px solid var(--border); border-radius: 14px; max-width: 720px; width: 100%; padding: 18px 20px; display: flex; flex-direction: column; gap: 12px; }
</style>
</head>
<body>
<header>
  <div class="header-inner">
    <div class="brand">
      <div class="logo mn">ᠮ</div>
      <div>
        <h1>蒙汉词典 · 本地审校工作站</h1>
        <p>自动实时写入 <span class="mono">data/review/workstation-decisions.json</span> · 含 13.8 万条大详解离线检索</p>
      </div>
    </div>
    <div class="toolbar">
      <div class="pill-stat">
        <span style="color:var(--muted)">进度</span>
        <strong id="progressText" class="mono">0 / 0</strong>
        <div class="bar-track"><div id="progressBar" class="bar-fill" style="width:0%"></div></div>
      </div>
      <button id="btnVertical" type="button">蒙文：横排</button>
      <button id="btnTheme" type="button">切换深色</button>
      <button id="btnExport" type="button" class="primary">查看 / 导出结论</button>
    </div>
  </div>
</header>

<div class="layout">
  <aside class="panel sidebar">
    <div class="sidebar-head">
      <input id="searchInput" type="search" placeholder="筛选蒙文、西里尔、中文义…" />
      <div id="filterBar" class="filters"></div>
      <div style="display:flex;justify-content:space-between;font-size:12px;color:var(--muted)">
        <span id="statLine">待审 0</span>
        <a href="javascript:void(0)" id="togglePending" style="color:var(--link);text-decoration:none">仅看未审</a>
      </div>
    </div>
    <div id="queueList" class="queue-list"></div>
  </aside>

  <main>
    <div id="detailCard" class="panel detail-card"></div>

    <section class="panel lookup-panel">
      <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:8px">
        <strong style="font-size:14px">离线即时查词（本库 5.29 万条 + 大详解 13.8 万条）</strong>
        <span style="font-size:12px;color:var(--muted)">支持输入西里尔词、大详解数字编号、传统蒙文或中文</span>
      </div>
      <div class="lookup-bar">
        <input id="lookupInput" type="search" placeholder="例如：суудалгүй、хөлгүй、112506、家境贫寒…" />
        <button id="btnLookup" type="button" class="primary" style="white-space:nowrap">查询</button>
      </div>
      <div id="lookupResults" class="lookup-results"></div>
    </section>
  </main>
</div>

<div id="exportModal" class="modal-bg">
  <div class="modal">
    <div style="display:flex;justify-content:space-between;align-items:center">
      <strong>审校结论汇总（已自动落盘到 workstation-decisions.json）</strong>
      <button id="btnCloseModal" type="button">关闭</button>
    </div>
    <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:8px">
      <div style="display:flex;gap:6px">
        <button id="tabMd" type="button" class="primary">Markdown 摘要</button>
        <button id="tabJson" type="button">JSON</button>
      </div>
      <button id="btnCopy" type="button" class="primary">一键复制发给 AI</button>
    </div>
    <textarea id="exportText" rows="14" readonly class="mono"></textarea>
  </div>
</div>

<div id="toast" class="toast">已自动保存到本地</div>

<script>
let ITEMS = [];
let DECISIONS = {};
let state = {
  selectedId: null,
  category: 'all',
  pendingOnly: false,
  search: '',
  verticalMn: false,
  exportMode: 'md',
  dark: localStorage.getItem('mn_ws_theme') === 'dark'
};

function applyTheme() {
  document.documentElement.setAttribute('data-theme', state.dark ? 'dark' : 'light');
  document.getElementById('btnTheme').textContent = state.dark ? '切换浅色' : '切换深色';
}

function showToast(msg) {
  const el = document.getElementById('toast');
  el.textContent = msg;
  el.classList.add('show');
  clearTimeout(window._toastT);
  window._toastT = setTimeout(() => el.classList.remove('show'), 1600);
}

function esc(s) {
  return String(s ?? '').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');
}

function getDec(item) {
  return DECISIONS[item.id] || { status: 'pending', cyrillic: item.proposedCyrillic, definition: item.proposedDef, note: '' };
}

async function saveDec(itemId, patch) {
  const item = ITEMS.find(x => x.id === itemId);
  const next = { ...getDec(item), ...patch, id: itemId, code: item.code, mongolian: item.mongolian, transliteration: item.transliteration };
  DECISIONS[itemId] = next;
  render();
  const res = await fetch('/api/decision', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(next)
  });
  if (res.ok) showToast('✓ 已自动保存到 workstation-decisions.json');
}

function filtered() {
  const q = state.search.trim().toLowerCase();
  return ITEMS.filter(it => {
    if (state.category !== 'all' && it.category !== state.category) return false;
    if (state.pendingOnly && getDec(it).status !== 'pending') return false;
    if (!q) return true;
    return [it.code, it.mongolian, it.transliteration, it.proposedCyrillic, it.originalDef, it.reviewFocus].join(' ').toLowerCase().includes(q);
  });
}

function statusInfo(st) {
  if (st === 'approve') return { text: '● 通过', color: 'var(--success)' };
  if (st === 'edit') return { text: '● 改后通过', color: 'var(--warning)' };
  if (st === 'hold') return { text: '○ 暂缓/原状', color: 'var(--muted)' };
  return { text: '◌ 待审', color: 'var(--primary)' };
}

function render() {
  applyTheme();
  document.getElementById('btnVertical').textContent = state.verticalMn ? '蒙文：竖排' : '蒙文：横排';

  // Stats
  let done = 0, app = 0, hold = 0;
  ITEMS.forEach(it => {
    const st = getDec(it).status;
    if (st !== 'pending') done++;
    if (st === 'approve' || st === 'edit') app++;
    if (st === 'hold') hold++;
  });
  document.getElementById('progressText').textContent = `${done} / ${ITEMS.length}`;
  document.getElementById('progressBar').style.width = ITEMS.length ? `${Math.round(done / ITEMS.length * 100)}%` : '0%';
  document.getElementById('statLine').textContent = `待审 ${ITEMS.length - done} · 通过 ${app} · 暂缓 ${hold}`;
  document.getElementById('togglePending').textContent = state.pendingOnly ? '显示全部' : '仅看未审';

  // Filters (dynamically built from queue categories in display order)
  const catMap = new Map([['all', '全部']]);
  ITEMS.forEach(x => { if (x.category && !catMap.has(x.category)) catMap.set(x.category, x.categoryLabel || x.category); });
  const cats = Array.from(catMap.entries());
  const fbar = document.getElementById('filterBar');
  fbar.innerHTML = cats.map(([k, lb]) => {
    const cnt = k === 'all' ? ITEMS.length : ITEMS.filter(x => x.category === k).length;
    return `<button type="button" data-cat="${esc(k)}" class="filter-btn ${state.category === k ? 'active' : ''}">${esc(lb)} ${cnt}</button>`;
  }).join('');
  fbar.querySelectorAll('button').forEach(b => b.onclick = () => {
    state.category = b.dataset.cat;
    const list = filtered();
    if (list.length && !list.some(x => x.id === state.selectedId)) state.selectedId = list[0].id;
    render();
  });

  // Queue
  const list = filtered();
  const qEl = document.getElementById('queueList');
  if (!list.length) {
    qEl.innerHTML = '<div style="padding:24px;text-align:center;color:var(--muted);font-size:13px">没有匹配的词条</div>';
  } else {
    qEl.innerHTML = list.map(it => {
      const si = statusInfo(getDec(it).status);
      return `<button type="button" data-id="${it.id}" class="queue-item ${it.id === state.selectedId ? 'active' : ''}">
        <div>
          <div class="q-title">${esc(it.proposedCyrillic)} <span class="tag">${esc(it.categoryLabel)}</span></div>
          <div class="q-sub mn">${esc(it.mongolian)} · <span class="mono">${esc(it.transliteration)}</span></div>
          <div class="q-sub">${esc(it.reviewFocus)}</div>
        </div>
        <div style="text-align:right;white-space:nowrap;font-size:12px">
          <div style="color:${si.color};font-weight:600">${si.text}</div>
          <div class="mono" style="color:var(--muted);margin-top:4px">${esc(it.page)}</div>
        </div>
      </button>`;
    }).join('');
    qEl.querySelectorAll('button').forEach(b => b.onclick = () => { state.selectedId = b.dataset.id; render(); });
  }

  // Detail
  const item = ITEMS.find(x => x.id === state.selectedId) || list[0] || ITEMS[0];
  if (!item) return;
  state.selectedId = item.id;
  const idx = list.findIndex(x => x.id === item.id);
  const d = getDec(item);
  const si = statusInfo(d.status);
  const recColor = item.recommendedAction === 'approve' ? 'var(--success)' : 'var(--warning)';
  const recText = item.recommendedAction === 'approve' ? 'AI 倾向：通过 / 增补' : 'AI 倾向：暂缓 / 保持原状';

  document.getElementById('detailCard').innerHTML = `
    <div class="detail-top">
      <div class="headword-box">
        <div class="mn-badge"><span class="mn ${state.verticalMn ? 'mn-v' : ''}">${esc(item.mongolian)}</span></div>
        <div>
          <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
            <h2 class="cyr-big">${esc(item.proposedCyrillic)}</h2>
            <span class="tag" style="color:${item.cyrillicApplied ? 'var(--success)' : 'var(--muted)'}">${item.cyrillicApplied ? '拼写已入库' : '拼写暂缓'}</span>
            <span class="tag" style="color:${si.color}">${si.text}</span>
          </div>
          <div class="meta-row mono">
            <span>转写：${esc(item.transliteration)}</span>
            <span>批次：${esc(item.code)}</span>
            <span>页段：${esc(item.page)}</span>
          </div>
          <div class="meta-row mono" style="font-size:11px">ID: ${esc(item.id)}</div>
        </div>
      </div>
      <div style="display:flex;gap:8px">
        <button id="btnPrev" type="button" ${idx <= 0 ? 'disabled' : ''}>← 上一条 (K)</button>
        <button id="btnNext" type="button" ${idx < 0 || idx >= list.length - 1 ? 'disabled' : ''}>下一条 (J) →</button>
      </div>
    </div>

    <div class="compare-grid">
      <div class="box">
        <div class="box-label"><span>内蒙古本库原义与例句（严格保留）</span><span class="mono">${esc(item.page)}</span></div>
        <div class="mn" style="font-size:15px;white-space:pre-wrap">${esc(item.originalDef)}</div>
      </div>
      <div class="box">
        <div class="box-label"><span>权威词典核查（大详解 · Bolor Toli）</span><span style="color:${recColor}">${recText}</span></div>
        <div style="font-size:13px">${esc(item.evidenceSummary)}</div>
        <div class="links">
          ${item.links.map(l => `<a class="ext-link" target="_blank" rel="noopener noreferrer" href="${esc(l.url)}">${esc(l.label)} ↗</a>`).join('')}
          <button type="button" id="btnQuickToli" style="font-size:12px;padding:4px 9px">在下方离线查此词 ↓</button>
        </div>
      </div>
    </div>

    <div class="focus-box">
      <div style="font-weight:700;margin-bottom:4px">共审焦点：${esc(item.reviewFocus)}</div>
      <div style="font-size:13px">${esc(item.question)}</div>
      <div style="font-size:12px;color:var(--muted);margin-top:6px">参考意见：${esc(item.recommendedNote)}</div>
    </div>

    <div class="actions">
      <button id="actApprove" type="button" class="act-btn ${d.status === 'approve' ? 'selected' : ''}">✓ 通过当前建议 (1)</button>
      <button id="actEdit" type="button" class="act-btn ${d.status === 'edit' ? 'selected' : ''}">✎ 按下方修改后通过 (2)</button>
      <button id="actHold" type="button" class="act-btn ${d.status === 'hold' ? 'selected' : ''}">⏸ 暂缓 / 保持原状 (3)</button>
      ${d.status !== 'pending' ? '<button id="actReset" type="button" style="margin-left:auto;font-size:12px">重置为待审</button>' : ''}
    </div>

    <div class="form-grid">
      <div>
        <label class="field-lbl">拟采用西里尔拼写</label>
        <input id="inCyr" type="text" value="${esc(d.cyrillic)}" />
      </div>
      <div>
        <label class="field-lbl">审校备注（留给 AI 执行参考）</label>
        <input id="inNote" type="text" value="${esc(d.note)}" placeholder="例如：只补第⑤义；或暂缓等复核…" />
      </div>
    </div>

    <div>
      <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:5px">
        <label class="field-lbl" style="margin:0">拟显示释义（仅改显示层，原义须保留在前）</label>
        <div style="font-size:12px;display:flex;gap:10px">
          <a href="javascript:void(0)" id="rstOrig" style="color:var(--link)">恢复本库原义</a>
          <a href="javascript:void(0)" id="rstProp" style="color:var(--link)">恢复建议释义</a>
        </div>
      </div>
      <textarea id="inDef" rows="3" class="mn">${esc(d.definition)}</textarea>
    </div>
  `;

  const move = delta => {
    const cur = filtered(); const i = cur.findIndex(x => x.id === state.selectedId);
    if (cur[i + delta]) { state.selectedId = cur[i + delta].id; render(); }
  };
  document.getElementById('btnPrev').onclick = () => move(-1);
  document.getElementById('btnNext').onclick = () => move(1);
  const fields = () => ({
    cyrillic: document.getElementById('inCyr').value.trim(),
    definition: document.getElementById('inDef').value.trim(),
    note: document.getElementById('inNote').value.trim()
  });
  document.getElementById('actApprove').onclick = () => saveDec(item.id, { ...fields(), status: 'approve' });
  document.getElementById('actEdit').onclick = () => saveDec(item.id, { ...fields(), status: 'edit' });
  document.getElementById('actHold').onclick = () => saveDec(item.id, { ...fields(), status: 'hold' });
  const rBtn = document.getElementById('actReset');
  if (rBtn) rBtn.onclick = () => saveDec(item.id, { ...fields(), status: 'pending' });
  ['inCyr','inDef','inNote'].forEach(fid => document.getElementById(fid).onchange = () => saveDec(item.id, { ...fields(), status: getDec(item).status }));
  document.getElementById('rstOrig').onclick = () => saveDec(item.id, { ...fields(), definition: item.originalDef, status: getDec(item).status });
  document.getElementById('rstProp').onclick = () => saveDec(item.id, { ...fields(), definition: item.proposedDef, status: getDec(item).status });
  document.getElementById('btnQuickToli').onclick = () => {
    document.getElementById('lookupInput').value = item.proposedCyrillic;
    runLookup(item.proposedCyrillic);
  };
}

async function runLookup(q) {
  const res = await fetch('/api/lookup?q=' + encodeURIComponent(q));
  const data = await res.json();
  const box = document.getElementById('lookupResults');
  const dictHtml = (data.dictionary.length ? data.dictionary : []).map(r => `
    <div class="hit">
      <div><strong>${esc(r.cyrillic || '（缺西里尔）')}</strong> · <span class="mn">${esc(r.mongolian)}</span> <span class="mono" style="color:var(--muted)">${esc(r.transliteration)}</span></div>
      <div class="mn" style="margin-top:4px">${esc(r.definition)}</div>
    </div>`).join('') || '<div class="hit" style="color:var(--muted)">本库无命中</div>';
  const toliHtml = (data.toli.length ? data.toli : []).map(r => `
    <div class="hit">
      <div><strong>${esc(r.title)}</strong> <a class="ext-link" target="_blank" href="${esc(r.url)}" style="padding:1px 6px">#${r.id} ↗</a></div>
      <div style="margin-top:4px;color:var(--text)">${esc(r.text)}</div>
    </div>`).join('') || '<div class="hit" style="color:var(--muted)">大详解本地快照无词头命中</div>';
  box.innerHTML = `
    <div><div class="box-label"><span>本库命中 (${data.dictionary.length})</span></div>${dictHtml}</div>
    <div><div class="box-label"><span>大详解命中 (${data.toli.length})</span></div>${toliHtml}</div>`;
}

function renderExport() {
  const decided = ITEMS.map(it => ({ it, d: getDec(it) })).filter(x => x.d.status !== 'pending');
  const lb = { approve: '通过', edit: '修改后通过', hold: '暂缓/保持原状' };
  const isMd = state.exportMode === 'md';
  document.getElementById('tabMd').className = isMd ? 'primary' : '';
  document.getElementById('tabJson').className = !isMd ? 'primary' : '';
  if (isMd) {
    document.getElementById('exportText').value = decided.length
      ? `### 蒙汉词典审校结论（已审 ${decided.length}/${ITEMS.length} 条）\n\n` + decided.map(({it, d}, i) =>
          `${i+1}. **${d.cyrillic}**（${it.code} · \`${it.id}\`）→ **${lb[d.status]}**` +
          (d.status !== 'hold' && d.definition !== it.originalDef ? `\n   - 拟显示释义：${d.definition}` : '') +
          (d.note ? `\n   - 备注：${d.note}` : '')
        ).join('\n')
      : '（尚未标记任何决定）';
  } else {
    document.getElementById('exportText').value = JSON.stringify(decided.map(({d}) => d), null, 2);
  }
}

document.getElementById('searchInput').oninput = e => { state.search = e.target.value; render(); };
document.getElementById('togglePending').onclick = () => { state.pendingOnly = !state.pendingOnly; render(); };
document.getElementById('btnVertical').onclick = () => { state.verticalMn = !state.verticalMn; render(); };
document.getElementById('btnTheme').onclick = () => { state.dark = !state.dark; localStorage.setItem('mn_ws_theme', state.dark ? 'dark' : 'light'); applyTheme(); };
document.getElementById('btnLookup').onclick = () => runLookup(document.getElementById('lookupInput').value);
document.getElementById('lookupInput').onkeydown = e => { if (e.key === 'Enter') runLookup(e.target.value); };
document.getElementById('btnExport').onclick = () => { renderExport(); document.getElementById('exportModal').classList.add('open'); };
document.getElementById('btnCloseModal').onclick = () => document.getElementById('exportModal').classList.remove('open');
document.getElementById('tabMd').onclick = () => { state.exportMode = 'md'; renderExport(); };
document.getElementById('tabJson').onclick = () => { state.exportMode = 'json'; renderExport(); };
document.getElementById('btnCopy').onclick = async () => {
  try { await navigator.clipboard.writeText(document.getElementById('exportText').value); }
  catch { document.getElementById('exportText').select(); document.execCommand('copy'); }
  showToast('✓ 已复制到剪贴板');
};

document.addEventListener('keydown', e => {
  const tag = (e.target && e.target.tagName) || '';
  if (tag === 'INPUT' || tag === 'TEXTAREA' || document.getElementById('exportModal').classList.contains('open')) return;
  const list = filtered(); const i = list.findIndex(x => x.id === state.selectedId);
  if (e.key === 'j' || e.key === 'J') { if (i >= 0 && i < list.length - 1) { state.selectedId = list[i+1].id; render(); } }
  else if (e.key === 'k' || e.key === 'K') { if (i > 0) { state.selectedId = list[i-1].id; render(); } }
  else if (e.key === '1') document.getElementById('actApprove')?.click();
  else if (e.key === '2') document.getElementById('actEdit')?.click();
  else if (e.key === '3') document.getElementById('actHold')?.click();
});

(async function init() {
  const res = await fetch('/api/items');
  const data = await res.json();
  ITEMS = data.items || [];
  DECISIONS = data.decisions || {};
  state.selectedId = ITEMS[0]?.id || null;
  render();
})();
</script>
</body>
</html>
"""


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass

    def _send(self, code, body, content_type='application/json; charset=utf-8'):
        raw = body.encode('utf-8') if isinstance(body, str) else body
        self.send_response(code)
        self.send_header('Content-Type', content_type)
        self.send_header('Content-Length', str(len(raw)))
        self.send_header('Cache-Control', 'no-store')
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self):
        parsed = urlparse(self.path)
        if parsed.path in ('/', '/index.html'):
            self._send(200, HTML_PAGE, 'text/html; charset=utf-8')
        elif parsed.path == '/api/items':
            payload = {
                'items': load_json(QUEUE_FILE, []),
                'decisions': load_json(DECISIONS_FILE, {}),
            }
            self._send(200, json.dumps(payload, ensure_ascii=False))
        elif parsed.path == '/api/lookup':
            q = parse_qs(parsed.query).get('q', [''])[0]
            self._send(200, json.dumps(lookup_local(q), ensure_ascii=False))
        else:
            self._send(404, json.dumps({'error': 'not found'}))

    def do_POST(self):
        parsed = urlparse(self.path)
        if parsed.path != '/api/decision':
            self._send(404, json.dumps({'error': 'not found'}))
            return
        length = int(self.headers.get('Content-Length', '0'))
        data = json.loads(self.rfile.read(length).decode('utf-8'))
        ident = data.get('id')
        if not ident:
            self._send(400, json.dumps({'error': 'missing id'}))
            return
        decisions = load_json(DECISIONS_FILE, {})
        if data.get('status') == 'pending' and not data.get('note'):
            decisions.pop(ident, None)
        else:
            decisions[ident] = data
        save_json_atomic(DECISIONS_FILE, decisions)
        self._send(200, json.dumps({'ok': True, 'count': len(decisions)}))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--host', default='127.0.0.1')
    parser.add_argument('--port', type=int, default=8765)
    args = parser.parse_args()
    server = ThreadingHTTPServer((args.host, args.port), Handler)
    print(f'Workstation running at http://{args.host}:{args.port}/', flush=True)
    server.serve_forever()


if __name__ == '__main__':
    main()
