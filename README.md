# ColorOS 返回增强

一个面向 **ColorOS 17（Android 17）** 的 LSPosed 模块：修复系统边缘返回手势中丢失的**应用内预测性返回跟手进度**。

## 已定位的问题与修复

ColorOS 17 对只实现 `android.window.OnBackAnimationCallback` 的应用，也会让 `BackAnimationController.isAppProgressGenerationAllowed()` 返回 `true`。于是 SystemUI 在 `dispatchOnBackProgressed()` 里跳过 `onBackProgressed` 回调，并且不劫持指针，应用只能收到 `onBackStarted` / `onBackCancelled` / `onBackInvoked`，拿不到逐帧进度。

开启「恢复应用内跟手动画」后，模块把 `isAppProgressGenerationAllowed()` 的 `true` 强制改为 `false`：SystemUI 重新掠夺指针并向应用逐帧派发 `onBackProgressed`，由实现 `OnBackAnimationCallback` 的应用绘制跟手动画。

验证记录：

- 最小测试 App（`io.github.grounzerliu.backgesturetest`，源码在 `D:\any\coloros-back\gesture-test`）直接实现 `OnBackAnimationCallback`。开启修复后实测 `started=1 progressed=74` 并触发 `INVOKED`，界面上的方块随手指移动。
- FlClash 0.9.7 的 Flutter 回调类 `g60.onBackProgressed` 也已收到 180 多次调用（progress 0.12→0.55+，无异常），说明系统到 Flutter 引擎的链路打通；但 FlClash 使用自定义 Flutter 路由/转场，不消费该进度，界面仍无动画。这属于应用 Dart 层实现，不在 LSPosed 修补范围内，本项目不再跟踪 FlClash 的视觉动画。

## 适用环境

- 一加 PLQ110，ColorOS 17.0.2.300（Android 17 / SDK 37），已 root（KernelSU）
- Zygisk LSPosed 2.2.3（libxposed API 102）
- 目标进程：`com.android.systemui`（系统界面）、`com.follow.clash`（FlClash 0.9.7，应用侧探针用）

## 界面

设置页使用 Jetpack Compose + Material 3 编写，跟随系统浅色/深色模式：

- **连接状态**：显示是否已取得 LSPosed 服务，修改设置会实时同步为框架 RemotePreferences；状态卡同时显示诊断日志、修复开关和固定作用域数量。
- **使用 Root 重启系统界面**：通过 `su -c kill -9 $(pidof com.android.systemui)` 结束 SystemUI，系统会自动在约 2 秒内拉起它并重新加载模块。首次使用需要到 KernelSU 授权。
- **运行时诊断日志（默认开）**：只读探针，记录 SystemUI 的 `BackAnimationController` 与应用进程的返回回调包装器，日志标签 `ColorBackProbe`。
- **恢复应用内跟手动画（实验，默认关）**：启用上述修复。切换后配置实时同步；若 SystemUI 还没加载新模块，点一次「使用 Root 重启系统界面」或重启手机。

## 使用与取证

1. 在 LSPosed 管理器启用本模块（固定作用域：SystemUI、FlClash），首次启用后重启一次手机。
2. 打开「ColorOS 返回增强」，打开「恢复应用内跟手动画（实验）」，状态卡显示「修复 开」。
3. 更新过模块或开关后未生效时，点「使用 Root 重启系统界面」（或 `adb shell su -c 'kill -9 $(pidof com.android.systemui)'`）。
4. 在实现了 `OnBackAnimationCallback` 的应用里从屏幕边缘慢滑观察跟手动画。

抓取探针日志：

```bash
adb logcat -s ColorBackProbe
```

开启修复时日志会出现 `FIX isAppProgressGenerationAllowed true -> false`；修复生效时应用进程会持续输出 `app wrapper.onBackProgressed` 与 `app BackProgressAnimator.onBackProgressed`。

## 构建

需要 JDK 17+（本机 JDK 21）、Android SDK Platform 37、build-tools 37。

```bash
./gradlew.bat --stop
./gradlew.bat :app:assembleRelease --console=plain -Dorg.gradle.workers.max=2 -Dorg.gradle.jvmargs='-Xmx2560m -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8'
```

输出：`app/build/outputs/apk/release/app-release.apk`。R8 阶段内存不足时按上面限制 Gradle 堆并先停掉旧 daemon。

## 签名

`keystore/coloros-back-enhance.jks` 与 `keystore.properties` 是公开的固定模块签名材料，故意提交到仓库，保证任何机器构建出的模块签名一致、可直接覆盖安装升级。密码同文件名，仅用于此模块。

## 目录

```
app/src/main/java/io/github/grounzerliu/colorosbackenhance/
├── ColorBackModule.java   # LSPosed 入口：修复 hook 与诊断探针
├── ColorBackApp.java      # 注册 XposedServiceHelper 监听
├── Prefs.java             # 远程配置键与常量
├── SettingsStore.java     # 本地草稿 ↔ LSPosed RemotePreferences 同步
├── SystemUiRestarter.java # 用 Root 重启 SystemUI
├── MainActivity.kt
├── SettingsScreen.kt      # Compose 设置页
└── Theme.kt
app/src/main/resources/META-INF/xposed/
├── module.prop            # libxposed API 102，staticScope=true
├── scope.list             # com.android.systemui、com.follow.clash
└── java_init.list
```
