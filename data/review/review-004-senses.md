# 第 004 批 · 外部词典复核

原始[审校单](review-004.md)中的 45 条记录对应 44 种拼写。按原序号、传统蒙古文和 ID 对照，保留同拼异义。以下仅为抽查意见，未修改正式词库。

| 结论 | 条数 | 判断范围 |
| --- | ---: | --- |
| 主要义项相符 | 23 | 外典释义或明确搭配支持本条主要含义，仍须抽查 |
| 部分相符 | 21 | 支持部分用法，其他义项、语体或传统词形需另核 |
| 暂缓 | 1 | 第 25 条拼写有据，义项差距仍需抽查 |

先看第 2、3 条。上一版把两条 амаргүй 都指向了第 I 义，现按传统词头分别引用第 II、I 义。第 2 条的夸人用法还缺直接例证。另请特别留意第 14 条的前词异形和第 17 条的马背鞍伤用语。详解原页常将末词编码为 ᠦᠭᠡᠶ，本库用 ᠦᠭᠡᠢ。两者的码位有差异，核对时保留原形，没有按字形全库替换。

## 核对范围

- [蒙古语维基词典公开快照](https://dumps.wikimedia.org/mnwiktionary/latest/mnwiktionary-latest-pages-articles.xml.bz2)中有 12 种拼写是独立词头，另外 32 种仅匹配到其他页面中的整词。表中「维词·某词」链接到含该拼写的相关释文或例子。正文提及仅能说明该拼写有使用记录。
- 同时查找《蒙古语大详解词典》的词条与搭配，有用的页面逐行链接。相关用法包括反例。第 25 条还在 OpenDataLab 复查了词性与释义。各站可能共享材料，不能将相同释义计作两次独立证实。已排除只在相邻词目录出现的命中。
- [核对脚本](../../tools/check_wiktionary.py)用 `python3 tools/check_wiktionary.py` 检查每行词头、拼写、ID 和维词链接所指页是否有整词记录，不自动判断语义。下载包放在 `verification/mnwiktionary-pages.xml.bz2`，本次 SHA-256 为 `1d98e4433912d68fd3cad2df1339c4bb43af08b28411512f714017455f2dd245`。在线页面和 latest 快照可能变化。
- 保留本库传统蒙古文和原中文释义。没有导入外典原文，没有扩展到其他批次或带格短语。表中抽查结论均按本库义项理解。

## 逐项意见

| 序号 | 传统蒙古文 | 候选 | 判断 | 核对意见 | 来源 | 词条 ID |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | ᠠᠷᠭ᠎ᠠ ᠦᠭᠡᠢ | аргагүй | 主要义项相符 | 无法、没有别的办法及表示认可的用法均有对应。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/6617) · [维词·арга](https://mn.wiktionary.org/wiki/арга) | `entry-ca7694e1-c67f-5016-b3ad-f8d58d500ca6` |
| 2 | ᠠᠮᠠᠷ ᠦᠭᠡᠢ | амаргүй | 部分相符 | 详解Ⅱ支持事情不容易。原例用来夸人了不起，褒义程度需另看。 | [详解·词条](https://mongoltoli.mn/search.php?opt=1&ug_id=4584&word=АМАРГҮЙ) · [维词·даваа](https://mn.wiktionary.org/wiki/даваа) | `entry-789c3602-4035-5347-bc35-fee2385980a6` |
| 3 | ᠠᠮᠤᠷ ᠦᠭᠡᠢ | амаргүй | 主要义项相符 | 详解Ⅰ与心里不安、不得安宁吻合，和第2条分开保留。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/4582) · [维词·зүйл](https://mn.wiktionary.org/wiki/зүйл) | `entry-9737ebc1-8089-5ff9-8c6d-1f56a0b02bf6` |
| 4 | ᠡᠷᠬᠡ ᠦᠭᠡᠢ | эрхгүй | 部分相符 | 有不由自主的固定搭配。无权和必定两义需分别看例句。 | [详解·相关用法](https://www.mongoltoli.mn/dictionary/detail/137148) · [维词·өөр](https://mn.wiktionary.org/wiki/өөр) | `entry-0c9c08ef-992d-5634-b7a6-19bd7dfe499b` |
| 5 | ᠳᠠᠭᠤ ᠦᠭᠡᠢ | дуугүй | 主要义项相符 | 无声及少言均有依据，默坐的例子也对应。 | [详解·词条](https://mongoltoli.mn/print.php?opt=1&ug_id=36018) · [维词·хэл](https://mn.wiktionary.org/wiki/хэл) | `entry-34f46f82-f488-5af0-a0f2-9b567f41f75d` |
| 6 | ᠳᠤᠷ᠎ᠠ ᠦᠭᠡᠢ | дургүй | 主要义项相符 | 不喜欢、不愿意的用法与原义相符。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/35650) · [维词·өгөх](https://mn.wiktionary.org/wiki/өгөх) | `entry-a9ef3bed-664e-5d58-b554-c80bdb383dc3` |
| 7 | ᠶᠣᠰᠣ ᠦᠭᠡᠢ | ёсгүй | 部分相符 | 无礼及不应做某事有支持。原例双重否定要按整句理解。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/40616) · [维词·туйл](https://mn.wiktionary.org/wiki/туйл) | `entry-967024ce-335b-5104-872d-36674d4b1822` |
| 8 | ᠠᠯᠳᠠᠭ᠎ᠠ ᠦᠭᠡᠢ | алдаагүй | 部分相符 | 抄写无误有例证。马步不乱的专门用法待查。 | [详解·相关用法](https://mongoltoli.mn/search.php?opt=1&ug_id=3507) · [维词·нямбай](https://mn.wiktionary.org/wiki/нямбай) | `entry-7c72337b-23d7-5604-bcf5-37b78430a724` |
| 9 | ᠴᠢᠮᠡᠭᠡ ᠦᠭᠡᠢ | чимээгүй | 主要义项相符 | 安静、无声和没有音信均有对应。 | [详解·词条](https://mongoltoli.mn/search.php?opt=1&ug_id=127884) · [维词·чимээ](https://mn.wiktionary.org/wiki/чимээ) | `entry-446e92e0-eca3-5170-b32f-7d7c61e202cc` |
| 10 | ᠲᠠᠭ᠎ᠠ ᠦᠭᠡᠢ | таагүй | 主要义项相符 | 身体不适及不合心意两组义项都有支持。 | [维词词头](https://mn.wiktionary.org/wiki/таагүй) | `entry-3a83fcf1-e7a5-5c74-92ee-60fe90ee71e8` |
| 11 | ᠠᠯᠪᠠ ᠦᠭᠡᠢ | албагүй | 部分相符 | 详解支持不必做某事。无工作与旧时免官差、免贡役应分开看。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/3273) · [维词·ажил](https://mn.wiktionary.org/wiki/ажил) | `entry-68e91b3b-8fc8-58de-a42a-225998b8bd7f` |
| 12 | ᠮᠡᠳᠡᠭᠡ ᠦᠭᠡᠢ | мэдээгүй | 部分相符 | 详解Ⅰ的 мэдээгүй болох 支持失去知觉。与未曾知道的动词形式同拼，不懂事义仍待核。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/59611) · [维词·татуу](https://mn.wiktionary.org/wiki/татуу) | `entry-e218116e-fc71-5520-af1c-b0f5e6448577` |
| 13 | ᠬᠡᠮᠵᠢᠶ᠎ᠡ ᠦᠭᠡᠢ | хэмжээгүй | 部分相符 | 权力不受限制的搭配支持无限义。表示非常的程度用法另核。 | [详解·相关用法](https://mongoltoli.mn/search.php?opt=1&ug_id=120076) · [维词·эрхэт](https://mn.wiktionary.org/wiki/эрхэт) | `entry-b7d68925-8308-52cb-91c7-84b17d67ffed` |
| 14 | ᠬᠣᠣᠷ ᠦᠭᠡᠢ | хоргүй | 部分相符 | 无毒有直接依据。详解Ⅰ的前词作 | [详解·词条](https://mongoltoli.mn/dictionary/detail/110748) · [维词·ирвэс](https://mn.wiktionary.org/wiki/ирвэс) | `entry-33ee3b0a-d03d-545a-ab6b-eac345e20358` |
| 15 | ᠠᠮᠢ ᠦᠭᠡᠢ | амьгүй | 部分相符 | 无生命世界的搭配吻合。化学上的无机义待查。 | [维词·сав](https://mn.wiktionary.org/wiki/сав) | `entry-a2d3d2b3-cfce-5dea-82b3-2b0ebb4cb9e0` |
| 16 | ᠭᠡᠮ ᠦᠭᠡᠢ | гэмгүй | 主要义项相符 | 不要紧、无过错两组意思相符。 | [详解·词条](https://mongoltoli.mn/search.php?opt=1&ug_id=27893) · [维词·бод](https://mn.wiktionary.org/wiki/бод) | `entry-64d8ab7f-6010-5e50-8956-95d2fb06222d` |
| 17 | ᠨᠢᠷᠤᠭᠤ ᠦᠭᠡᠢ | нуруугүй | 部分相符 | 详解第 2 义直接举 нуруугүй морь，支持马背鞍伤。其引申义侧重立场不稳，腰板软需结合用法。维词仅作同拼反例。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/64137) · [维词·сээргүйтэн](https://mn.wiktionary.org/wiki/сээргүйтэн) | `entry-4a3408c6-7e1d-52c0-8226-b3463da3c9e6` |
| 18 | ᠠᠮᠲᠠ ᠦᠭᠡᠢ | амтгүй | 主要义项相符 | 汤无味与谈话乏味分别有用例。 | [维词·ёлбогор](https://mn.wiktionary.org/wiki/ёлбогор) · [维词·заваа](https://mn.wiktionary.org/wiki/заваа) | `entry-ac113037-8aba-5517-b343-dd6806fb6588` |
| 19 | ᠵᠠᠢ ᠦᠭᠡᠢ | зайгүй | 主要义项相符 | 无空隙和亲密两义分别有词典搭配支持。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/45338) · [维词·төө](https://mn.wiktionary.org/wiki/төө) | `entry-dc749e37-c75a-5146-9abf-561be906c3f0` |
| 20 | ᠡᠩ ᠦᠭᠡᠢ | энгүй | 主要义项相符 | 详解以数量和地域为例说明无限、无边。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/136488) · [维词·гасан](https://mn.wiktionary.org/wiki/гасан) | `entry-f2eb829c-1f28-52bd-ad9c-20ab8743763f` |
| 21 | ᠬᠡᠯᠡ ᠦᠭᠡᠢ | хэлгүй | 主要义项相符 | 不能说话及没有音讯均有直接释义。 | [维词词头](https://mn.wiktionary.org/wiki/хэлгүй) | `entry-e1236e12-4afe-5526-b3bf-f4a26a35c96f` |
| 22 | ᠳᠦᠷᠰᠦ ᠦᠭᠡᠢ | дүрсгүй | 主要义项相符 | 取引申义顽皮、胡闹，与原条相符。 | [详解·词条](https://mongoltoli.mn/search.php?opt=1&ug_id=36848) · [维词词头](https://mn.wiktionary.org/wiki/дүрсгүй) | `entry-26094210-07d2-592a-b2fa-1de07fe45a13` |
| 23 | ᠪᠡᠶ᠎ᠡ ᠦᠭᠡᠢ | биегүй | 部分相符 | 无实体、纤弱有支持，生来矮小仍待核。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/13247) · [维词·бодгүй](https://mn.wiktionary.org/wiki/бодгүй) | `entry-ab24b413-8922-5b03-b3fd-5e62de30ff95` |
| 24 | ᠨᠢᠳᠦ ᠦᠭᠡᠢ | нүдгүй | 部分相符 | 视力差、眼力不佳和胡乱动作有支持。疯狂义需再核。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/64591) · [维词·нүүр](https://mn.wiktionary.org/wiki/нүүр) | `entry-c1b802fb-6442-5f91-95a6-abe975ea1584` |
| 25 | ᠠᠨᠳᠠᠰᠢ ᠦᠭᠡᠢ | андашгүй | 暂缓 | 详解转写 andasi-ügei 支持拼写，语义偏向明显可辨、不会认错。本库一丝不苟还缺对应例证。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/5802) · [维词词头](https://mn.wiktionary.org/wiki/андашгүй) · [OpenDataLab](https://opendatalab.mn/dictionary/дайвар%20үг?page=2) | `entry-0f7c8715-99ad-5f1d-87e1-b2dd21e1c7c4` |
| 26 | ᠠᠨᠢᠷ ᠦᠭᠡᠢ | аниргүй | 部分相符 | 安静无声有直接依据。无动于衷待核。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/5976) · [维词·гүм](https://mn.wiktionary.org/wiki/гүм) | `entry-f9bcc4c3-2ab1-5c1e-b96e-ca30bede7612` |
| 27 | ᠰᠡᠪ ᠦᠭᠡᠢ | сэвгүй | 主要义项相符 | 光滑、无瑕的搭配与原义相符。 | [维词·гилгэр](https://mn.wiktionary.org/wiki/гилгэр) | `entry-a25da7c4-488b-5391-a352-01f027f4442f` |
| 28 | ᠪᠠᠢᠷᠢ ᠦᠭᠡᠢ | байргүй | 部分相符 | 详解支持无住所，没座位和孩子坐不住待核。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/10730) · [维词·гаргах](https://mn.wiktionary.org/wiki/гаргах) | `entry-15909b21-f3f8-5f96-9512-f250f219ad91` |
| 29 | ᠥ᠌ ᠦᠭᠡᠢ | өөгүй | 主要义项相符 | 无瑕及平整两种用法都有依据。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/72425) · [维词·дунж](https://mn.wiktionary.org/wiki/дунж) | `entry-9f0ace10-817b-5d39-b068-ec39da9b7a19` |
| 30 | ᠳᠠᠪᠤᠰᠤ ᠦᠭᠡᠢ | давсгүй | 主要义项相符 | 水不含盐及食物未放盐或盐少均有支持。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/29496) · [维词·цэнгэг](https://mn.wiktionary.org/wiki/цэнгэг) | `entry-a2570c48-6444-595d-b013-e226ac2d0f62` |
| 31 | ᠡᠷᠭᠢᠯᠲᠡ ᠦᠭᠡᠢ | эргэлтгүй | 主要义项相符 | 一去不返、不再回转的用法相符。 | [详解·相关用法](https://mongoltoli.mn/search.php?opt=1&ug_id=18523) · [维词·буцалтгүй](https://mn.wiktionary.org/wiki/буцалтгүй) | `entry-d6511d50-b9d1-58e5-a183-15a42ca618ce` |
| 32 | ᠲᠠᠪᠠ ᠦᠭᠡᠢ | тавгүй | 部分相符 | 不舒适与心情不快有支持，表示不愿意的用法另核。 | [维词词头](https://mn.wiktionary.org/wiki/тавгүй) | `entry-c2aff612-0f56-531a-b99e-724ba096ebc9` |
| 33 | ᠲᠡᠪᠴᠢᠶᠡᠷᠢ ᠦᠭᠡᠢ | тэвчээргүй | 主要义项相符 | 缺少耐心、不能自持均有支持。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/92248) · [维词·золигтох](https://mn.wiktionary.org/wiki/золигтох) | `entry-31888e4f-eb85-5a6b-b42b-eccb3af52f72` |
| 34 | ᠵᠢᠷᠦᠬᠡ ᠦᠭᠡᠢ | зүрхгүй | 主要义项相符 | 胆怯、缺少勇气与详解释义相符。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/50079) · [维词·айх](https://mn.wiktionary.org/wiki/айх) | `entry-8a7f89a5-9650-540b-a13c-b315b362dccb` |
| 35 | ᠰᠠᠭᠤᠷᠢ ᠦᠭᠡᠢ | суурьгүй | 部分相符 | 根基不稳、举止轻率有支持。待不住的具体用法仍需核实。 | [详解·词条](https://mongoltoli.mn/search.php?opt=1&ug_id=80174) · [维词·буурьгүй](https://mn.wiktionary.org/wiki/буурьгүй) | `entry-9fa4117d-cc0b-5d81-a994-06bc055bdec1` |
| 36 | ᠤᠪᠠᠢ ᠦᠭᠡᠢ | увайгүй | 部分相符 | 有疏忽大意义，也常带贬义。原释义中没提防的中性语境要区分。 | [详解·词条](https://mongoltoli.mn/dictionary/index.php/detail/94286) · [维词词头](https://mn.wiktionary.org/wiki/увайгүй) | `entry-383ebb8a-8c27-54dd-a39d-6526e410fc40` |
| 37 | ᠡᠶ᠎ᠡ ᠦᠭᠡᠢ | эегүй | 部分相符 | 不和睦有例证，不够热情需另查。 | [详解·相关用法](https://mongoltoli.mn/search.php?opt=1&ug_id=135686) · [维词·гавгүй](https://mn.wiktionary.org/wiki/гавгүй) | `entry-f1c3436a-47f6-5d72-a0c7-07f65e0c6e14` |
| 38 | ᠠᠭᠠᠯᠢ ᠦᠭᠡᠢ | аальгүй | 部分相符 | 轻浮、举止不稳重与原词义有交集，品行不端范围较宽。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/368) · [维词词头](https://mn.wiktionary.org/wiki/аальгүй) | `entry-abe940c8-0c55-5fba-abee-5493c33403e3` |
| 39 | ᠵᠢᠯᠣᠭᠣ ᠦᠭᠡᠢ | жолоогүй | 主要义项相符 | 固定搭配支持任性放纵，详解另有原例中不停歇的用法。 | [详解·词条](https://www.mongoltoli.mn/dictionary/detail/43639) · [维词·амгай](https://mn.wiktionary.org/wiki/амгай) | `entry-69e5efe0-4286-5223-8793-56939a3c8280` |
| 40 | ᠬᠠᠯᠠ ᠦᠭᠡᠢ | халгүй | 部分相符 | 无害有依据，爱惜衣服的用法另核。 | [详解·词条](https://www.mongoltoli.mn/search.php?opt=1&ug_id=104369) · [维词词头](https://mn.wiktionary.org/wiki/халгүй) | `entry-f5ebf481-8731-583f-b305-d8acb9b8e505` |
| 41 | ᠨᠣᠢᠷ ᠦᠭᠡᠢ | нойргүй | 主要义项相符 | 缺眠、没有入睡和睡不着均有支持。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/62826) · [维词·нойр](https://mn.wiktionary.org/wiki/нойр) | `entry-ca6f5d41-ebe4-5e93-bdbc-63e72f69bd40` |
| 42 | ᠴᠠᠳᠢᠭ ᠦᠭᠡᠢ | цадиггүй | 主要义项相符 | 不自量、举止放肆和不知规矩均可对应。 | [详解·词条](https://mongoltoli.mn/print.php?opt=1&ug_id=122467) · [维词词头](https://mn.wiktionary.org/wiki/цадиггүй) | `entry-5b38bda5-8a78-5aaa-9de7-6a43ed004b16` |
| 43 | ᠶᠠᠰᠤ ᠦᠭᠡᠢ | ясгүй | 部分相符 | 无骨及部分品行引申有例证。无核、无壳等用法仍需分辨。 | [详解·词条](https://mongoltoli.mn/dictionary/detail/139690) · [维词·цэвэр](https://mn.wiktionary.org/wiki/цэвэр) | `entry-8e354519-83c3-5ff2-85f4-5d9a980511f0` |
| 44 | ᠲᠠᠪᠲᠤᠷ ᠦᠭᠡᠢ | тавтиргүй | 主要义项相符 | 不稳重和坐不住均有相应用例。 | [详解·相关用法](https://mongoltoli.mn/dictionary/detail/27710) · [维词词头](https://mn.wiktionary.org/wiki/тавтиргүй) | `entry-9b624979-fa3e-5359-904a-4e477781af6a` |
| 45 | ᠲᠠᠷᠢᠬᠢ ᠦᠭᠡᠢ | тархигүй | 主要义项相符 | 愚笨和顽皮两个义项都有直接释义。 | [维词词头](https://mn.wiktionary.org/wiki/тархигүй) | `entry-900cdf15-c2ba-5157-8630-6429ba1f42a2` |
