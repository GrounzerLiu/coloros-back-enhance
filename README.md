# ColorOS 返回增强

一个面向 **ColorOS 17（Android 17）** 的 LSPosed 模块：研究并补回「不使用 Activity 切换、仅单 Activity 的应用（例如 FlClash）」在系统边缘返回手势中丢失的**应用内预测性返回跟手动画**。

> 当前版本 v0.1.0 为诊断阶段：模块已在 SystemUI 与目标应用进程中挂只读探针日志（日志标签 `ColorBackProbe`），用于确认 `onBackStarted / onBackProgressed` 回调链断在哪一环；「恢复应用内跟手动画（实验）」开关对应的修复逻辑会随诊断结论补上。

## 适用环境

- 一加 PLQ110，ColorOS 17.0.2.300（Android 17 / SDK 37），已 root（KernelSU）
- Zygisk LSPosed 2.2.3（libxposed API 102）
- 目标进程：`com.android.systemui`（系统界面）、`com.follow.clash`（FlClash 0.9.7）

## 界面

设置页使用 Jetpack Compose + Material 3 编写，跟随系统浅色/深色模式：

- 连接状态：显示是否已取得 LSPosed 服务，修改设置会实时同步为框架 RemotePreferences
- 运行时诊断日志（默认开）：只读探针，记录 SystemUI 的 `BackAnimationController` 与应用进程的返回回调包装器
- 恢复应用内跟手动画（实验，默认关）：修复开关占位

## 诊断方法

```bash
adb logcat -s ColorBackProbe
```

打开 FlClash 进入二级页面，从屏幕边缘向内慢滑 1~2 厘米后停顿松手，重复数次，再把日志交给开发者定位断点。

## 构建

需要 JDK 17+（本机 JDK 21）、Android SDK Platform 37、build-tools 37。

```bash
./gradlew :app:assembleRelease
```

输出：`app/build/outputs/apk/release/app-release.apk`。

## 签名

`keystore/coloros-back-enhance.jks` 与 `keystore.properties` 是公开的固定模块签名材料，故意提交到仓库，保证任何机器构建出的模块签名一致、可直接覆盖安装升级。密码同文件名，仅用于此模块。

## 目录

```
app/src/main/java/io/github/grounzerliu/colorosbackenhance/
├── ColorBackModule.java   # LSPosed 入口：探针 hook 与后续修复 hook
├── ColorBackApp.java      # 注册 XposedServiceHelper 监听
├── Prefs.java             # 远程配置键与常量
├── SettingsStore.java     # 本地草稿 ↔ LSPosed RemotePreferences 同步
├── MainActivity.kt
├── SettingsScreen.kt      # Compose 设置页
└── Theme.kt
app/src/main/resources/META-INF/xposed/
├── module.prop            # libxposed API 102，staticScope=true
├── scope.list             # com.android.systemui、com.follow.clash
└── java_init.list
```
