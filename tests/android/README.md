# Android 15 模拟测试

在项目根目录先用 python3 build.py 生成 build/classes.jar 和 build/StackAssist.apk，再运行下面的命令。使用 JDK 21、Robolectric 4.14.1 及其依赖、Android 15 的 android-all-15-robolectric-12650502.jar 和 JUnit 4.13.2。AndroidX 的 monitor 与 espresso-idling-resource 需提取 AAR 中的 classes.jar 并分别重命名，避免覆盖。测试脚本不联网。

```bash
STACK_RESUME_SCREEN=/absolute/path/to/44396.png python3 tests/android/run.py /path/to/jars
```

模拟测试覆盖主界面、单一自动模式、旧设置、浮窗、窗口切换、触点时刻、回调异常、部分接收和自动调整节奏。模拟窗口和牌局不接触真实微信。测试依赖、模拟画面及内部采样方法均不打入正式应用。

未提供 STACK_RESUME_SCREEN 时会跳过两项原图回放。道具测试覆盖八个起始状态、十九种新增已用图标的组合、洗牌打断旧计划、道具重置及中断后恢复。指向用过移出道具的中局 PNG 时，将通过安卓原生图像解码、缩放、图案识别、服务状态与手势坐标检查。中断用例还覆盖窗口状态、音量条、通知、过期回调、手动停止、锁屏、跨窗口拒绝及长时间遮挡。

若要对照 3.4，先单独编译 3.4 再指定包含其 build/classes.jar 和 build/StackAssist.apk 的工程目录。模拟用时从第一次手势到确认第六张为止，未包含手机截屏、图片识别和游戏动画，详细结果见 tests/RESULTS.md。

```bash
python3 tests/android/run.py /path/to/jars /path/to/built/v34/StackAssist
```
