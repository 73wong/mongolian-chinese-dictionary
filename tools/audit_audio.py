"""Scan bundled audio without editing the originals. Requires macOS and clang."""
import hashlib
import re
import subprocess
import tempfile
from collections import Counter, defaultdict
from difflib import SequenceMatcher
from pathlib import Path
from urllib.parse import unquote

from review_dictionary import ASSETS, OUT, rows, write_csv


def normalize(s):
    s = re.sub(r'( /|-)[0-9]+', '', s)
    return re.sub('[^a-z]', '', s.lower())


def flags(line):
    if line.startswith('error'):
        return ['decode_error']
    duration, start, end, peak, rms, clipped = map(float, line.split())
    result = []
    if peak < .01 or rms < .001:
        result.append('near_silent')
    elif duration < 300 or (start >= 0 and duration-start-end < 100):
        result.append('short')
    if start >= 0 and min(start, end) < 45:
        result.append('edge')
    if clipped >= .001:
        result.append('clipping')
    return result


def report(files, metrics):
    if len(metrics) != len(files) or not files or all(s.startswith('error') for s in metrics):
        raise RuntimeError('Check Core Audio decoder access and input count')
    OUT.mkdir(exist_ok=True)
    index = defaultdict(list)
    for row in rows():
        if row.get('audio_file'):
            index[row['audio_file']].append(row)
    problems = []
    counts = Counter()
    lines = {p.name: line for p, line in zip(files, metrics)}
    for name in sorted(index.keys() | lines.keys()):
        line = lines.get(name, '')
        reasons = flags(line) if line else ['missing']
        if line and hashlib.sha256((ASSETS/'audio'/name).read_bytes()).hexdigest() != name.split('.')[0]:
            reasons.append('hash_mismatch')
        refs = index.get(name, [])
        if not refs:
            reasons.append('unused')
        if len({r['mongolian'] for r in refs}) > 1:
            reasons.append('shared_heads')
        sources = [unquote(r.get('audio_source','')).rsplit('/',1)[-1].rsplit('.',1)[0] for r in refs]
        if any(s and SequenceMatcher(None, normalize(s), normalize(r['transliteration'])).ratio() < .65
               for r, s in zip(refs, sources)):
            reasons.append('source_name')
        if reasons:
            counts.update(reasons)
            problems.append([' '.join(reasons), name,
                             *(' | '.join(r.get(k,'') for r in refs)
                               for k in ['mongolian','transliteration','pronunciation','id']),
                             ' | '.join(sources), *(line.split()+['']*6)[:6]])
    problems.sort(key=lambda row: row[0])
    write_csv('audio.csv', ['flags','file','head','transliteration','ipa','id','source_stem',
                            'duration_ms','leading_ms','trailing_ms','peak','rms','clipped_ratio'], problems)
    labels = dict(decode_error='无法解码', hash_mismatch='与文件名 SHA-256 不符', missing='引用缺失',
                  near_silent='峰值低于 0.01 或 RMS 低于 0.001', short='总长不足 300 ms 或活动跨度不足 100 ms',
                  edge='首尾任一端余量不足 45 ms，疑似切边', clipping='至少 0.1% 的帧达到满幅的 99.9%',
                  shared_heads='不同传统词头共享同一录音', source_name='来源文件名和转写相似度低于 0.65',
                  unused='成品词库未引用')
    summary = '\n'.join(f'| {k} | {counts[k]} | {v} |' for k,v in labels.items())
    (OUT/'audio.md').write_text(f"""# 离线录音筛查

共 {sum(map(len,index.values())):,} 条带录音词条，引用 {len(index):,} 个不同文件。扫描目录内全部 {len(files):,} 个文件。[逐文件复核表](audio.csv) 共 {len(problems)} 行，标签可重叠。按 file 列在 `app/src/main/assets/audio/` 查找，先听 clipping 和 edge，再对照原音标听 shared_heads 和 source_name。请保留未引用的原文件。

| 标签 | 文件数 | 条件 |
| --- | ---: | --- |
{summary}

在项目根目录运行 `python3 tools/audit_audio.py`。Core Audio 以原采样率解码至浮点 PCM，每帧取声道绝对值最大值，以 0.03 为活动阈值。切边和削波是听审提示，极短单音节、爆破音也可能触发。来源名检查去除义项号、大小写和非拉丁字母后用 SequenceMatcher 比对。拼写变体与同音词可能共用录音。未逐条人工听写，元数据筛查不能确认读音正确或排除文件名正确但内容错配。
""")
    print(counts, len(problems))


if __name__ == '__main__':
    files = sorted(p for p in (ASSETS/'audio').iterdir() if p.is_file() and not p.name.startswith('.'))
    with tempfile.TemporaryDirectory() as tmp:
        exe = Path(tmp)/'metrics'
        subprocess.run(['clang','-O2',Path(__file__).with_name('audio_metrics.c'),'-framework',
                        'AudioToolbox','-framework','CoreFoundation','-o',exe], check=True)
        result = subprocess.run([exe], input=''.join(str(p)+'\n' for p in files),
                                stdout=subprocess.PIPE, text=True, check=True)
        report(files, result.stdout.splitlines())
