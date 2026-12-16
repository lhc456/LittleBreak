<p align="center">
  <img src="app/src/main/res/drawable-nodpi/cat_icon.png" width="80" alt="歇会儿的小猫图标">
</p>

<h1 align="center">歇会儿 · LittleBreak</h1>

<p align="center">看书、刷视频时，隔一会儿提醒自己抬头看看远处。</p>
<p align="center">Android 8.0+ · 离线运行 · Kotlin + Jetpack Compose · <a href="CHANGELOG.md">v0.3.0</a> · <a href="LICENSE">MIT</a></p>

| 亮屏计时 | 应用内提醒 | 切到其他应用后 | 今天不再提醒 |
| :---: | :---: | :---: | :---: |
| ![奶油小猫主题倒计时](docs/running.jpg) | ![带两个按钮的顶部横幅](docs/banner.jpg) | ![Android 桌面上的系统通知](docs/system.jpg) | ![暂停后可随时恢复](docs/today.jpg) |

## 开始使用

1. 点首页的「每 20 分钟 · 抬头看看远处」，设置间隔（1～180 分钟）和提醒内容，例如「喝口水，看看窗外」。
2. 点「开启提醒」，按系统提示允许通知。现在可以切回阅读器或视频应用。
3. 到点后，顶部横幅只提供两个选择。想继续用手机就点「知道了」，想休息一天就点「今天不再提醒」。

| 你的操作 | 下次什么时候提醒 |
| --- | --- |
| 点「知道了」、划掉系统提醒，或等约 6 秒自动收起 | 从收起时开始，重新计满一个间隔 |
| 点「今天不再提醒」 | 今天暂停。次日或更晚首次解锁后，重新计满一个间隔 |
| 点「现在恢复」 | 提前结束今天的暂停，立即开始新一轮计时 |
| 在首页点「关闭全部并退出」 | 停止服务、清除通知并退出。以后需要手动开启 |

**锁屏就暂停。** 比如设为 20 分钟，读了 15 分钟后锁屏，1 分钟后解锁还剩 5 分钟。如果锁屏满 2 分钟，解锁后从 20 分钟重新开始。亮屏且解锁就算用屏，手机放在桌上无人操作也会计时。

「今天」按手机本地日期判断。跨过零点不会唤醒手机，若一直使用到凌晨，需下次锁屏再解锁才会恢复。修改间隔会重新计时，修改文案或主题不会重置倒计时。

## 换个主题

在首页底部切换奶油小猫、薄荷小蛙和莓果手帐。点「自选色」拖动滑块调整主色，右上角可以切换深浅模式。

| 薄荷小蛙 | 莓果手帐 | 自选色 · 夜间 |
| :---: | :---: | :---: |
| ![薄荷绿的小蛙主题](docs/frog.jpg) | ![粉色手帐风格的小兔主题](docs/berry.jpg) | ![夜间模式下调整主题色](docs/night.jpg) |

截图来自 Android 14 模拟器。为方便演示，截图使用 1 分钟设置并加速了计时。仓库源码按实际分钟计时，默认 20 分钟，初次安装时提醒关闭。

## 通知、隐私与后台运行

- **在首页**，提醒从顶部滑入，收起时缓缓上移淡出。系统关闭动画时直接显示和隐藏。
- **在其他应用中**，通过 Android 系统通知提醒，默认短振动、无铃声。横幅展示、折叠和退场由系统决定。若看不到横幅，请检查「休息提醒」通知渠道、横幅开关和勿扰模式。按钮折叠时可下拉展开通知。
- **计时期间**，前台服务保留一条静默的「计时状态」通知，可暂停当天提醒或恢复计时。锁屏和今日暂停期间不安排计时回调。重启手机、强行停止应用或系统未能重建服务后，需要手动开启。
- **本地保存**，偏好设置和暂停日期写入 DataStore。应用无需联网、悬浮窗、无障碍、录屏或应用使用记录权限，不读取正在看的内容。

## 从源码构建

准备 JDK 17 和 Android SDK 34，在 Android Studio 中打开项目根目录，或在已配置 Android SDK 的终端运行以下命令。首次构建需要联网下载依赖。

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Windows 使用 `gradlew.bat`。安装命令需要已连接的设备或模拟器。调试包用于自测，覆盖安装要求包名和签名一致。

计时和跨日规则见 [BreakTimer.kt](app/src/main/java/org/littlebreak/app/BreakTimer.kt) 与 [ReminderCycle.kt](app/src/main/java/org/littlebreak/app/ReminderCycle.kt)。[ReminderService.kt](app/src/main/java/org/littlebreak/app/ReminderService.kt) 处理屏幕事件和通知，[BreakBanner.kt](app/src/main/java/org/littlebreak/app/BreakBanner.kt) 实现两种横幅。[单元测试](app/src/test/java/org/littlebreak/app) 覆盖计时和提醒状态转换。

## 版本与许可

查看[版本记录](CHANGELOG.md)。项目原创代码和配图采用 [MIT 许可](LICENSE)，Gradle Wrapper 和第三方库沿用各自的许可。
