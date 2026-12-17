# 蒙汉词典交接 · 2026-12-18

请在本机原项目目录 `/Users/mac/Documents/mongolian-chinese-dictionary` 接手。当前分支为 `codex/v1.2-audit-and-offline`（基线 HEAD `25ab60a`），工作区包含大量未提交、未跟踪的词典审校成果（约 286 项变更）以及被 `.gitignore` 忽略的本地词库、录音、SQLite 索引和核验日志。**仅拉取 Git 远端会丢失全部未提交工作——请先运行 `git status --short --branch`，严禁清理、重置或覆盖现有未提交改动。**

---

## 当前全景进度（较 2026-12-17 交接基线对比）

| 指标 | 2026-12-17 基线 | 2026-12-18 当前 | 净增 / 备注 |
| --- | ---: | ---: | --- |
| 编译库总词条（`dictionary.db`） | 52,904 | **52,904** | `79,020,032` 字节，sha256 `e82cb261...a71221737c` |
| **全库西里尔文覆盖** | 30,250 (`57.18%`) | **50,985 (`96.37%`)** | **+20,735 条**，全库仅余 `1,919` 条尾项（首次跌破 2,000！） |
| 非带格单字西里尔文 | — | **26,533 / 26,535 (`99.99%`)** | 基本 100% 完结 |
| 非带格词条西里尔文（含短语） | — | **44,216 / 45,863 (`96.41%`)** | 余 1,647 条（含 `held-033` 50 条、测试排除 23 条、重定向/拟声/方言/古语尾项） |
| **带格短语西里尔文** | 106 (`1.51%`) | **6,769 / 7,041 (`96.14%`)** | **+6,663 条**（突破 96%！仅余 272 条方言/借词/重定向尾项） |
| `cyrillic-additions.json` | 3,768 | **24,503** | `0` errors，`5` warnings（均为与 `headword-corrections.json` 共存词条，`current == proposed` 无冲突） |
| `cyrillic-corrections.json` | — | **156** | `0` errors，`0` warnings（含 Batch 072 对齐《Журамласан толь》正字法 69 条） |
| `definition-corrections.json` | 266 | **587** | `0` errors，`0` warnings（`363` 条含 `〈蒙古国〉`，`224` 条现代通用/引申义；`PerformanceChecks.java` 已同步为 `587`） |
| `pronunciation-corrections.json` | — | **41** | `0` errors，`0` warnings |
| `headword-corrections.json` | — | **18** | `0` errors，`0` warnings |
| `reference-resolutions.json` | — | **7,143** | 原有结构不变 |
| Python 单测（`tools/test_*.py`） | — | **102 / 102 通过** | 2 skipped，覆盖全部批次及格变引擎 |
| Android 离线 Lite Debug APK | — | **BUILD SUCCESSFUL** | `./gradlew -Plite :app:assembleDebug --offline` 通过 |

### 本阶段已完成的主要里程碑（Batch 034–087）
1. **Android 端界面与信息架构优化**：动态自适应传统蒙文区宽度（取消多余滚动条且零额外内存开销）、旧转写规范命名为「栗林均转写」、中英双语数据来源完整署名（已含 `《水晶词典》（Bolor Toli，Bolorsoft）` / `Bolor Toli (Bolorsoft LLC)`）、转写/西里尔文/IPA 音标字号严格统一。
2. **释义差异审校推进至 587 条（最新义项批次 `definition-senses-019.json` / `review-069.md` / `workstation-decisions-069.json`）**：覆盖高频常用词、双词/三词短语、行政/金融/法律/日常现代词；并修正原书 3 处印刷错误（`радиус`、`Киргиз`、`цол`）。
3. **喀尔喀标准正字法大修（Batch 072，[cyrillic-corrections-003.json](data/review/cyrillic-corrections-003.json)）**：新增 69 条上游错误拼写修复（`байгууллага`、`мэргэжил`、`аварга`、`шударга`、`илжиг`、`дунд`、`харанхуй`、`эрвээхэй`、`томьёо`、`дээл`、`-хи→-х` 等）。
4. **非带格短语西里尔文冲刺至 96.41%（Batch 070–078, 085）**：攻克隐性 `-n` 属性短语（`+1,080`）、副动词/分词与 `-гүй` 复合短语（`+1,455`）、派生形态与多义消歧短语（`+796`）以及尾项人工精审（`+171`）。
5. **可复用喀尔喀格变引擎与带格短语批量补全至 96.14%（Batch 079–084, 086–087）**：
   - 新增 [tools/khalkha_declension.py](tools/khalkha_declension.py)，以传统蒙古文转写为锚点完整实现属格/宾格/与位格/从比格/工具格/共同格/反身领属及复合后缀规则，覆盖隐性 `-n`、舌根 `ng`、硬/软 `г`、脱落元音、`-ий→-ийн`、外来词和谐及历史前化词干，并内置防误配负向守卫（杜绝 `номт/уст/мөнгөөр/ичээд/улаан/аягаар`）。
   - 首批（[cyrillic-079.json](data/review/cyrillic-079.json)–[081.json](data/review/cyrillic-081.json)，[review-079.md](data/review/review-079.md)）落地 **+5,615 条**，二轮精审（[cyrillic-082.json](data/review/cyrillic-082.json)–[083.json](data/review/cyrillic-083.json)，[review-082.md](data/review/review-082.md)）落地 **+603 条**，三轮尾项逐条人工复核（[cyrillic-084.json](data/review/cyrillic-084.json)–[086.json](data/review/cyrillic-086.json)，[review-084.md](data/review/review-084.md)）落地 **+501 条**，四轮 387 条带格尾项逐条精挖（[cyrillic-087.json](data/review/cyrillic-087.json)，[review-087.md](data/review/review-087.md)）再收回 **+115 条**高价值常用/学术/成语短语（`сайд нарын зөвлөл`、`улсын оршуулга`、`ерөнхий консулын газар`、`тийм ч учраас`、`танин мэдэхүйн онол`、`урьдчилан сэргийлэх тарилга`、`нарсны боргоцой` 等）。

---

## 编纂与审校核心规范（严格继承）

- **锚点与保守原则**：严格以传统蒙古文、词条 ID、**区分大小写的栗林均转写**（严禁对转写 `.lower()`，否则 `U/u`、`O/o`、`G/g`、`S/s` 音位塌缩）、原义和例句为锚。西里尔采用蒙古国《Журамласан толь》喀尔喀标准正字法，宁缺毋滥。保留变体选择符（`U+180E`）、窄不间断空格（`U+202F`）、隐性 `n` 和同形词号。
- **叠加层安全红线**：
  - 正式覆盖层位于 `app/src/main/assets/`（`cyrillic-additions.json`、`cyrillic-corrections.json`、`definition-corrections.json`、`pronunciation-corrections.json`、`headword-corrections.json`），保持原始 `dictionary.json`、音频及原释义不变。
  - 新增西里尔词条前必须校验：① 不在 [held-033.json](data/review/held-033.json) 与 `tools/test_review.py` 全部显式排除 ID 集合中；② 与原始 `dictionary.json` 的 `mongolian` / `transliteration` 完全一致（避免在 `overlay-differences.csv` 引入新增 warning）；③ 严禁将 `Ugei` 拆成独立 `үгүй`；④ 核对连写词冲突（`solid in toli_words`）、`uqaGan → ухаан` 末位 `-н` 及专名大小写。
- **释义差异标注规则**：
  - 同一词性下保留内蒙古原义和例句在前；仅在存在实质语义差别时新增义项。
  - 明显可由原义直接引申、内蒙古也能自然理解的现代通用义或引申义（如“共枕→结为夫妻”、“网络”、“视频”、“广场”）**不加地域标签**；相近义项合并在同一编号下。
  - 确属蒙古国特有/核心分化的义项标完整 `〈蒙古国〉`（不简写）；`〈转〉` 仅标转义；不同词性分别用 `〔名〕〔形〕〔及〕` 等分组；两地同物异名尽量用括注保留内蒙古叫法。
  - 不要覆盖已有工作站决定（`data/review/workstation-decisions-*.json`）；新建义项批次前核对最新编号（当前已至 `definition-senses-019.json` / Batch `087`）。

---

## 本地零 Token 查证工具

本机已建好两套权威离线 SQLite 索引（不进 Git 与 APK），优先批量查证后再按需少量联网复核：

1. **Toli 释义库**：`collection/lexicon/public-pairs/toli-glosses.sqlite`（`gloss` 表，138,615 条释义、123,556 个去重词头、124,030 个西里尔语料词频词形）。
   ```sh
   python3 -B tools/toli_lookup.py --chars 0 алим зурагт 'гар бөмбөг'
   python3 -B tools/toli_lookup.py --chars 90 3828 49214 49220
   ```
2. **双语标题与词义索引**：`collection/lexicon/bilingual-index.sqlite`（`wiki_links` 表 `32,950` 条蒙汉英俄维基对照 + `kaikki_senses` 表 `6,025` 条词义）。
3. **喀尔喀格变引擎**：
   ```sh
   python3 -B tools/khalkha_declension.py
   ```
   （缺失 `toli-glosses.sqlite` 时可用同目录 `mongolian_dictionary.csv` 运行 `python3 -B tools/toli_lookup.py --build`；详见 [docs/lexicon-validation.md](docs/lexicon-validation.md)。）

---

## 下一步建议

1. **高优先级 — 释义差异审校（Batch 088+）**：全库西里尔文已达 **96.37%**（非带格 **96.41%**、带格 **96.14%**），全库仅余 `1,919` 条高噪声尾项（重定向/参见、拟声叠词、内蒙古汉语借词、方言古语）；当前收益最高的方向是继续推进高频词与常用短语的 `〈蒙古国〉` / 现代通用新义补全，将 `definition-corrections.json` 从 **587 条推进至 700–800+ 条**（记得同步更新 `app/src/androidTest/java/org/example/mongoldictionary/PerformanceChecks.java` 中的总数断言）。
2. **中优先级 — 分批梳理提交 Git**：当前分支累积了大量已充分测试的成果（Batch 001–087、格变引擎、UI 优化、Bolor Toli 署名），可按「工具与测试 / 拼写覆盖层 / 释义覆盖层 / Android UI」逻辑清晰地分批提交（提交前再次核对 `.gitignore`，确保本地大索引与日志不被误提交）。
3. **可选精修 — 剩余 1,919 条缺失西里尔文尾项**：包含 `1,647` 条非带格 + `272` 条带格（多为重定向条目、方言、拟声叠词、汉语借词与罕见古语），坚持宁缺毋滥。

---

## 变更后必跑验证清单

```sh
python3 -B tools/build_dictionary_db.py
python3 -B tools/review_dictionary.py
python3 -B -m unittest discover -s tools
./gradlew -Plite :app:assembleDebug --offline
git diff --check
```

- 每次落盘新批次前先备份 `dictionary.db` 到 `/tmp`，重建后做全库 52,904 行逐行 Diff，确认 `changed_other == 0`、无意外字段变动且搜索索引（`search_values`）正常命中。
- 新增 `definition-corrections.json` 条目后，务必同步更新 `PerformanceChecks.java` 的总数断言。
- 注意 Lite 构型为 Gradle 属性 `-Plite`（不是 `:app:assembleLiteDebug`）；如需同时编译 AndroidTest，执行 `./gradlew -Plite :app:assembleDebug :app:assembleDebugAndroidTest --offline`。
