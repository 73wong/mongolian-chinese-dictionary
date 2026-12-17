# Android 发布签名

v1.2.0 的 APK 由 Android Debug 证书签名。后续本地 Release 构建使用 [Android 签名轮换](https://developer.android.com/tools/apksigner)，在一个 APK 中按系统版本选择证书，方便原用户直接更新。全量版与轻量版使用相同的应用 ID 和签名方案。

| 适用范围 | 证书 | 证书 SHA-256 指纹 |
| --- | --- | --- |
| v1.2.0 和轮换后 Android 8.0–12L | Android Debug | `9e6d94a013d323e9a30df9a282bc38c173de98b3ca38a489f6715c743ef912bf` |
| 轮换后 Android 13 及以上 | Toli Android Release | `d32d03244a4cc2f6f48647c0dd2e06c4719a501e6c3a33b58dafe103959b4a0e` |

签名轮换通过旧密钥授权新证书继承应用数据。旧系统仍依赖旧私钥，应同时保护两把密钥。Android 13 及以上安装新签名后，旧签名没有回滚权限，不能指望用原调试包覆盖回退。建议在独立模拟器调试，更新前备份个人记录。

## 维护者本地构建

准备 JDK 21、Android SDK Build Tools 36.0.0、Python 3.9+ 和已恢复的全量数据。按[全量版构建说明](offline-distribution.md#语音包-v2)准备 v2 包，在已配置密钥的 Mac 上从项目根目录运行以下命令。依赖已缓存时可加 `--offline`。

```sh
python3 tools/build_signed_release.py
```

脚本构建两个非调试 Release APK，从 macOS 钥匙串读取密码并经标准输入交给 apksigner。签名后，脚本核对两套证书指纹、v2 包的 SHA-256 和词库引用，逐个比对全量 APK 与独立语音包中的录音，并检查轻量版不含录音。混入旧版 MP3 库、重复内嵌语音包或缺少录音都会中止构建。

全部检查通过后，脚本在 `release/signed-local/` 下生成四个发布附件，分别为 `toli-full.apk`、`toli-lite.apk`、`toli-voice-v2.zip` 和覆盖前三个文件的 `SHA256SUMS`。脚本不会改版本或上传文件，缺少预制包时全量构建将调用本地编码工具。正式发新版前同步更新两个版本的 versionName，使用高于上次发布的 versionCode，核实分发授权并测试覆盖升级。

独立核验可使用以下命令。SHA256SUMS 校验文件内容，apksigner 输出用于比对上表中的证书指纹。

```sh
cd release/signed-local
shasum -a 256 -c SHA256SUMS
for apk in toli-full.apk toli-lite.apk; do
  "${ANDROID_HOME:-$HOME/Library/Android/sdk}/build-tools/36.0.0/apksigner" verify --print-certs "$apk"
done
```

## 备份和换机

- 维护者密钥目录为 `~/.android/toli-signing/`。保留 `release.p12`（别名 `toli`）、`legacy.p12`（别名 `legacy`）和 `lineage.bin`（轮换证明）。两个密钥库使用同一个随机密码。脚本不依赖 SDK 的默认调试密钥文件。
- 在「钥匙串访问」中找到 `Toli-Android-Release`，服务为 `org.example.mongoldictionary.release`，账户为 `toli-signing`。把密码单独存入可信密码管理器，并把三个文件复制到另一台设备或离线加密存储。仅在同一台电脑保存副本无法防范整机丢失。
- 换机时恢复上述目录和三个文件，目录权限设为 700，文件权限设为 600。在登录钥匙串恢复同一服务、账户和密码。重建后对照上表验证两个指纹。遇到不符先检查备份，不要重新生成密钥替换。
- 仓库只需记录公开指纹。私钥、密码和备份均不应提交、随发布附件上传或粘贴到问题报告中。第三方构建请使用自己的签名。
