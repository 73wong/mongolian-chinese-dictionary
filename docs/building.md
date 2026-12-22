# 从源码构建 / Building from Source

本文档说明如何恢复离线词典数据、构建轻量版与全量版 APK，以及运行本地验证。

## 环境要求

- **JDK 21**（Gradle 8.14；Android `sourceCompatibility` / `targetCompatibility` 为 Java 17）
- **Android SDK Platform 35**（`compileSdk 35`、`targetSdk 34`、`minSdk 26`）
- **Python 3.9+**（构建离线数据库与校验资源）
- 如需自行从原始 MP3 重编码 `toli-voice-v2.zip`：另需 `FFmpeg`（含 `libopus`）及 `pip install -r tools/requirements-voice.txt`；若使用已发布校验过的 `toli-voice-v2.zip` 则无需编码依赖

## 1. 恢复离线基础数据

Git 仓库仅跟踪增量修订规则，原始基础词库和语音清单需从 [v1.1.0 Release `dictionary-data.zip`](https://github.com/73wong/mongolian-chinese-dictionary/releases/download/v1.1.0/dictionary-data.zip) 恢复（或复用已有本地压缩包）：

```sh
python3 tools/restore_data.py /path/to/dictionary-data.zip
```

脚本会逐项核对 `dictionary.json` 与原始音频文件的 SHA-256。未恢复离线数据前，Gradle 会在 `verifyOfflineData` 阶段直接中止构建。

## 2. 构建轻量版（`lite`）与全量版（`full`）

### 轻量版（无内置音频，约 20 MB）

```sh
chmod +x gradlew
./gradlew --project-cache-dir .gradle/lite-project -Plite :app:assembleDebug
```

输出位于：`app/build/lite/outputs/apk/debug/app-debug.apk`

### 全量版（内置 v2 优化录音，约 258 MB）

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
