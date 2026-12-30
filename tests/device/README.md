# 安卓触点测试页

本目录只用于开发测试，不会编入助手。设置 SDK 后在项目根目录运行下面的命令。

```bash
python3 tests/device/build_test.py
```

脚本生成 build/local-test/TestSurface.apk、TestAssistant.apk。TestAssistant 的目标包名改成 cn.local.fixture，签名与发布包不同，请用干净的安卓模拟器。先为测试助手开启无障碍，选择极速档与推演连点，点开启自动，再进入测试页。无需微信账号。用模拟器日志过滤 TestSurface，观察每一指抬起时的指针编号、触点数、坐标、页号及累计计数。

- 第一页处理 ACTION_POINTER_UP 和 ACTION_UP，允许同一手势消掉三个同色标记。
- 第二页只处理 ACTION_UP，模拟只接收一指的小程序。推演连点的每次手势都只有一个触点。另选「多指同点」时，预期发生部分响应后改为推演连点。两页共 12 个有效目标，页间间隔 1.35 秒。
- 第三页故意忽略手势，助手应有界复核后停止。选择「逐张点击」时每次都应单独核对。

这套用例供手动验证系统和输入设备。Robolectric 的逻辑回放见 tests/android，二者都不能代替真实微信内的测试。
