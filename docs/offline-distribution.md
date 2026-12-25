# 双版本离线构建与验证

下文构建命令生成本地调试包。维护者可按[签名说明](signing.md)另行生成两个签名轮换的 Release 包。v1.6.0 两个版本均使用 versionCode 23。对外发布前需核实分发授权。

## 安装方式

| 文件 | 内容 | 使用方法 |
| --- | --- | --- |
| `toli-full.apk` | 词库、搜索索引和 v2 优化录音 | 一次安装即可查词、播放 |
| `toli-lite.apk` | 同版词库、字体和指南 | 离线查词，首次打开时后台创建搜索索引 |
| `toli-voice-v2.zip` | 推荐，单声道 Opus 和少量原始 MP3 | 轻量版打开「设置 → 数据管理 → 导入离线语音包」，直接选择 ZIP |
| `toli-voice-v1.zip` | 原始 MP3 语音包 | 也可在「离线语音包已安装」中切换版本 |

两个 APK 使用相同的应用 ID。同签名、符合版本要求时可覆盖安装，收藏和已导入的语音包随应用数据保留（设备上的遗留历史记录文件不会被主动删除）。由全量版切到轻量版后，若未安装独立语音包，需要另行导入才能使用全部录音。清除应用数据或卸载会删除私有语音包。下载到手机的 ZIP 和导入后的私有副本各约 219 MB（v1 各约 832 MB），另需为数据库和播放缓存留空间。导入成功后可自行移走下载副本。

语音包使用独立的文件选择入口。普通词库 ZIP 导入仍有 300 个文件和 64 MiB 解压限制，不能用来恢复数万段录音的完整导出包。轻量版未安装语音包时，仅导出可访问的本地语音。导入词库与导入语音包是两个独立操作。

## 构建

按[源码构建指南](building.md)恢复基础包并配置 JDK 21、Android 35 和 Python 3.9+。项目根目录运行以下命令，已有本地 Gradle 缓存时可以加 `--offline`。

```sh
# 已下载官方 v2 包时指定其路径，使用绝对路径，无需解压
export TOLI_VOICE_V2=/path/to/toli-voice-v2.zip
tools/build_distributions.sh
```

两个 APK、v2 语音包及 `SHA256SUMS` 位于 `release/local-audit/`，重复运行会替换该目录中同名的测试产物。脚本逐项比对全量版与 v2 包的录音路径、字节数、CRC，并检查两种 APK 的基础 JSON 和 SQLite 文件。单独构建时使用以下命令，独立的 Gradle 缓存防止跨版本清理输出。

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew --project-cache-dir .gradle/lite-project -Plite :app:assembleDebug :app:assembleDebugAndroidTest
# 可选，仅限已有完整原始 MP3 的维护者，常规构建跳过
./gradlew :app:buildVoicePack :app:buildVoicePackV2
```

- 默认 APK 路径为 `app/build/outputs/apk/debug/app-debug.apk`。轻量 APK 路径为 `app/build/lite/outputs/apk/debug/app-debug.apk`。
- 轻量构建只需要已恢复的基础词库和 Git 中的源文件。临时资产树排除录音和基础 JSON，在 SQLite 副本上删除四个可再生索引并压实。首次启动先校验副本，再于事务中创建索引，成功后才启用。全量版沿用预建索引。
- 语音包的文件名、排列、日期及存储方式固定。打包逐文件核对内容散列，检查成品库的每个引用。整包大小、文件数和 SHA-256 由 [voice-v1.json](../data/voice-v1.json) 和 [voice-v2.json](../data/voice-v2.json) 分别固定，编译进 APK。换一套录音时需要明确更新语音包版本及校验信息。
- 导入流写入私有临时文件，超过预期字节数立即终止。匹配完整 SHA-256 后才打开 ZIP 检查条目数量，再原子替换。播放时只提取单条录音。导出时直接流式读取，避免为导出再缓存整套录音。

## 语音包 v2

全量版直接内置 v2 录音，轻量版按需导入同一份 ZIP。安装新版 APK 后，原来的 v1 包继续可用。更换时先留出新包所需空间，校验完成后才替换应用私有副本。下载目录中的源 ZIP 和用户导入的录音不受影响。

- 全量构建优先读取环境变量 `TOLI_VOICE_V2` 指定的 ZIP，未设置时使用 `app/build/outputs/voice/toli-voice-v2.zip`。构建脚本校验整包 SHA-256、文件数和词库引用后，在 `app/build/full-assets/` 中展开录音。APK 没有额外内嵌一份 ZIP，首次启动也无需复制整包。源目录中的原始 MP3 保持不变。
- 未指定外部包且缓存为空时，构建脚本会尝试从母版自动编码。仅此方式需要运行 `python3 -m pip install -r tools/requirements-voice.txt` 并准备带 libopus 的 FFmpeg 7.1。跨平台编码结果若与固定摘要不符，请使用官方 v2 包。
- 原始 MP3 的 SHA-256 仍是词库引用。新包优先查找同名的 `.ogg`，保留原音的条目继续用 `.mp3`。Opus 缓存独立于旧版及用户导入目录。词库导出时使用实际音频扩展名。
- 仅对左右声道相同的标准录音转码。10 毫秒一帧，以 −55 dBFS 检测首尾，尽量保留前 120 和后 180 毫秒。过短或裁剪比例过大的片段保留完整时长。采用 24 kHz 单声道输入和 48 kbps 可变码率 Opus，不加降噪或均衡。待复核、格式特殊或转码峰值越界的录音保留原始字节。
- `python3 tools/voice_pilot.py --pilot 240` 可先试压。正式构建默认复用已通过 SHA-256 和文件名校验的 v2 ZIP。单独重编码可运行 `python3 tools/build_voice_v2.py --rebuild`。环境变量 `FFMPEG` 可为 Gradle 任务指定编码器路径，直接运行 Python 则使用 `--ffmpeg`。
- 不同编码器或平台可能产生不同字节。若校验不一致，保留原版本，使用 `--candidate` 生成独立的 `app/build/outputs/voice/candidate-v2.zip`，核对 `verification/voice-study/` 内的候选摘要和逐文件 `v2.csv`。已发布的包应保留原校验值，变更内容另设版本。

## 回归测试

指定独立模拟器序列号，使用对应版本的测试 APK。脚本按 instrumentation 结束码判定成功。默认十组在全量版运行，包括旧 JSON 与成品索引逐字段对照及 7 万条存储压力测试。

```sh
export ANDROID_SERIAL=emulator-5582
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
tools/android_checks.sh

adb install -r app/build/lite/outputs/apk/debug/app-debug.apk
adb install -r app/build/lite/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell mkdir -p /sdcard/Android/data/org.example.mongoldictionary/files
adb push release/local-audit/toli-voice-v1.zip /sdcard/Android/data/org.example.mongoldictionary/files/
adb push release/local-audit/toli-voice-v2.zip /sdcard/Android/data/org.example.mongoldictionary/files/
adb shell cmd uimode night yes
tools/android_checks.sh voiceOnly searchUiOnly navigationOnly
adb shell cmd uimode night no
```

语音测试使用隔离目录，覆盖空包状态、v1 播放、v2 覆盖安装、同尺寸损坏流拒绝、重新创建存储对象后读取、导出和两种格式的播放。测试结束后清除隔离目录。系统文件选择器和不同厂商真机的体验仍需另外验证。
