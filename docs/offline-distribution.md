# 双版本离线构建与验证

本分支提供本地调试包。没有更改 v1.2.0 的发布附件或 versionCode。对外发布前需单独准备版本号、签名和分发授权。

## 安装方式

| 文件 | 内容 | 使用方法 |
| --- | --- | --- |
| `toli-full.apk` | 词库、搜索索引和录音 | 一次安装即可查词、播放 |
| `toli-lite.apk` | 同版词库、字体和指南 | 离线查词，首次打开时后台创建搜索索引 |
| `toli-voice-v1.zip` | 原始 MP3 语音包 | 轻量版打开「设置 → 数据管理 → 导入离线语音包」，直接选择 ZIP |

两个 APK 使用相同的应用 ID。同签名、符合版本要求时可覆盖安装，收藏、学习记录和已导入的语音包随应用数据保留。由全量版切到轻量版后，原 APK 中尚未缓存的录音需另装语音包。清除应用数据或卸载会删除私有语音包。下载到手机的 ZIP 和导入后的私有副本各约 832 MB，另需为数据库和播放缓存留空间。导入成功后可自行移走下载副本。

语音包使用独立的文件选择入口。普通词库 ZIP 导入仍有 300 个文件和 64 MiB 解压限制，不能用来恢复数万段录音的完整导出包。轻量版未安装语音包时，仅导出可访问的本地语音。导入词库与导入语音包是两个独立操作。

## 构建

恢复 README 中的原始数据并配置 JDK 21、Android 35 和 Python 3.9+。项目根目录运行以下命令，已有本地 Gradle 缓存时可以加 `--offline`。

```sh
tools/build_distributions.sh
```

三个产物及 `SHA256SUMS` 位于 `release/local-audit/`，重复运行会替换该目录中同名的测试产物。脚本检查两种 APK 内的录音数量、原始 JSON 取舍和 SQLite 文件。单独构建时使用以下命令，独立的 Gradle 缓存防止跨版本清理输出。

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew --project-cache-dir .gradle/lite-project -Plite :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :app:buildVoicePack
```

- 默认 APK 路径为 `app/build/outputs/apk/debug/app-debug.apk`。轻量 APK 路径为 `app/build/lite/outputs/apk/debug/app-debug.apk`。
- 轻量构建只需要已恢复的原始词库和 Git 中的源文件。临时资产树排除录音和原始 JSON，在 SQLite 副本上删除四个可再生索引并压实。首次启动先校验副本，再于事务中创建索引，成功后才启用。全量版沿用预建索引。
- 语音包的文件名、排列、日期及存储方式固定。打包逐文件核对内容散列，检查成品库的每个引用。整包大小、文件数和 SHA-256 由 [voice-v1.json](../data/voice-v1.json) 固定，编译进 APK。换一套录音时需要明确更新语音包版本及校验信息。
- 导入流写入私有临时文件，超过预期字节数立即终止。匹配完整 SHA-256 后才打开 ZIP 检查条目数量，再原子替换。播放时只提取单条录音。导出时直接流式读取，避免为导出再缓存整套录音。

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
adb shell cmd uimode night yes
tools/android_checks.sh voiceOnly searchUiOnly navigationOnly
adb shell cmd uimode night no
```

语音测试使用隔离目录，覆盖空包状态、真实语音包安装、损坏流拒绝、重新创建存储对象后读取、导出和解码。测试结束后清除隔离目录。系统文件选择器和不同厂商真机的体验仍需另外验证。
