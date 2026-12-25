# 从源码构建 / Building from Source

本文档说明如何恢复离线词典数据、构建轻量版与全量版 APK，以及运行本地验证。

## 环境要求

- **JDK 21**（Gradle 8.14；Android `sourceCompatibility` / `targetCompatibility` 为 Java 17）
- **Android SDK Platform 35**（`compileSdk 35`、`targetSdk 34`、`minSdk 26`）
- **Python 3.9+**（构建离线数据库与校验资源）
- 如需自行从原始 MP3 重编码 `toli-voice-v2.zip`：另需 `FFmpeg`（含 `libopus`）及 `pip install -r tools/requirements-voice.txt`；若使用已发布校验过的 `toli-voice-v2.zip` 则无需编码依赖

## 1. 恢复离线基础数据

在新的源码目录中，下载 [toli-base-v1.6.0.zip](https://github.com/73wong/mongolian-chinese-dictionary/releases/download/v1.6.0/toli-base-v1.6.0.zip)（5.16 MB）。轻量版只需要这个数据包。全量版还需要 [toli-voice-v2.zip](https://github.com/73wong/mongolian-chinese-dictionary/releases/download/v1.6.0/toli-voice-v2.zip)（218.7 MB）。两个文件都放在源码目录外。

**main 分支**

```sh
python3 tools/restore_data.py /path/to/toli-base-v1.6.0.zip
```

恢复脚本核对 [清单](../data/manifest.json) 中的 ZIP、JSON 摘要和记录数。重复执行不会覆盖不同的本地词库，也不会改动录音。旧版 `dictionary-data.zip` 缺少 300 条基础记录，请勿混用。

**固定标签 v1.6.0**

标签中的旧脚本只接受早期整包。请在全新检出的标签目录里改用以下命令，校验成功后解压。后面的 Gradle 命令相同。

```sh
base=/path/to/toli-base-v1.6.0.zip
printf '%s  %s\n' 'f21abfe0f4092a98deaf17cdea588480cd48d746cb85ddd8a1791ad97f5ccf21' "$base" | shasum -a 256 -c - &&
  unzip -n "$base" dictionary.json -d app/src/main/assets
```

**数据维护**

基础包将 53,712 条源记录和 295 条补充记录合并，纳入词头、音标和西里尔文校订。54,007 条中间记录保留参见链所需的节点。解析参见和释义后合并别名，成品为 52,937 条。原始 ID 和收藏迁移规则保留。

维护者要重新校订已并入快照的字段时，在干净的 main 工作区运行 `python3 tools/restore_data.py /path/to/toli-full.apk`，使用 [v1.6.0 原版全量 APK](https://github.com/73wong/mongolian-chinese-dictionary/releases/download/v1.6.0/toli-full.apk) 中按摘要锁定的源记录。此路径只读取词库。修改已合并的覆盖文件后，旧快照会拒绝构建，以免悄悄漏掉修订。可用 `python3 tools/build_dictionary_db.py --export-base release/new-base.zip` 生成下一份候选包，更新清单并对比两条构建路径的成品库后再发布。

## 2. 构建轻量版（`lite`）与全量版（`full`）

### 轻量版（无内置音频，约 20 MB）

```sh
chmod +x gradlew
./gradlew --project-cache-dir .gradle/lite-project -Plite :app:assembleDebug
```

输出位于：`app/build/lite/outputs/apk/debug/app-debug.apk`

### 全量版（内置 v2 优化录音，约 261 MB）

建议直接复用已校验通过的 `toli-voice-v2.zip`，无需解压：

```sh
export TOLI_VOICE_V2=/path/to/toli-voice-v2.zip
./gradlew :app:assembleDebug
```

输出位于：`app/build/outputs/apk/debug/app-debug.apk`

Gradle 会自动调用 `tools/build_dictionary_db.py` 将基础词库与 `app/src/main/assets/` 中的增量覆盖层编译为 `dictionary.db` 与 `dictionary-db-version.txt`（详见[运行时数据库说明](runtime-database.md)）。有关 `toli-voice-v2.zip` 的编码规范与签名发版，请参阅：
- [双版本离线构建与语音包说明](offline-distribution.md)
- [签名与证书轮换说明](signing.md)

## 3. 本地校验与测试

Python 资源规范与数据库测试：

```sh
python3 -B tools/check_asset_limits.py --all --verify-java
python3 -B tools/preflight_repo.py
python3 -B -m unittest discover -s tools -p 'test_*.py'
```

Android 模拟器回归测试（请连接独立测试模拟器并设置 `ANDROID_SERIAL`）：

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
ANDROID_SERIAL=emulator-5554 bash tools/android_checks.sh
```
