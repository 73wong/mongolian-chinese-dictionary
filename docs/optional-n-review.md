# 隐性 n 词形核对

在 macOS 双击项目根目录的 [ReviewOptionalN.command](../ReviewOptionalN.command)，或在项目根目录运行 `python3 tools/optional_n_review.py --open`。保持终端窗口打开，浏览器访问 <http://127.0.0.1:8776/>。关闭服务可按 Ctrl+C。工作台只读取当前 `dictionary.db`，离线详解词典和发音取决于本机已有的数据。

1. 先选“待补写”。按义项核对原形、转写和录音。中列的“直接加 n”仅演示在原形后追加 U+1828 的效果。遇到已有其他写法的条目，可以切换中列查看差异。
2. 使用平时的蒙古文输入法，从空白处打完整个词并提交候选。也可以试“填入原形”，再按 n。已有文本可能处于输入法的组字范围之外，两种操作可能得到不同的字符。要测试手机输入法，可在手机输入后把结果原样粘贴到电脑。
3. 第三列显示输入结果，下面是十六进制 Unicode 码位。核对字形、码位和意思。需要旁证时展开“对照词典与搭配”，查原形、输入词形或西里尔文。西里尔释义用于辨义。
4. “确认”保存输入框里的完整词形。“保留括注”表示继续保留原来的括注表示法。“存疑”留待再核对。未决输入会自动保存为草稿。上方进度只统计确认和保留括注。
5. 核对结论按词条 ID 写入 `data/review/optional-n-decisions.json`。导出 JSON 包含所有分类的记录。后续整理覆盖层时，只取 `state` 为 `accept` 的记录，复查原词头、转写、原带 n 写法和同形异义项。工作台不会自动合并。

## Android 选词交互的英文需求

> On the Android dictionary detail screen, replace long-press-to-copy on the vertical Mongolian headwords with word selection. Long-pressing should select the word directly under my finger and highlight it in place. Show two draggable text selection handles, one at the start and one at the end. Let me drag either handle to adjust the selection in the vertical reading direction. Show the floating text selection toolbar with Copy. Only copy when I tap Copy. Tapping outside should dismiss the selection. Keep a single tap available for viewing examples.
>
> Prefer native Android text selection where it supports the layout. The current VerticalTextView draws on a Canvas. If native handles cannot align with the vertical text, implement equivalent accessible handles and use a floating selection action mode. Hit-test against the shaped word and highlight the selected range without reshaping the selected substring. Respect grapheme and Mongolian shaping boundaries, including FVS and MVS. Copy the exact selected Unicode substring in logical order, without labels, transliteration or the other headword. Verify both forms, scrolling, and light and dark themes.

参考 [Android TextView](https://developer.android.com/reference/android/widget/TextView) 与 [Unicode 第 13 章蒙古文部分](https://www.unicode.org/versions/Unicode16.0.0/core-spec/chapter-13/)。
