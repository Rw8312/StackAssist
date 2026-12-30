# Android 15 模拟测试

以发布构建生成的 classes.jar 和 APK 资源启动 Robolectric。测试用模拟窗口、预构造的牌面和回调，不接触真实微信，不执行真实手机点击。设备上运行的应用没有测试依赖。测试中用到的 Android 内部手势采样方法仅用于检查模拟的触点时刻，没有打入应用。

在项目根目录先执行 python3 build.py，然后执行下列命令。传入的目录需包含 Robolectric 4.14.1 和依赖 JAR、Android 15 的 android-all-15-robolectric-12650502.jar，以及 JUnit 4.13.2。AndroidX 的 monitor 与 espresso-idling-resource 需使用 AAR 内的 classes.jar 并分别重命名，避免覆盖同名文件。测试脚本不联网。

```bash
python3 tests/android/run.py /path/to/jars
```

StartTest 检查桌面入口、速度档、偏好保存、开关、浮窗和手势采样。ServiceTest 针对已连接服务设置一个 1080 × 2220 的测试窗口，依次模拟双指完成、三指部分响应、手势取消、关闭多指、稳妥模式以及离开微信窗口。

SingleInputTest 在同一组七张合成亮牌上跑两个三消。每次系统手势只接收第一个触点，按真实服务的定时请求给出模拟牌面。测试记录从第一次发出手势到确认第六张的虚拟时间，不计开局、截屏、图像识别与游戏动画。对照测试可用以下命令，最后一个参数是含 build/classes.jar 和 build/StackAssist.apk 的 3.1 完整构建目录。

```bash
python3 tests/android/run.py /path/to/jars /path/to/StackAssist-3.1
```
