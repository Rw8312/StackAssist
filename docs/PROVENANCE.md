# StackAssist 历史发布溯源

从已有版本的原始归档恢复。下列摘要为原始交付物的 SHA-256 与 APK 公共证书 SHA-256；没有重新编译或伪造旧版本。

| 版本 | 包名 | versionCode | 签名系列 | 文件数 | 简述 |
|---|---|---:|---|---:|---|
| 1.0 | `cn.local.stackassist` | 1 | `f7b1d4cb2a3a4570abdf1df744924089bb64110831fcf558f63d9e9d0720193e` | 18 | 初版：本机截图识别、七格槽、单步/连续点击、窗口安全检查。 |
| 2.0 | `cn.local.stackassist2` | 2 | `ba28f2f9d8aece611fdaa21baa497da2e383b1b61ba85ad2ba9c97c41a844d2d` | 23 | 自动模式、暗牌/下层预测、逐张点击与复核。 |
| 3.0 | `cn.local.stackassist3` | 3 | `df62108272d4f4da6383c480631641c63cec09b5e19e4c4d4ea0df87ba626660` | 33 | 三档节奏、提速以及模拟历史测试工具。 |
| 3.1 | `cn.local.stackassist3` | 4 | `df62108272d4f4da6383c480631641c63cec09b5e19e4c4d4ea0df87ba626660` | 43 | 双/三指同点、色彩校准、兼容单指回退。 |
| 3.2 | `cn.local.stackassist3` | 5 | `df62108272d4f4da6383c480631641c63cec09b5e19e4c4d4ea0df87ba626660` | 46 | 两组推演、六张上限的顺序连点、单指及多指选项。 |
| 3.3 | `cn.local.stackassist3` | 6 | `df62108272d4f4da6383c480631641c63cec09b5e19e4c4d4ea0df87ba626660` | 51 | 唯一自动模式，最多十二组深度推演、六张连点和配对回归。 |
| 3.4 | `cn.local.stackassist34` | 7 | `55a490c0936543b19a4287fbb591e027b3438d850ea74a4026e37e776003d36a` | 53 | 系统浮层暂停恢复、已使用道具识别、独立包名签名。 |
| 3.5 | `cn.local.stackassist34` | 8 | `55a490c0936543b19a4287fbb591e027b3438d850ea74a4026e37e776003d36a` | 55 | 三种道具八种组合、自动废弃旧推演、签名自查。 |

## 可复核证据

每版源 ZIP 的相对路径和字节保持不变（去掉共同的外层目录 StackAssist）。无密钥、密码文件或用户截图；没有发现需要删除的文件。源码没有声明网络权限。APK v1/v2/v3 签名经独立脚本按原始字节校验，SHA256SUMS.txt 全部匹配。另外 Android SDK Build Tools 35.0.0 的 `apksigner verify --min-sdk-version 23` 也对全部八个 APK 验证 v1/v2/v3 成功；每个 APK 的 `zipalign -c 4` 通过。这里降低签名验证的 API 范围是为覆盖三种签名协议，不代表应用可以在 Android 6 上运行。证书为本地自签，不代表应用商店认证。

在包名和证书均相同的前提下，3.0→3.3 和 3.4→3.5 的版本代码递增，原则上允许覆盖；不同系列不可覆盖，实际设备安装仍须验证。

## 原始文件哈希

- v1.0 源 ZIP: `29ce41acc75c7ec0c542db66bf24adc72eae80e4ec744a5b495779da2b8cfa75`
  APK: `2536491a7e032eb2019dacc2efe3ee7c9e5f04092f81821696f1bd482d29a566`
- v2.0 源 ZIP: `e5b677805b22ad2f09955074e14892e87889f306f699705ec1bcbb2d2a5f6a43`
  APK: `841054101492b5736bc27fb1937a16201555bac0f2d76c36a772628d94045b01`
- v3.0 源 ZIP: `694e368e66cf3333ce23c9e8f6fefded153b92be6ab3631e7f871594f3a45c7d`
  APK: `84c636348152c7f02025805e3d4e5af9672598f6cd49a7d9b1975ab0980c638f`
- v3.1 源 ZIP: `2cca2b2c748341b4632b39f3a1e0c58a572d0f6c4ea992afc05a8865557d8d5b`
  APK: `b510029df0976e4c28cb8abff354d366c43ba967948c1d2fd991e5e9eb3b12f8`
- v3.2 源 ZIP: `25a27dbcc6153293947d0eb5f7fa44b698004218e9b590e8a1d25e3282b90041`
  APK: `54221c998a456ffd2a40ed20fdcb3a2e9754473fb92e460b7c09b6b47b03a144`
- v3.3 源 ZIP: `c75656223c9e524280556818ef8ff1cc7e82cd34404cc2f5d5375d332b537722`
  APK: `02608a0c3f75efef58f0bcf6fa2b797493cb180ee3e25ec690b39b016d812dd7`
- v3.4 源 ZIP: `575182111526e3c20498939bc2dc42d514cada94af93120d3849f0305c87e5c3`
  APK: `2ad8c1c0cca5b412f0196fdf536c57d184d2b80e59c8484eeb49aaa8b4e447a6`
- v3.5 源 ZIP: `19a3a7723c585632a1e7090b04d12444a408e0c7579a1c2f7a8cb97f4609f4e1`
  APK: `8e50092c0172644d75bf06d61a2860b73d4c8e92837c28f9735a16ab952c4873`

## 公开边界

历史源码没有附带第三方游戏截图，只有测试文档中引用的未随包提供的本地文件名和公开网页。测试日志中的既有结果保留为历史报告，不能推定实际新版设备表现。源码仅使用 Android SDK/JDK/Python，未打包第三方运行依赖。游戏名称仅用于说明兼容性，不暗示官方合作；自动操作可能违反游戏规则，请仅在授权允许环境使用。公开仓库不得上传真正签名私钥、个人截图或账户资料。
