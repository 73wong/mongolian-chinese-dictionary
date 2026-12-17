# 蒙汉词典 · Mongolian–Chinese Dictionary

面向 Android 的传统蒙古文—汉语离线词典，支持查词、真人录音播放和收藏。适用于 **Android 8.0（API 26）及以上版本**，提供中文和英文界面。

[下载安装](https://github.com/73wong/mongolian-chinese-dictionary/releases) · [问题反馈](https://github.com/73wong/mongolian-chinese-dictionary/issues) · [English](#english)

## 下载与使用

本页介绍 **v1.3.0**，实际可下载的版本和文件请以 [Releases](https://github.com/73wong/mongolian-chinese-dictionary/releases) 为准。

- **轻量版**（19.6 MB）可离线查词。需要读音时下载 `toli-voice-v2.zip`，在「设置 → 数据管理 → 导入离线语音包」中选择该文件，无需解压。
- **全量版**（256.8 MB）内置 v2 优化录音，装好即可离线播放，无需另装语音包。

两个版本共用应用 ID，选择一个安装即可。更新时请直接覆盖安装。卸载会删除设备上的收藏和已导入的数据。词库 ZIP 不含收藏和旧版学习进度。

## 当前开发分支

- [轻量版、全量版与独立语音包](docs/offline-distribution.md) 提供构建、校验和回归命令。界面跟随系统深色模式，复制、语言、转写和词库管理共用底部弹窗。
- [词库审校单](data/review/README.md) 和[录音筛查报告](data/review/audio.md) 保存在构建目录之外，候选覆盖层等待人工审校。[听审记录](data/review/listening.md) 列出优先复听项。

## 主要功能

- **多文字查词**：传统蒙古文竖排、罗马字母转写、国际音标、西里尔蒙古文与汉语释义；字段按来源数据提供。
- **搜索与筛选**：支持全部字段搜索，以及前段、完全、后段和部分匹配；全文范围使用部分匹配。转写可开启模糊查询。
- **离线语音**：有录音的词条可直接播放，播放按钮位于蒙古文旁边。
- **收藏与最近查词**可从首页快速查看。
- **词库导入与导出**：导入前可预览变更，导出包含词条和可用的本地语音。竖排蒙古文可长按选词、拖动手柄调整范围，再通过系统菜单复制原文。
- **双语支持**：中文、英文界面及对应的输入指南。
- **词条纠错**：在 App 中填写并预览反馈，再前往 GitHub Issues 提交；支持本地草稿。

转写模糊查询仅合并 `o/u`、`O/U`、`t/d`、`k/g`，不合并 `a/e`。它与系统输入法的键位布局是不同概念。

## 1.3.0 更新内容

- 提供轻量版、全量版和独立语音包。v2 语音包从 832.0 MB 缩至 218.7 MB，仍支持全部 25,910 条带录音词条。
- 带西里尔蒙古文的词条从 26,679 条增至 50,985 条，覆盖率达到 96.37%。部分词头可对照查看隐性 n 的两种词形。
- 本版校订了 156 条西里尔拼写和 587 条释义，其中 363 条释义含有〈蒙古国〉标注。
- 界面跟随系统深色模式。长按竖排蒙古文可拖动选区并复制，词库导入与导出菜单仅保留两项操作。

版本码为 `20`，轻量版为 `1.3.0-lite`，全量版为 `1.3.0-offline`。详见 [v1.3.0 更新说明](docs/releases/v1.3.0.md)。

## 词库与语音

| 项目 | 数量 / 说明 |
| --- | --- |
| 当前源码应用修正与合并规则后的词条 | 52,904 条（含 25,910 条带语音、50,985 条带西里尔） |
| 原始数据包中的词条 | 53,412 条 |
| 原始数据清单中带离线语音的词条 | 25,911 条 |
| 原始数据清单中的音频文件 | 25,903 个，部分词条共用录音 |

原始数据包与当前词条数可能不同，因为构建时会应用补充、纠错和重复项合并规则。[数据清单](data/manifest.json) 描述的是原始数据包，不是每次源码修订后的统计。

并非所有词条都有音标、西里尔蒙古文或语音。对于 350 条带来源链接但缺失录音的词条，2026-10-13 的核查记录显示，对应的 700 个 MP3/WAV 地址返回 HTTP 404。该结果仅表示当时链接不可用，不能据此认定录音从未上传。

缺失录音未用相近词录音或 AI 合成语音替代，详情见[缺失语音清单](data/missing-audio.csv)。

## 从源码构建

需要 JDK 21、Android SDK Platform 35、Python 3.9+。首次 Gradle 构建需要联网下载依赖。以下命令适用于 macOS / Linux。

### 1. 恢复离线数据

下载 [dictionary-data.zip（v1.1.0）](https://github.com/73wong/mongolian-chinese-dictionary/releases/download/v1.1.0/dictionary-data.zip)。当前源码继续复用此原始数据包，修正规则随源码维护。

在项目根目录执行：

```sh
python3 tools/restore_data.py /path/to/dictionary-data.zip
```

将路径替换为下载文件的实际位置。恢复脚本会核对数据包、词库和音频文件的 SHA-256。

### 2. 构建安装包

全量版需要经过校验的 v2 语音包。可先下载 `toli-voice-v2.zip` 并设置 `export TOLI_VOICE_V2=/path/to/toli-voice-v2.zip`，无需解压。已有构建缓存可直接复用。没有预制包时，见[本地编码步骤](docs/offline-distribution.md#语音包-v2)。只构建轻量版可运行 `./gradlew -Plite assembleDebug`。

在 Android Studio 中配置 SDK / JDK，或在终端中配置 `ANDROID_HOME`，然后执行：

```sh
chmod +x gradlew
./gradlew assembleDebug
```

输出文件：

```text
app/build/outputs/apk/debug/app-debug.apk
```

构建会自动运行 `tools/build_dictionary_db.py`，应用词条修正并生成 SQLite 数据库和校验文件。生成的数据库无需手动提交到 GitHub。未恢复离线数据时无法完成构建。

首次打开 App 时需要将数据库复制到应用私有存储；后续启动复用数据库。索引会增加安装体积和存储占用，技术细节见[运行时数据库说明](docs/runtime-database.md)。

### 发布附件

| 文件 | 用途 |
| --- | --- |
| `toli-lite.apk` | 轻量版，按需安装语音包 |
| `toli-full.apk` | 全量版，内置 v2 优化录音 |
| `toli-voice-v2.zip` | 轻量版可选的离线语音包 |
| `dictionary-data.zip` | 开发者恢复构建数据，可由多个版本复用 |
| `release-manifest.json` | 发布信息清单（如该版本提供） |
| `SHA256SUMS` | 下载文件校验值（如该版本提供） |

## 开发验证

Python 工具测试：

```sh
python3 -m unittest discover -s tools -p 'test_*.py'
```

启动模拟器或连接测试设备后，构建并安装测试 APK：

```sh
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
```

运行索引一致性检查：

```sh
adb shell am instrument -w -e indexedOnly true org.example.mongoldictionary.test/org.example.mongoldictionary.RenderingChecks
```

该检查覆盖编译词库与旧加载器的逐字段一致性、搜索结果、学习词条映射，以及导入后的索引更新。将 `indexedOnly` 替换为 `searchUiOnly`、`navigationOnly` 或 `studyOnly`，可分别运行搜索界面、导航和学习回归检查。

建议使用独立模拟器或测试设备。可用 `tools/android_checks.sh` 分组运行全量版回归，切换数据版本时需核对预期词条数。模拟器调试性能不能替代真机发布版测量。

## 反馈与维护

发现词条、字形、音标、语音或功能问题时，可以使用 App 内的词条反馈，或直接提交 [GitHub Issue](https://github.com/73wong/mongolian-chinese-dictionary/issues)。提交 Issue 需要 GitHub 账号和网络连接。

请尽量提供词条转写、错误内容、建议更正、应用版本；显示或操作问题可附截图与复现步骤。

- [旧版学习功能说明](docs/study-guide.md)
- [词库导入格式](docs/import-guide.md) · [CSV 模板](examples/new-entries-template.csv)
- [爬虫维护说明](docs/crawler-guide.md)
- [运行时数据库](docs/runtime-database.md)
- [原始数据清单](data/manifest.json) · [缺失语音](data/missing-audio.csv)
- [第三方来源与许可](THIRD_PARTY_NOTICES.md)

## 数据来源与致谢

词条、释义及已有语音主要采集自[原词典网站](http://hkuri.cneas.tohoku.ac.jp/p01/mongol/list?groupId=12)，域名为 `hkuri.cneas.tohoku.ac.jp`。

感谢原词典编纂者、资料提供者、语音录制者，以及网站开发和维护人员。本项目负责数据整理与 Android 应用开发，原始词典内容并非本项目原创。

本应用为独立项目，并非来源网站的官方应用，不代表原作者或相关机构的认可或背书。

## 许可与签名

应用源码的整体许可证尚未指定。词条、释义、语音、字体和指南图片等第三方资料的权利归各自权利人所有；公开下载、来源标注与致谢不等于再分发授权。完整词库与语音的再分发授权尚未确认，相关说明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

v1.2.0 使用调试签名。后续维护者构建支持签名轮换，Android 13 及以上使用专用发布证书，更早的系统沿用旧证书。详见[证书指纹、签名与备份说明](docs/signing.md)。自行编译请使用自己的密钥，切勿向仓库提交私钥或密码。

## English

**Mongolian–Chinese Dictionary** is an offline dictionary for Android 8.0 or later, with Chinese and English interfaces.

### Download

See [Releases](https://github.com/73wong/mongolian-chinese-dictionary/releases) for available downloads. The [v1.3.0 release notes](docs/releases/v1.3.0.md) cover both editions. Choose `toli-full.apk` for built-in v2 recordings or `toli-lite.apk` for offline lookup with optional audio. In the lite edition, open Settings and import `toli-voice-v2.zip` directly.

### Features and data

- Swiss Monochrome UI with pure vector **ᠲᠣᠯᠢ** adaptive launcher icon (`Toli`), vertical traditional Mongolian, unified Altaic / ASCII Roman transliteration, IPA, Cyrillic Mongolian, and in-place cross-reference definitions.
- Search filters, fuzzy transliteration search, offline audio playback, favorites, recent lookups, and background SQLite indexing.
- Dictionary import/export, draggable text selection in vertical Mongolian, bilingual input guides, and entry feedback through GitHub Issues.
- The current compiled dictionary has **52,904 entries** after audited corrections, supplemental entries, and optional-n duplicate merging (25,910 with offline audio; 50,985 with Cyrillic Mongolian, or 96.37%). The original archive contains 53,412 entries, with audio references for 25,911 entries across 25,903 audio files.

Missing recordings have not been replaced with similar-word recordings or synthetic speech. Favorites and older study records stay on the device and are excluded from dictionary exports.

### Build

Requirements: JDK 21, Android SDK Platform 35 and Python 3.9+. Download the [original data archive](https://github.com/73wong/mongolian-chinese-dictionary/releases/download/v1.1.0/dictionary-data.zip), then run from the repository root. For a full build, set `TOLI_VOICE_V2` to the path of the verified `toli-voice-v2.zip` before running Gradle, or follow the [local encoding guide](docs/offline-distribution.md). Use `./gradlew -Plite assembleDebug` to build without audio.

```sh
python3 tools/restore_data.py /path/to/dictionary-data.zip
chmod +x gradlew
./gradlew assembleDebug
```

Gradle generates the indexed runtime database automatically. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. See [runtime database documentation](docs/runtime-database.md) for architecture and validation details.

### Acknowledgements and rights

The content was primarily collected from the [source dictionary website](http://hkuri.cneas.tohoku.ac.jp/p01/mongol/list?groupId=12). We thank the dictionary compilers, material and audio contributors, and website developers and maintainers.

This is an independent project, not an official app of the source website. Third-party rights remain with their holders. The project-wide source license has not been specified, and authorization to redistribute the complete dictionary and audio has not yet been confirmed. See [third-party notices](THIRD_PARTY_NOTICES.md).

Report corrections and app problems through [GitHub Issues](https://github.com/73wong/mongolian-chinese-dictionary/issues).
