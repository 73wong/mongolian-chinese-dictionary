# ᠦᠭᠡᠢ 连写审校

下表和 CSV 保留初审时的编号及状态。[第 007 批](review-007.md)已从暂缓项中补入 41 条，后续查证会跳过这些词条。

本轮仅覆盖传统词头中独立成词、位于末尾的 ᠦᠭᠡᠢ。共 544 个缺项，其中 345 个为双单元词头。其余 199 个多单元词头暂缓，含 21 个带窄不换行空格或转写连字符的词头。这些标记仅用于排除，不能直接判断语法格。

| 处理 | 条数 | 抽查重点 |
| --- | ---: | --- |
| [003 审校单](review-003.md) · [JSON](cyrillic-003.json) | 112 | 包含 [已确认的 3 个样例](cyrillic-notes.md)，其他词逐项对照词义 |
| [004 审校单](review-004.md) · [JSON](cyrillic-004.json) | 45 | 隐性 n、前词同形、异头同拼或拼写词表未佐证 |
| [暂缓及全部 ID 对照](ugei.csv) | 188 | 在 CSV 中筛选「暂缓」，候选栏留空 |

两批共 157 条，含 154 条新提案。按词条 ID 计数，不合并同拼词。未写入正式覆盖层。审校时可直接回复批次和序号。

## 判断依据

传统蒙古文按 NFC 匹配，保留变体选择符和分隔符。首选原样前词，仅在无直接匹配时查找带 (᠊ᠨ) 的前词。只使用一致的单一拼写。隐性 n 的括注处理单列复核。候选用前词拼写加 -гүй，不用音标反推。转写仅作结构检查。

* 「详解」链接到《蒙古语大详解词典》的整词页。「维词」表示[蒙古语维基词典词头索引](https://dumps.wikimedia.org/mnwiktionary/latest/)有同拼写标题。「词表」指 [dict-mn](https://github.com/bataak/dict-mn) 2026.11.10 版直接列出该词形。满足其中一项可送审。
* 「词缀」仅表示 dict-mn 的前词标志可经无条件、零变化规则接 08 类 гүй。单凭这项不能送审，还需在至少两个[蒙古语维基百科](https://dumps.wikimedia.org/mnwiki/latest/)正文页匹配整词。百科计数按主名字空间非重定向页去重，忽略大小写。链接指向一个示例页，百科源码可能含模板、人名或同形词。页数不能代表用户查词频率。
* 上述证据用于核对拼写，无法确认所有义项。只有标明「已确认拼写」的行经过项目维护者确认。原释义与例句见 CSV，词义存在疑问时保留原记录。

## 双单元暂缓原因

每条仅列首个命中原因。结构不符、疑似动词否定、参见、歧义或缺少整词证据都不会自动写入 JSON。

| 原因 | 数量 |
| --- | ---: |
| 整词证据不足 | 99 |
| 参见或等号 | 30 |
| 疑似动词否定 | 23 |
| 前词义项或词干需单核 | 14 |
| 前词有不同拼写 | 6 |
| 完整词头重名 | 6 |
| 前词多形或含括注 | 5 |
| 方言或用法标记 | 3 |
| 无对应前词 | 2 |

## 复核与再生成

脚本 [review_ugei.py](../../tools/review_ugei.py) 只读成品库。将以下四个公开快照放在项目根目录的 verification/，文件名和 SHA-256 见脚本 FILES。运行 `python3 tools/review_ugei.py` 重建清单。上游 latest 和 main 会更新，换快照前请另存旧报告，复核指纹与词缀规则。

* [mn_MN.dic](https://raw.githubusercontent.com/bataak/dict-mn/main/mn_MN/mn_MN.dic) 和 [mn_MN.aff](https://raw.githubusercontent.com/bataak/dict-mn/main/mn_MN/mn_MN.aff)，Batmunkh Dorjgotov，MPL 2.0。
* [mnwiktionary-titles.gz](https://dumps.wikimedia.org/mnwiktionary/latest/mnwiktionary-latest-all-titles-in-ns0.gz) 和 [mnwiki-pages.xml.bz2](https://dumps.wikimedia.org/mnwiki/latest/mnwiki-latest-pages-articles.xml.bz2)，Wikimedia 项目贡献者。仓库仅保留比对结果、页数和链接。
