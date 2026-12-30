# 安卓触点测试页

本目录仅供开发验证系统和输入设备，未编入正式助手。设置 SDK 后在项目根目录运行下列命令。

```bash
python3 tests/device/build_test.py
```

生成 build/local-test/TestSurface.apk 和 TestAssistant.apk。测试助手的目标包为 cn.local.fixture，自身应用 ID 为 cn.local.stackassist4fixture，使用独立签名和测试标签，避免替换正式助手。请在干净的安卓模拟器中安装两个测试包。为测试助手开启无障碍，开启自动后进入测试页。用模拟器日志过滤 TestSurface，观察触点、坐标、页号和累计计数。

- 第一页处理所有抬起事件，包括 ACTION_POINTER_UP 和 ACTION_UP。
- 第二页只处理 ACTION_UP，模拟每次手势只接收一个触点的环境。4.0 使用连续的独立点击，无需选择速度或出牌方式。
- 第三页忽略手势，助手在多次无法确认后应停止。

本次已构建测试包，未在设备上运行这些测试页。自动模拟测试的结果见 tests/RESULTS.md。
