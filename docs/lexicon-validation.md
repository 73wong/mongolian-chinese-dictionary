# 本地词典校验与定向补查

## 日常使用

已建好索引时，在项目根目录运行下列命令即可核对第 003 和 004 批。全程离线，屏幕只显示统计。单批可在末尾加 `004`。脚本只接受现阶段不带格标记、由一个前词和独立 ᠦᠭᠡᠢ 组成的候选。其他结构需先确认相应规则。

```sh
python3 tools/lexicon_index.py check
```

- `collection/lexicon/check-003-004.csv` 保存全表。按词条 ID 回溯原文，保留两个 амаргүй。不以同一个西里尔拼写合并记录。
- `collection/lexicon/check-003-004.priority.csv` 仅列外典返回其他词形，或在两份词典中均无词头、无维词正文命中且缺少既有详解链接的记录。这是补查列表。其他词条仍要按原批次审校。尤其不能省略[第 004 批义项复核](../data/review/review-004-senses.md)。
- 表中 `head_sources` 为独立词头来源，`exact_pairs` 要求同一来源、同一记录同时匹配两种文字。只做 NFC 和首尾空白整理，保留词内空格、变体选择符和分隔符。只认明确的传统文字段。其他拼写进 `other_forms`，不判错。词典正文按整词去重计页，可能含模板和同形词。示例页只供定位，百科页数仅供参考。
- 先看统计和补查列表，再按需打开具体行。已有[查询笔记](../data/review/lexicon-checks.json)通过 ID、传统词头和候选拼写三项匹配，不自动重查。未找到的条目会保留日期和原因，换来源或更新快照后可再查。任何命中均不替代义项审校，不写入 APK。

## 2026-12-16 试跑

| 指标 | 003 与 004 合计 | 仅 004 |
| --- | ---: | ---: |
| 候选词条 | 157 | 45 |
| 不同西里尔拼写 | 156 | 44 |
| 至少一份本地词典有独立词头 | 47 | 14 |
| 上一行中传统文也精确对应 | 3 | 1 |
| 无独立词头，维词正文出现 | 103 | 31 |
| 两者均无 | 7 | 0 |
| 扣除已有详解链接后优先补查 | 6 | 0 |

本机这次完整建库约 19 秒，索引约 21 MiB，已有索引查询 157 条约 0.05 秒。用时会随机器与快照变化。两份词典互补，Kaikki 单独贡献 5 条词头命中。三个双文匹配是 азгүй、алзашгүй、аальгүй。许多传统文有不同编码，或来源只收西里尔词，未命中不能据此否定候选。

补查第 003 批第 53、54、77、78、83、88 条后，发现[第 77 条的相关搭配](https://mongoltoli.mn/dictionary/detail/105001)支持「无关」，[第 88 条的词典释义](https://www.mongoltoli.mn/search.php?opt=1&ug_id=56920)支持「特别、非常」。其余四条没有找到充分的直接证据。六条均未合并。两份原审校单共 43,572 字节，补查 CSV 含笔记约 1.4 KB。两者用途不同，文件字节数不能换算成实际模型 Token 或准确率。

## 数据与刷新

本地纯 Python 3.9+ 索引只需要三个文件。复用已有包即可。原始包和数据库均在 Git 忽略路径。处理时流式读取 XML，索引保存词头、候选对照、页数和示例标题，不保存词典正文。更新按来源及 SHA-256 判断，在 SQLite 事务中按来源替换。三份数据不会调用 ADB 或旧的 App 导入流程。

| 来源 | 本地路径 | 本次规模 |
| --- | --- | ---: |
| [蒙古语维基词典](https://dumps.wikimedia.org/mnwiktionary/latest/) | `verification/mnwiktionary-pages.xml.bz2` | 45,028 个非重定向正文页 |
| [蒙古语维基百科](https://dumps.wikimedia.org/mnwiki/latest/) | `verification/mnwiki-pages.xml.bz2` | 32,630 个非重定向正文页 |
| [Kaikki 蒙古语数据](https://kaikki.org/dictionary/Mongolian/index.html)，由 [Wiktextract](https://github.com/tatuylonen/wiktextract) 从英语维基词典提取 | `collection/lexicon/kaikki-mn.jsonl` | 6,712 条记录 |

```sh
python3 tools/lexicon_index.py build
python3 tools/lexicon_index.py check
```

如果本地没有包，可在独立环境中使用 [Scrapy](https://docs.scrapy.org/en/latest/) 下载。默认只请求白名单中指定的数据包，已有文件直接返回。显式加 `--refresh` 才联网检查已有文件。首次没有响应元数据时可能下载全包。下载器启用证书校验，限制单并发，间隔 4 秒。先用 Protego 检查 robots 规则，规则不可读、限速不兼容、出现重定向或 HTTP 429 时停止。网络错误和 502、504 最多重试一次。没有跟随词条链接、账号登录或浏览器自动化。

```sh
python3 -m venv collection/lexicon/venv
collection/lexicon/venv/bin/python -m pip install -r tools/requirements-lexicon.txt
collection/lexicon/venv/bin/python tools/lexicon_fetch.py kaikki
collection/lexicon/venv/bin/python tools/lexicon_fetch.py mnwiktionary
collection/lexicon/venv/bin/python tools/lexicon_fetch.py mnwiki
collection/lexicon/venv/bin/python tools/lexicon_fetch.py kaikki --refresh
collection/lexicon/venv/bin/python -B -m unittest discover -s tools -p 'test_lexicon.py'
```

实测 Kaikki 首次条件请求因压缩格式对应的 ETag 不同返回 200，内容 SHA-256 不变。使用新标识再次请求得到 304。默认复用本地文件时没有网络请求。Wikimedia 使用本机已有公开包，本次尝试读取其 robots 文件超时，尚未验证下载器对这两个包的在线更新。Kaikki 已将该语言的后处理下载标为弃用，请保留快照。若入口撤下，继续用本地文件并检查[上游原始数据](https://kaikki.org/dictionary/rawdata.html)，不要自动改抓整站。

新包格式校验通过但散列变化时，下载器将包和元数据分别暂存到原路径与 `collection/lexicon/来源名.json` 对应的 `.next` 文件。确认来源、条数与样例后保留旧版备份，成对替换，再执行 build 和 check。先前的 review_ugei.py 固定了维基快照散列，需要重现原审校结果时请沿用旧包。

## 网页采集取舍

《蒙古语大详解词典》本次未能读取 robots 规则，未启动自动抓站。现阶段只保留定向核对过的来源链接和审校笔记。若取得适用的访问许可，优先申请双文词头导出。仅能按页查询时，先试少量明确词条链接，按域名、词条 ID 去重，把同拼不同义的来源分别保存。抽查传统文、同形词编号和例句后再扩大范围。对于大队列，可使用 [Scrapy 作业恢复](https://docs.scrapy.org/en/latest/topics/jobs.html)及[自动调速](https://docs.scrapy.org/en/latest/topics/autothrottle.html)，本轮单包下载无需持久化网页队列。

[蒙古国正字法规范词典](https://toli.gov.mn/p)标明未经许可不得复制和再利用数据库，本轮未采集。另有[机器生成的双文对照表](https://github.com/bigune/khudam/blob/main/data/SOURCES.md)，其来源说明指出缺少人工审核且存在多义映射损失，不作为独立确认证据。

## 传统蒙古文反查

[本次双文复核](../data/review/pair-audit.md)和[第 005 批抽查](../data/review/review-005.md)均只供审校。初次使用或索引版本改变时先运行 build。索引 v3 仅提取蒙古语维词传统书写栏目，跳过例句、变格表和无法直接解析的字形。反查另读 Kaikki 传统文词头下标签恰为 Cyrillic 的形式，这些形式不增加西里尔独立词头数。

```sh
python3 tools/lexicon_index.py build
python3 tools/audit_pairs.py
python3 tools/lexicon_index.py check 003 004 005
```

默认使用两个维词来源，得到 3,033 个不同双文对。可选的第三份词典出自 YAMAKOSHI, Yasuhiro. 2017–2025. [Database of Basic Vocabulary in Mongolic Languages](https://mongolicbv.aa-ken.jp/)。仅在符合该站 CC BY-NC 4.0 条件的非商业核查中使用。将[单文件下载版](https://mongolicbv.aa-ken.jp/download/download_version_20260325.html)原样保存到 `collection/lexicon/ilcaa-20260325.html`。运行 `python3 tools/audit_pairs.py --ilcaa` 才会读取。脚本核对指定版本散列和 921 条记录，逐条提取传统文字段与 Cyrl. 栏。筛得 775 个不同对照，去重后合计 3,503 对。本次增加 470 对，003 和 004 前词有对应的条目由 40 增至 49，整词双文命中仍为 3。

结果写到 `collection/lexicon/`，再次执行会更新同名 CSV。先看 `pair-priority.csv` 的 17 个 ID，含 7 个发布覆盖层差异、2 个暂缓项和 8 个其他缺项。需要展开时看 `pair-review.csv` 及 `stem-review.csv`。前者按组保留命中记录，已发布项与成品库已有拼写有重叠。后者按 003 和 004 的 ID 保留前词及整词结果。005 是暂缓项中的人工抽查子集，原表仍保留暂缓标记。

仅比较一或两个单元、无转写连字符且无窄不换行空格的词头，不剥离格后缀。结构筛选不能保证识别所有语法格。相同词头多个拼写并存时保留全部，括注和多行差异单列。未找到传统文、正文中出现或前词有对应都不会触发自动补全。原数据、反查输出和 SQLite 索引均无需提交。

```sh
collection/lexicon/venv/bin/python -B -m unittest discover -s tools -p 'test_lexicon*.py'
python3 -B -m unittest discover -s tools -p 'test_review*.py'
```

## 大详解词典取数试验

[样本结果](../data/review/mongoltoli-pilot.md) · [外典 ID 对照](../data/review/mongoltoli-links.tsv) · [核验工具](../tools/mongoltoli_review.py)

2026-12-16 核查了[官网](https://www.mongoltoli.mn/dictionary/)、[编纂方法](https://mongoltoli.mn/argazui.php)及[联系方式](https://mongoltoli.mn/dictionary/contact)。官网明确介绍可离线使用的 App。未查到面向开发者的公开整库导出、文档化 API 或可核实授权的第三方镜像。两个域名的 HTTPS robots.txt 在本机出现 TLS 连接中断。未关闭证书验证，未启动整站访问。访问失败不能说明网站禁止或允许采集。

当前可用的途径是对少量明确词条做定向核对。扩大范围优先向官网询问能否取得双文和转写字段的导出许可，另行确认是否允许公开衍生校正、如何署名。第三方打包文件未经来源和许可核实，不纳入本地词库。联系草稿见[取数询问](mongoltoli-request.md)。

### 离线复查

```sh
python3 tools/mongoltoli_review.py --list-only
python3 tools/mongoltoli_review.py
python3 -B -m unittest discover -s tools -p 'test_mongoltoli_review.py'
```

第一条只读取仓库中的候选和映射表。第二条需要本地 `collection/lexicon/mongoltoli/heads.tsv`，也可用 `--heads 文件路径` 指定同格式数据。按 UTF-8 TSV 保存，表头依次为 `source_id`、`word`、`sense`、`traditional`、`roman`。每个外典 ID 一行，有同形词号时用罗马数字。没有取得完整字段时省略该行，不能用候选填空。输出的 `comparison.tsv` 和 `missing.tsv` 位于同一缓存目录。后者仅列未取得字段的 ID。

已有本地单条详情的可见文本时，可用 `python3 tools/mongoltoli_review.py --extract 目录` 试提取。文件名为外典数字 ID 加 `.txt`。只处理对照表列出的文件。输入需保留单行大写词头、可选罗马序号和 Image 标记，传统文单独一行，下一非空行为转写。遇到 ХӨРШ ҮГ 邻词栏目即停止。多标题、多词形或缺字段会报错。仅在 `heads.next.tsv` 暂存本次输入的结果，使用 `--heads` 检查后再决定是否更新本地表。该脚本没有网络请求。

同形词按来源 ID 分开，明确绑定的序号不同则报冲突。传统文按 NFC 保留词内空格、变体选择符。对照转写时仅处理本批涉及的 G、U、O、j、c、S、下划线和末词连接符，两个已发布参见另去掉末尾的可选 n 和序号。转写仅用于提示，不用来自动批准词形或义项。

## 补充词表和词条编号

2026-12-16 增补两份 CC0 词表和一份第三方网页标题索引。[第 006 批共审单](../data/review/review-006.md)只保留逐条查到相关义项的两条记录。所有对照文件都放在 Git 忽略的 `collection/lexicon/public-pairs/`，不会成为应用依赖。

| 本地文件 | 来源与版本 | 处理方法 |
| --- | --- | --- |
| `eck.csv` | Greg Eck 的 [cyrillic_mongol.csv](https://github.com/suragch/mongolian-datasets/blob/bccea69accbcba06e503cb55d8176f55c56a3d68/eck/cyrillic_mongol.csv) | 制表符分列，使用 Khalka 和 Chakhar 两栏，排除标有 @10、@90、圣经或专名标记的行。保留 9,018 对。 |
| `mazaalai.csv` | Mazaalai 等人的 [dataset.csv](https://github.com/suragch/mongolian-datasets/blob/bccea69accbcba06e503cb55d8176f55c56a3d68/mazaalai/dataset.csv) | 使用 cyrillic 与 unicode 栏，保留 16,751 对。按[上游说明](https://github.com/suragch/mongolian-datasets/blob/bccea69accbcba06e503cb55d8176f55c56a3d68/mazaalai/README.md)，实际核对的是 Menksoft 字形，Unicode 转换可能有差异。冲突项留人工审核。 |
| `word-list.csv` | [mongol-surah/toli-audios 的词头编号清单](https://github.com/mongol-surah/toli-audios/blob/eb39d02e09f6b8aea137c82193b046c758daa7a3/word-list.csv)，2023-02-20 | 141,512 个编号，含 4,447 个 None。仅按大写西里尔单词、可选罗马序号筛出 59,457 个编号，52,271 种拼写。只用于本机定位公开页面，未见完整数据再分发授权。 |

前两份来自[同一个采用 CC0 的仓库](https://github.com/suragch/mongolian-datasets)，仅取一到两个传统文单元和独立西里尔单词，去重得到 25,078 对。第三份只有标题和编号，缺传统文、转写和义项。抽查先前 39 个已核链接，34 个符合项目候选和已指定序号，2 个定位到已知 азарга 拼写冲突，3 个返回 None。已知有网页的条目也可能缺失，所以空值不能否定候选。

将三个固定版本的原始文件按表中名称保存后，运行以下离线命令。脚本按 SHA-256 校验版本。前两个命令复现本次包含大学非商业核查数据的统计，去掉 `--ilcaa` 可只用维词和补充词表，不需要大学词典。最后一行仅运行测试。

```sh
python3 tools/audit_pairs.py --cc0 --ilcaa
python3 tools/review_toli_titles.py --ilcaa
python3 -B -m unittest discover -s tools -p 'test_public_pairs.py'
```

本次合并后共 27,233 对，原先为 3,503 对。003 和 004 的 157 个候选中，前词双文相符由 49 增至 132 条，其中 3 条还存在其他拼写。整词双文精确对应由 3 增至 8 条。第三方标题索引另有 138 条同拼写命中，覆盖 137 种拼写，116 条同时满足前词双文相符和标题命中。这些数字存在重叠。不给命中赋予自动批准或义项判断的含义。

开启 `--cc0` 后，输出另存到上述 public-pairs 目录，原始报告可独立复现。`title-check.csv` 对照原 157 条和暂缓中整词证据不足的 99 条，`title-leads.csv` 只列 50 个新线索。两者不会覆盖原审校批次。

## 官方渠道跟进

[官方 Android 应用说明](https://play.google.com/store/apps/details?hl=mn&id=mn.inll.mas.ac.mongoltoli)列明编纂方和移动端技术支持方，并说明含传统蒙古文、转写和同形词信息。可向[词典编辑方](https://mongoltoli.mn/dictionary/contact)询问使用条件，技术问题可请[蒙古国科学院数学与数字技术研究所](https://imdt.ac.mn/holboo-barikh)转交维护人员。尚未拿到官方导出或批量查询许可。另查到的 [CoPiT 研究项目](https://aclanthology.org/2026.emnlp-main.2685/)包含翻译训练数据，未用作官方词典证据。

## 按编号或整词核对释义

本地工具使用[固定版本的第三方释义快照](https://github.com/nyambayar0118/artificial_intelligence_project/blob/b0ca895943f0d07b82ae8d68c183f75164e70362/dictionary/words/mongolian_dictionary.csv)。将其保存在 `collection/lexicon/public-pairs/mongolian_dictionary.csv`。首次使用或换版时运行第一行，后续只运行查询。工具校验固定版本的 SHA-256、列名、编号及链接，在同目录生成只供审校的 SQLite 索引。快照共 138,618 行，跳过 3 个空释义，入索引 138,615 行。快照和索引都不进版本库或 APK。

```sh
python3 -B tools/toli_lookup.py --build
python3 -B tools/toli_lookup.py --chars 0 алим зурагт 'гар бөмбөг'
python3 -B tools/toli_lookup.py --chars 80 3828 49214 49220
```

先查编号，再给有歧义的词取短摘录。按西里尔词查询时保留全部同形编号，按数字查询时只取该编号。相同查询参数只处理一次。英文短横线表示本地没有非空释义。摘录默认 90 字符，最多 500 字符。截断可能漏掉后续义项，需再读对应原条。详解标题库和释义快照同源，不能重复计证。审核结论见[两地用法审校 003](../data/review/definition-senses-003.md)。
