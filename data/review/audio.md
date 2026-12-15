# 离线录音筛查

共 25,910 条带录音词条，引用 25,901 个不同文件。扫描目录内全部 25,903 个文件。[逐文件复核表](audio.csv) 共 48 行，标签可重叠。按 file 列在 `app/src/main/assets/audio/` 查找，先听 clipping 和 edge，再对照原音标听 shared_heads 和 source_name。请保留未引用的原文件。

| 标签 | 文件数 | 条件 |
| --- | ---: | --- |
| decode_error | 0 | 无法解码 |
| hash_mismatch | 0 | 与文件名 SHA-256 不符 |
| missing | 0 | 引用缺失 |
| near_silent | 0 | 峰值低于 0.01 或 RMS 低于 0.001 |
| short | 0 | 总长不足 300 ms 或活动跨度不足 100 ms |
| edge | 33 | 首尾任一端余量不足 45 ms，疑似切边 |
| clipping | 8 | 至少 0.1% 的帧达到满幅的 99.9% |
| shared_heads | 5 | 不同传统词头共享同一录音 |
| source_name | 0 | 来源文件名和转写相似度低于 0.65 |
| unused | 2 | 成品词库未引用 |

在项目根目录运行 `python3 tools/audit_audio.py`。Core Audio 以原采样率解码至浮点 PCM，每帧取声道绝对值最大值，以 0.03 为活动阈值。切边和削波是听审提示，极短单音节、爆破音也可能触发。来源名检查去除义项号、大小写和非拉丁字母后用 SequenceMatcher 比对。拼写变体与同音词可能共用录音。未逐条人工听写，元数据筛查不能确认读音正确或排除文件名正确但内容错配。
