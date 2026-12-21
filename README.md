# ColorOS 返回增强

面向 ColorOS 17（Android 17）的 LSPosed 模块：在 SystemUI 进程修复系统边缘返回手势丢失的应用内预测性返回跟手进度。

当前版本 v0.2.1（versionCode 3）。

## 原理与修复

ColorOS 17 对只实现 `android.window.OnBackAnimationCallback` 的应用，也会让 `BackAnimationController.isAppProgressGenerationAllowed()` 返回 `true`。SystemUI 因此在 `dispatchOnBackProgressed()` 里跳过 `onBackProgressed` 回调，也不接管触摸指针，应用收不到逐帧进度。

开启修复后，模块把该方法的 `true` 强制改为 `false`，让 SystemUI 重新接管触摸指针并逐帧派发 `onBackProgressed`，由应用绘制跟手动画。

测试 App `io.github.grounzerliu.backgesturetest` 实现 `OnBackAnimationCallback` 并直接统计回调：开启修复后从屏幕边缘滑动，`STARTED → 142 次 PROGRESS → INVOKED`。

## 适用环境

- 一加 PLQ110，ColorOS 17.0.2.300（Android 17 / SDK 37），KernelSU root
- Zygisk LSPosed 2.2.3（libxposed API 102）
- 仅处理 `com.android.systemui` 进程

## 作用域

- 推荐作用域：`com.android.systemui`。
- `module.prop` 未声明 `staticScope`，可在 LSPosed 管理器中修改；但模块只在 SystemUI 进程生效。

## 使用

1. 在 LSPosed 管理器启用「ColorOS 返回增强」，作用域勾选 `com.android.systemui`，然后重启手机。
2. 打开「ColorOS 返回增强」，开启「恢复应用内跟手动画」。
3. 点「使用 Root 重启系统界面」，或执行：

   ```bash
   adb shell su -c 'kill -9 $(pidof com.android.systemui)'
   ```

4. 在实现了 `OnBackAnimationCallback` 的应用中从屏幕边缘慢滑，观察跟手动画；重新打开模块会显示修复状态。

开启修复后可用下面的命令查看拦截日志：

```bash
adb logcat -s ColorBackProbe
```

## 构建

需要 JDK 17+、Android SDK Platform 37、build-tools 37。

```bash
./gradlew.bat --stop
./gradlew.bat :app:assembleRelease --console=plain -Dorg.gradle.workers.max=2 -Dorg.gradle.jvmargs='-Xmx2560m -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8'
```

输出：`app/build/outputs/apk/release/app-release.apk`。

## 签名

`keystore/coloros-back-enhance.jks` 与 `keystore.properties` 是公开的固定签名材料，用于保证不同机器打出的模块可覆盖升级；密码同文件名，仅用于本模块。

## 目录

```
app/src/main/java/io/github/grounzerliu/colorosbackenhance/
├── ColorBackModule.java    # LSPosed 入口：修复 hook 与配置监听
├── ColorBackApp.java       # 注册 XposedServiceHelper 监听
├── Prefs.java              # 配置键与常量
├── SettingsStore.java      # 本地设置 ↔ RemotePreferences 同步
├── SystemUiRestarter.java  # Root 重启 SystemUI
├── SettingsScreen.kt       # Compose 设置页
├── MainActivity.kt
└── Theme.kt
app/src/main/resources/META-INF/xposed/
├── module.prop             # libxposed API 102
├── scope.list              # com.android.systemui
└── java_init.list
```
