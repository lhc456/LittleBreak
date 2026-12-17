# 歇会儿 · LittleBreak 开发约定

本文件适用于整个仓库。默认用简体中文沟通，界面文案保持简短、温和，明确说明操作结果。

## 项目与入口

- 项目是离线 Android 应用，使用 Kotlin、Jetpack Compose 和 Material 3。构建环境见 [README.md](README.md)，SDK 和依赖版本以 [app/build.gradle](app/build.gradle) 为准。
- [应用源码](app/src/main/java/org/littlebreak/app/) 中，`MainActivity.kt` 负责页面切换和生命周期，`Home.kt`、`TimerPage.kt`、`HabitPage.kt` 分别对应「用屏提醒」「计时器」「习惯」。
- 动手前检查 `git status --short`，保留已有改动。若根目录存在 `.codegraph/`，先用 `codegraph_explore` 或 `codegraph explore` 定位代码。没有索引时使用常规工具，不自行建索引。

## 按任务定位代码

当前只有 `:app` 模块，包名为 `org.littlebreak.app`。从对应的规则类和测试入手，再检查界面、持久化与系统回调是否需要同步调整。

| 修改范围 | 规则与状态 | Android 集成与界面 | 优先运行的测试类 |
| --- | --- | --- | --- |
| 用屏提醒 | `BreakTimer.kt`、`ReminderCycle.kt` | `ReminderService.kt`、`MainActivity.kt`、`Home.kt`、`BreakBanner.kt` | `BreakTimerTest`、`ReminderCycleTest` |
| 番茄钟、正计时、倒计时 | `Timer.kt` | `TimerStore.kt`、`TimerPage.kt`、`TimerEditor.kt` | `TimerTest` |
| 打卡、周目标、习惯提醒 | `Habit.kt` | `HabitStore.kt`、`HabitPage.kt`、`HabitEditor.kt` | `HabitTest` |
| 偏好、主题、通用弹框 | `Preferences.kt` 中的 `Options` 和 `HomeModel` | `Style.kt`、`ThemedDialog.kt`、`BottomTabs.kt` | 在受影响页面实测保存、重建与返回 |

## Kotlin 与 Compose

- 让规则类接收时间和业务输入，返回可验证的状态。将系统时钟、通知、闹钟和存储操作留在 Service 或 Store 中。修复边界问题时，用可控时间写回归测试，避免在单元测试中真实等待。
- 界面从状态绘制，通过回调上报操作。业务状态由现有 Model、Store 或 Service 管理。需要跨旋转保留的表单草稿、筛选项等小型界面状态可用 `rememberSaveable`。
- 不在 Composable 函数体内直接写入存储、注册监听或发送通知。界面协程用 `LaunchedEffect` 并选择能代表任务身份的键。监听器用 `DisposableEffect` 配对注销。重组、旋转和切换标签后检查是否重复触发。
- 协程与回调跟随所属组件的生命周期。停止服务或取消任务时清理相关回调与监听。避免在主线程执行阻塞 I/O，长期持有的对象不保存 Activity 或 View 引用。
- 沿用现有 Kotlin 风格与 Gradle Wrapper。新增 API 对照 `minSdk` 和实际依赖版本，必要时提供低版本分支。依赖升级与功能修改尽量分开，避免无关重构。

## UI / UX 必用技能

设计、新增、修改或评审界面时，先读取 **`ui-ux-pro-max`** 的 `SKILL.md` 并按其流程执行。范围包括布局、弹框、通知、统计图表、配色、文字、动效、交互和无障碍。纯逻辑改动且不影响用户体验时可跳过。

1. 先明确用户要完成的操作、当前困难及验收场景。对照现有组件和 [界面截图](docs/)，部分截图来自旧版，以当前需求和实际界面为准。
2. 新页面或整体改版先用 `--design-system`。局部问题按目标查询对应领域。文字换行、控件溢出和无障碍问题先查 `--domain ux`，再查 `--stack jetpack-compose`。
3. 核对结果是否适用于 Android 和本项目的 Compose 版本。结果不匹配时缩小范围重查一次。技能不可用或仍无匹配时，说明限制，按下方项目约定继续，不编造检索结果。
4. 交付界面前，按技能目录内 `references/pro-rules.md` 的交付清单和 `references/quick-reference.md` 第 1 至 3 节复核。

以下命令在技能安装目录运行，常见位置为 `~/.codex/skills/ui-ux-pro-max/`。按任务选用。

```sh
python3 scripts/search.py "wellness habit tracker playful" --design-system -p LittleBreak
python3 scripts/search.py "touch target size" --domain ux
python3 scripts/search.py "accessibility semantics" --stack jetpack-compose
```

## 视觉与交互

- 延续奶油小猫、薄荷小蛙、莓果手帐和自选色主题。复用 `Style.kt` 的 `Palette`、`palette()` 与插画资源，兼顾浅色、深色和自选色下的可读性。
- 设置、编辑和确认弹框优先复用 `ThemedDialog.kt`。用屏提醒复用 `BreakBanner.kt`，同时检查后台通知布局 `app/src/main/res/layout/notification_break.xml`。主按钮写清动作，错误提示紧邻输入项，键盘弹出后仍能操作。
- 使用 dp 布局、sp 排字。统计周日期、打卡总数和倒计时应完整显示。窄屏优先调整留白、排列和日期格式，避免截断、强制换行或全局禁用字体缩放。
- 触控区域至少 48 × 48 dp。正文对比度至少 4.5∶1，关键图标和控件边界至少 3∶1。图标按钮提供可朗读的名称与状态，装饰图不重复朗读。状态变化同时提供文字或图形反馈。
- 保持返回、取消和确认的行为一致。动效遵循系统设置，关闭动画后仍能看清状态并完成操作。

## 需要保留的产品行为

- **用屏提醒**只计算连续用屏时间。息屏立即丢弃本轮进度并收起旧提醒，无论息屏多久、应用是否仍在前台。亮屏且解锁后从完整间隔开始，锁屏等待期间不扣时。普通切换应用或标签页不重置。
- 前台各页和编辑界面到点显示应用内提醒，后台走系统通知。点「知道了」或约 6 秒自动收起后，从收起时重新计满一轮。「今天不再提醒」持续到次日或更晚首次解锁，用户也可手动恢复。
- 计时规则集中在 `BreakTimer.kt`、`ReminderCycle.kt` 和 `ReminderService.kt`。界面读取服务状态，不另建一套提醒周期。独立计时器锁屏时继续运行，习惯打卡与计时结束相互独立。

## 时间、系统事件与权限

- 同一次开机内的时长使用 `SystemClock.elapsedRealtime()` 和截止时间计算。回调可能延迟，触发时重新读取当前时间。设备重启后不能直接沿用上次开机的单调时钟值，检查 `TimerStore` 的恢复逻辑。
- 「今天」、每周目标和定时打卡按设备本地日期与时区计算，周一为每周起点。改动日历逻辑时测试跨日、跨周、系统改时和时区变化。修改习惯目标时保留已打卡当天记录的时长。
- 修改闹钟、通知或广播时，同时核对 [AndroidManifest.xml](app/src/main/AndroidManifest.xml) 和处理回调的类。重复事件只结算一次，多实例通知能定位到各自的任务。检查开机、覆盖安装和权限变化后的重新调度。
- 分别处理通知权限被拒、单个通知渠道被关闭、精确闹钟不可用。计时器与习惯提醒保留非精确闹钟回退路径。界面应说明受影响的功能和恢复方式。

## 本地数据与发布

- `Preferences.kt` 使用 DataStore 保存偏好与暂停日期。计时器、习惯分别使用 SharedPreferences 中的 `timers/list` 和 `habits/items` 存储 JSON。修改字段、键名或枚举名时兼容旧数据，新增字段提供默认值或迁移路径。
- 验证迁移时，用含有设置、计时进度和打卡历史的旧版数据覆盖升级。避免卸载或清空数据掩盖兼容问题。签名不匹配时保留原安装，改用匹配签名或隔离测试设备。
- 保持离线运行和最小权限。日志及测试材料避免包含真实的提醒文案、习惯名称或打卡记录。签名密钥、口令和本机配置不进入仓库。
- 发布时核对 `applicationId`、递增的 `versionCode`、`versionName` 和原签名，更新 [CHANGELOG.md](CHANGELOG.md)。区分调试包、未签名构建产物和已验证签名的正式包。

## 验证与交付

在仓库根目录使用 JDK 17 和项目指定的 Android SDK。Windows 将 `./gradlew` 替换为 `gradlew.bat`。按改动范围选择命令。

```sh
# 单个测试类。其他功能可替换为上表中的类名
./gradlew :app:testDebugUnitTest --tests 'org.littlebreak.app.ReminderCycleTest'

# Debug 单元测试、静态检查和安装包构建
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

- [单元测试](app/src/test/java/org/littlebreak/app/) 覆盖纯逻辑。当前没有 `androidTest` 测试集，系统广播、后台调度、权限和界面表现另用模拟器或真机验证。仅修改文档时检查路径、格式和新增命令即可。
- 界面改动在模拟器或真机上验证受影响的操作路径。布局改动覆盖浅色、深色、320 dp 窄屏和 1.6 倍字号。弹框另查横屏、平板和软键盘遮挡。
- 改动用屏提醒时，设为 1 分钟，停留在首页，分别测试剩几秒时短暂息屏和息屏超过 1 分钟。核对解锁后回到 01:00、旧提醒不补弹、连续两轮都能触发，再检查切换应用和「今天不再提醒」。
- 改动独立计时器时，检查锁屏继续计时、两个任务同时到点及暂停后恢复。改动习惯时，检查重复打卡、撤销、周目标达成和归档后停止提醒。
- 交付前检查 `git diff --check` 和 `git status --short`，留意未跟踪的新文件。说明实际改动、已运行的检查、结果和未覆盖的场景。区分模拟器与真机结果，涉及厂商系统时写明具体机型和系统版本。
