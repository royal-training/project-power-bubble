# 悬浮电源（PowerBubble）

电源键损坏后的软件替代方案：一个可拖动的悬浮球，点开就能 **锁屏 / 弹出电源菜单 / 重启 / 唤醒**。

> ⚠️ **本 App 故意不提供"关机"**。电源键坏了以后，一旦关机就再也开不了机（除了插电脑用 ADB `adb shell reboot` 或拆机短接），所以只保留重启——重启完设备会自动开机。同理，通过"电源菜单"里的**关机**项也一样致命，别点。

面向 Android 8.0+（minSdk 26，targetSdk 34），Kotlin 实现，无第三方依赖（仅 AndroidX + Material）。

---

## 一、先说清楚：哪些能做，哪些做不了

Android 对"电源类操作"的管控非常严，普通 App 不是想重启就能重启的。所以本 App 做成**三层降级**：

| 动作 | 无 root、无额外授权 | 设备所有者（ADB 一条命令） | 有 root |
| --- | --- | --- | --- |
| 锁屏 | ✅ 无障碍服务 `GLOBAL_ACTION_LOCK_SCREEN`（Android 9+）；备用：设备管理员 `lockNow()` | ✅ | ✅ |
| 弹出电源菜单（再点"重启"） | ✅ 无障碍 `GLOBAL_ACTION_POWER_DIALOG` | ✅ | ✅ |
| **一键重启** | ❌（只能弹菜单，点两下） | ✅ `DevicePolicyManager.reboot()` | ✅ `su -c reboot` |
| 唤醒屏幕（点亮） | ✅ WakeLock，无需 root（悬浮球按钮 / ADB 广播） | ✅ | ✅ `input keyevent KEYCODE_WAKEUP` |

> 已移除：**关机**。Android 上只有 root 能直接关机（`reboot -p`），而设备所有者没有关机 API；更关键的是这台手机没有电源键，关机后无法自行开机，所以代码里连这个入口都删掉了。

> 结论：**只想要锁屏 + 重启**，开个无障碍服务就够了；**想要真正一键重启**，用 ADB 把它设成"设备所有者"，不需要 root、不需要解锁 BL。

---

## 二、编译

1. 用 Android Studio（Koala 或更新版本）打开本目录 `PowerBubble/`。
2. Gradle wrapper 已包含（Gradle 8.7），**发行版从阿里云镜像下载**（见 `gradle/wrapper/gradle-wrapper.properties`），依赖也走 `maven.aliyun.com` 镜像。
3. JDK 必须 **17 或 21**。部分 Android Studio 自带的 JBR 版本过高会让 Gradle 8.7 报 `Unsupported class file major version`；此时在 `Settings → Build → Build Tools → Gradle → Gradle JDK` 选 17/21，或在全局 `~/.gradle/gradle.properties` 里设置 `org.gradle.java.home`。
4. 在项目根目录的 `local.properties` 写 SDK 路径，例如 `sdk.dir=/path/to/android/sdk`（该文件不提交；compileSdk 34、build-tools 34.0.0）。
5. 连接手机（开 USB 调试）→ Run。命令行也可以：

```bash
export JAVA_HOME=/path/to/jdk-17-or-21
export ANDROID_HOME=/path/to/android/sdk
cd PowerBubble && ./gradlew assembleDebug     # 产物：app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug                        # 直接装到已连接的手机
```

---

## 三、手机端开启顺序

按 App 首页 ①→⑤ 依次点：

1. **① 悬浮窗权限** —— 系统会跳到"显示在其他应用上层"，找到「悬浮电源」打开。
2. **② 无障碍服务（必需）** —— 设置 → 无障碍 → 已下载的服务 → 「悬浮电源·锁屏」→ 打开。这是锁屏和电源菜单的唯一非 root 通道。
3. **③ 设备管理员（可选）** —— 只是备用锁屏，无障碍正常时用不到。
4. **④ 电池优化白名单** —— 必须做。否则 MIUI/ColorOS/OriginOS 会在几分钟后杀掉前台服务，悬浮球消失（而这时你又没有电源键，很尴尬）。
5. **⑤ 通知权限** —— 前台服务需要一个常驻通知，Android 13+ 需要授权。

然后点 **"启动悬浮球"**，屏幕上出现一个圆形电源图标，拖动可移动位置，点一下展开面板。

**先在 App 内点"测试：立即锁屏"确认有效，再依赖悬浮球。**

---

## 四、进阶：真正的一键重启（设备所有者）

`DevicePolicyManager.reboot()` 只有"设备所有者"或"配置所有者"能调。给你的手机设置设备所有者的前提：

- 手机**已开启 USB 调试**，并用数据线连电脑；
- 系统里**没有登录任何 Google/厂商账号**（这条最容易卡住，通常需要先恢复出厂设置，开机向导跳过账号登录）；
- **只有一个用户**（没有分身/多用户/工作资料）；
- 没装其他"设备管理类"App 抢占。

满足后执行：

```bash
adb shell dpm set-device-owner com.peng.powerbubble/.PowerAdminReceiver
```

成功会显示 `Success: Device owner set to package ...`，然后回到 App 首页，"设备所有者"那一行变成 ✅，此时「重启」按钮就是真正的一键重启。

想撤销（比如要卖手机、要装别的管理类 App）：

```bash
adb shell dpm remove-active-admin com.peng.powerbubble/.PowerAdminReceiver
```

注意：设备所有者身份会阻止"恢复出厂设置"以外的某些操作，卸载 App 前必须先移除它，否则会报 `Device owner cannot be uninstalled`。

**设置失败时**：先 `adb shell dumpsys device_policy | head -30` 看当前 owner，再 `adb shell pm list users` 确认只有一个 user 0，`adb shell pm list packages | grep -i deviceowner` 看有没有别的 App 占了位置。

---

## 五、唤醒屏幕怎么办

**先澄清一个现象**：点「锁屏」后屏幕是**休眠（黑屏）**，不是死机。模拟器没有物理电源键，必须主动唤醒；唤醒后如果没有设置 PIN/图案，系统会直接回到之前的界面，看起来像"没锁上"——这是正常的，想看到锁屏界面就先去系统设置里设一个锁屏密码。

App 里的「唤醒屏幕」按钮用 `PowerManager.WakeLock` + `ACQUIRE_CAUSES_WAKEUP`，**普通权限即可，不需要 root**。电脑连着手机时也可以直接发广播：

```bash
adb shell am broadcast -a com.peng.powerbubble.WAKE -n com.peng.powerbubble/.WakeReceiver
# 或者
adb shell input keyevent 224        # KEYCODE_WAKEUP
adb shell input keyevent 26         # 电源键切换
```

手机不连电脑时，建议配合这些设置减少"黑屏后点不到"的情况：

1. **开发者选项 → 充电时屏幕不休眠**（连着充电器/充电宝时屏幕常亮）；
2. 设置里把"休眠时间"调到最长（如 10 分钟甚至永不）；
3. 用"智能体感/抬起亮屏"（部分厂商有）；
4. 部分机型支持"定时开关机"，可让手机在固定时间自动亮屏/重启；
5. 换一根带磁吸/皮套的壳（合盖灭屏、开盖亮屏），配合屏幕常亮设置使用。

> 如果电源键只是接触不良，把它当"只用于开机"的应急键，日常全部交给悬浮球，是可行的。

---

## 六、Project 结构

```
PowerBubble/
├── app/src/main/
│   ├── AndroidManifest.xml                 权限、服务、接收器声明
│   ├── java/com/peng/powerbubble/
│   │   ├── MainActivity.kt                 权限引导 + 状态总览 + 功能自测（仅分发动作）
│   │   ├── OverlayService.kt               前台服务 + ComposeView 悬浮窗
│   │   ├── PowerController.kt              所有电源动作的唯一入口（三层降级）
│   │   ├── PowerAccessibilityService.kt    锁屏 / 电源菜单
│   │   ├── PowerAdminReceiver.kt           设备管理员 & 设备所有者组件
│   │   ├── BootReceiver.kt                 开机自动恢复悬浮球
│   │   ├── RootShell.kt                    root 命令执行（带超时）
│   │   └── ui/                             Jetpack Compose UI
│   │       ├── MainScreen.kt               设置页（Scaffold + LazyColumn）
│   │       ├── OverlayPanel.kt             悬浮球与展开面板
│   │       └── theme/Theme.kt              Material3 配色
│   └── res/                                只剩矢量图标 / 字符串 / 无障碍与管理员配置
├── settings.gradle.kts / build.gradle.kts
└── gradle/wrapper/gradle-wrapper.properties
```

关键实现点：

- **UI 全部用 Jetpack Compose**（Compose BOM 2024.06.00 / Compiler 1.5.14 / Material3）：设置页是 `ComponentActivity.setContent { }`，悬浮窗是 `ComposeView`；`res/layout` 已删除。
- `ComposeView` 放在 Service 的 WindowManager 窗口里没有系统给的 LifecycleOwner，所以 `OverlayService.OverlayOwner` 自己实现了 `SavedStateRegistryOwner`（内部 `LifecycleRegistry` + `SavedStateRegistryController`），并在 `setContent` 前通过 `setViewTreeLifecycleOwner` / `setViewTreeSavedStateRegistryOwner` 挂上去；否则运行时会报 `ViewTreeLifecycleOwner not found`。
- 悬浮窗用 `TYPE_APPLICATION_OVERLAY` + `FLAG_NOT_FOCUSABLE`，窗口尺寸 `WRAP_CONTENT`，所以**只占它自己那一小块区域**，不会挡住其他 App 的点击。
- 面板和悬浮球是同一个 Composable `Column`，对应同一个窗口；拖动用 `detectDragGestures` 把增量交给 Service 更新 `WindowManager.LayoutParams.x/y`，避免双窗口定位漂移。面板必须显式 `.width(128.dp)`，否则会被 WRAP_CONTENT 窗口的可用宽度撑满整屏。
- 前台服务声明 `foregroundServiceType="specialUse"`（Android 14 要求），`START_STICKY` + 开机广播双保险。

---

## 七、常见坑

| 现象 | 原因 / 处理 |
| --- | --- |
| 悬浮球几分钟后消失 | 电池优化没关。MIUI 还要在"应用设置 → 省电策略 → 无限制"+ 允许"自启动"/"后台弹出界面" |
| 锁屏没反应 | 无障碍服务被系统自动关闭（部分机型重启后会关）。回到 App 看状态是否 ✅ |
| 重启点了只弹电源菜单 | 正常降级行为。要一键重启请配置设备所有者 |
| 重启后悬浮球没出现 | 厂商限制开机自启；手动打开 App 即可，或在"自启动管理"里允许 |
| 面板被屏幕底部裁掉 | 面板在球上方展开；把球拖离屏幕底边 |
| 安装时报 `INSTALL_FAILED_...` | 之前装过带设备所有者的版本，先 `dpm remove-active-admin` |

---

## 八、免责

`reboot` 会立即中断所有正在进行的操作（未保存的文档、通话、下载），设备所有者模式下尤其干脆，建议不要放在容易误触的位置；悬浮球支持拖动，日常放屏幕边缘。

再次强调：**不要关机**。已通过系统"电源菜单"或任何其他方式关机，都只能用 ADB（`adb shell reboot`，需之前开过 USB 调试）或维修电源键才能开机。
