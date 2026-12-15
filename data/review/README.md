# 第一批词库审校单 · 待人工抽查

共 52,904 条，含西里尔字母 26,679 条。缺项 26,225 条，其中按空白切分仅一个单元的有 61 条。多词词头及带窄不换行空格的后缀均可能被分开。没有用户查词频率记录，本批按日常场景选词。

## 西里尔补全候选

[增量 JSON](cyrillic-001.json) 仅供审校。按 NFC 传统蒙古文唯一词头、空目标字段、中文义项和分词拼写核对。保留原词序及 Unicode 控制符。点击候选查看《蒙古语大详解词典》的词条或搭配。请逐项确认词义和正字法，尤其注意“天气”与“气候”的义域差别，以及“去年”在来源中作为同义释文出现。未用察哈尔音标反推拼写。审校前不写入正式覆盖层。

| 传统蒙古文 | 原转写 | 原释义 | 候选及来源 | 原页段 |
| --- | --- | --- | --- | --- |
| ᠠᠷᠠᠳ ᠲᠦᠮᠡᠨ | arad tUmen | 人民。 | [ард түмэн](https://mongoltoli.mn/dictionary/detail/91229) | 86b |
| ᠪᠠᠭ᠎ᠠ ᠰᠤᠷᠭᠠᠭᠤᠯᠢ | baG_a surGaGuli | 小学。 | [бага сургууль](https://mongoltoli.mn/dictionary/detail/9729) | 415a |
| ᠶᠡᠬᠡ ᠰᠤᠷᠭᠠᠭᠤᠯᠢ | yeke surGaGuli | 大学。 | [их сургууль](https://mongoltoli.mn/search.php?opt=1&ug_id=52997) | 1394a |
| ᠡᠴᠢᠭᠡ ᠡᠬᠡ | ecige eke | 父母，双亲。 | [эцэг эх](https://mongoltoli.mn/dictionary/detail/137690) | 140c |
| ᠨᠡᠢᠰᠯᠡᠯ ᠬᠣᠲᠠ | neislel qota | 首都，京城，京都。 | [нийслэл хот](https://mongoltoli.mn/dictionary/detail/62359) | 358b |
| ᠮᠣᠩᠭᠣᠯ ᠭᠡᠷ | mongGol ger | 蒙古包。 | [монгол гэр](https://mongoltoli.mn/dictionary/detail/57392) | 824c |
| ᠰᠦᠲᠡᠢ ᠴᠠᠢ | sUtei cai | 奶茶。 | [сүүтэй цай](https://mongoltoli.mn/dictionary/detail/122506) | 966c |
| ᠰᠢᠨ᠎ᠡ ᠵᠢᠯ | sin_e jil | 新年。 | [шинэ жил](https://mongoltoli.mn/dictionary/detail/42570) | 900b |
| ᠥᠩᠭᠡᠷᠡᠭᠰᠡᠨ ᠵᠢᠯ | Onggeregsen jil | 去年。 | [өнгөрсөн жил](https://mongoltoli.mn/dictionary/detail/42570) | 270b |
| ᠴᠠᠭ ᠠᠭᠤᠷ | caG aGur | 天气，气象。 | [цаг уур](https://mongoltoli.mn/dictionary/detail/122124) | 1225b |

另见[第二批审校单](review-002.md)，按释义中的复现次数选词。

## 全库筛查

- [释义及参见](definitions.csv) 收录原审计的 85 条待核 ID，另按显示文本独立标记 3 条疑似乱码或空值、25 条仍以箭头或等号开头的记录。不同规则可命中同一 ID。优先核对 arasun 原页，避免猜改。
- [同形词](homographs.csv) 有 1071 组相同词头。优先看 same_form 的 73 行，词头与转写都相同。其余保留作同形异义对照，不能据此合并。
- [覆盖差异](overlay-differences.csv) 比较应用全部规则后的最终值。已重新运行参见规则，结果与现存清单一致。有 61 条参见差异的最终值由后续释义更正明确指定。缺失的参见 ID 中，959 条对应隐性 n 合并表，3 条对应早期单独确认的合并，保留词头均存在。

| 覆盖层 | 输入 | 成品中无该 ID | 存在但值或锚点不同 |
| --- | ---: | ---: | ---: |
| cyrillic-additions | 197 | 0 | 0 |
| headword-corrections | 18 | 0 | 0 |
| pronunciation-corrections | 33 | 0 | 0 |
| definition-corrections | 92 | 0 | 0 |
| reference-resolutions | 7143 | 962 | 61 |

在项目根目录先运行 `python3 tools/build_dictionary_db.py`，再运行 `python3 tools/review_dictionary.py` 生成本报告及清单。
