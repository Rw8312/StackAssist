# Android 15 模拟测试

以发布构建生成的 classes.jar 和 APK 资源启动 Robolectric。测试用模拟窗口、预构造的牌面和回调，不接触真实微信，不执行真实手机点击。设备上运行的应用没有测试依赖。测试中用到的 Android 内部手势采样方法仅用于检查模拟的触点时刻，没有打入应用。

在项目根目录先执行 python3 build.py，然后执行下列命令。传入的目录需包含 Robolectric 4.14.1 和依赖 JAR、Android 15 的 android-all-15-robolectric-12650502.jar，以及 JUnit 4.13.2。AndroidX 的 monitor 与 espresso-idling-resource 需使用 AAR 内的 classes.jar 并分别重命名，避免覆盖同名文件。测试脚本不联网。

```bash
python3 tests/android/run.py /path/to/jars
```

StartTest 检查桌面入口、速度档、偏好保存、开关、浮窗和手势采样。ServiceTest 针对已连接服务设置一个 1080 × 2220 的测试窗口，依次模拟双指完成、三指部分响应、手势取消、关闭多指、稳妥模式以及离开微信窗口。
