# 许可说明与第三方资源声明 / Notices & Third-Party Resources

本文档区分应用源码与第三方数据/资源的权利归属，不对任何第三方资源作出超出原授权范围的许可声明。

## 1. Android 应用源代码

- 许可证：**[Apache License 2.0](LICENSE)**（`Copyright 2026 73wong`），适用于本仓库原创 Android 应用源代码、构建脚本及工程文档；不包含下方第 2–3 节所列第三方词库语料、真人录音及字体文件。
- 应用界面采用原生 Android Java 编写，无外部第三方 Java/Kotlin 运行时依赖。

## 2. 词库与语音数据（第三方来源）

- **主体词库与真人语音**：主要采集自[栗林均在线《蒙汉词典（增订本）》](http://hkuri.cneas.tohoku.ac.jp/p01/mongol/list?groupId=12)（原纸本由内蒙古大学出版社 1999 年出版），保留原文、转写、释义、页码及来源链接元数据。
- **授权状态**：原站词库文本及真人录音的再发布（Redistribution）许可**尚未获权属方书面确认**；公开来源标注与致谢不替代原始授权，也不将第三方词典或录音声明为项目自有或开源许可。
- **其他校对参考来源**（用于交叉核对西里尔拼写及蒙古国现行用法）：
  - [《蒙古语大详解词典》（Монгол хэлний их тайлбар толь）](https://mongoltoli.mn/) — 蒙古国科学院语言文学研究所
  - [《水晶词典》（Bolor Toli）](https://bolor-toli.com/) — Bolorsoft LLC
  - [维基词典蒙古语词条（Wiktionary）](https://mn.wiktionary.org/)

## 3. 第三方字体

- **Charis SIL（Version 6.101）**：Copyright © 1997–2022 SIL International，随 `app/src/main/assets/fonts/LICENSE` 分发，适用 **SIL Open Font License 1.1**，用于国际音标及拉丁/阿尔泰转写衬线排版。
- **Mongolian Baiti for TH-Fonts（Version 1.00）**：用于传统蒙古文竖排与检索触发词排版（`app/src/main/assets/fonts/MongolianBaiti.ttf`）。该字体文件内嵌名称表仅包含名称与版本标识，未附带明确的开源许可声明；**公开对外分发前，仍需由项目所有者最终核确认其授权范围与再分发条件。**

## 4. 界面图标与输入指南

- 界面线性矢量图标基于开源图标库 **[Lucide](https://github.com/lucide-icons/lucide)**（**ISC License**）几何路径绘制并适配为 Android VectorDrawable。
- 中英文输入指南结构及说明参考[原词典网站输入指南](http://hkuri.cneas.tohoku.ac.jp/guide/p01/)，对应引导图由项目所有者整理制作。
