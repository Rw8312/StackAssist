# StackAssist 4.0 独立审查

## 发布资格检查（当前 APK）

- APK SHA-256: `0d75b5efaae05a1c6b4cf775cc8ea34b803c1eccbba3f14950e671a22b46ef50`
- 自签证书 SHA-256: `bb5726b078d74e1d8fd08b6853e2aca6146c047c7cdea69ac455b73b52ac23d6`
- 二进制清单：`cn.local.stackassist4`, versionName 4.0.0, versionCode 9, minSdk 30, targetSdk 35；Launcher 是 MainActivity。
- Android SDK Build Tools 35.0.0 的 `apksigner verify --min-sdk-version 23`：v1/v2/v3 均 true；`zipalign -c 4` 通过。另用独立脚本验证签名及 APK 内容摘要，结果一致。较低的签名核验参数只是覆盖全部协议，并非宣称 APK 支持 API 23。
- APK 清单未申请网络或其他普通 uses-permission；无障碍绑定受 Android BIND_ACCESSIBILITY_SERVICE 保护，仍需要设备本人明确授权。源码和 APK 中未发现凭据、私钥、用户或雇主标识、网络地址或游戏截图。无障碍权限的性质意味着误操作风险仍然存在。
- 老版 3.4/3.5 与新版 4.0 的应用 ID、证书均不同。正确做法是新安装 4.0，旧版可留作回退但只启用一个无障碍服务。不存在直接覆盖 3.5 的签名兼容承诺。

## 代码检查

- 截图回调增加运行 epoch 与捕获 sequence，遮挡或停止后旧回调不再触发计划。
- 视觉图案距离缓存，托盘子集匹配与亮牌一对一增广匹配减少重复分配；随机模型之外不能保证识别正确。
- 同帧推演移到独立工作线程；窗口、画面和遮挡的最终检查仍在交互线程，手势坐标不会从下层预测直接产生。
- 推演预算、无效分组及 blocker、空画面、重复目标、持续核对超时和手势恢复均受边界保护。
- Bitmap/像素工作区只在本机内存，回调失效时排队清理，不写出截图文件。
- 已向开发提出 3 个问题，确认修复：空图案比较、旧 Bitmap 释放后分配异常、道具状态变化时核心 NEW_LEVEL/RETRY 错误确认。独立合成 Java 用例模拟最后一张牌后 SHUFFLE 状态变化，4.0 连续两次拒绝（STOP）。

## 实验限制

审查不等于实际 Android 手机的安装授权、微信游戏完整通关、系统音量条/通知真实回调验证或厂商审核。没有使用真实账号、原始截图或用户个人数据。可复核 JVM 和合成视觉测试结果应与真机测试明确区分；不要承诺真实通关率或整局耗时降低。自动操作可能违反游戏规则，仅在授权允许的环境使用。
