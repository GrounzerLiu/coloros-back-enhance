# ColorOS 返回增强

面向 ColorOS 17（Android 17）的 LSPosed 模块：在 SystemUI 进程修复系统边缘返回手势丢失的应用内预测性返回跟手进度，并可选地为单独关闭了预测性返回的应用（实验：哔哩哔哩）强制打开该能力。

哔哩哔哩实验另有一项独立开关：视频详情页等由「ViewSeamless 无缝过渡」打开的页面会被 ColorOS 判定为 ViewSeamless 并禁用预测性返回动画，模块可以关掉这段过渡，把跟手动画拿回来。


## 原理与修复

ColorOS 17 对只实现 `android.window.OnBackAnimationCallback` 的应用，也会让 `BackAnimationController.isAppProgressGenerationAllowed()` 返回 `true`。SystemUI 因此在 `dispatchOnBackProgressed()` 里跳过 `onBackProgressed` 回调，也不接管触摸指针，应用收不到逐帧进度。

开启修复后，模块把该方法的 `true` 强制改为 `false`，让 SystemUI 重新接管触摸指针并逐帧派发 `onBackProgressed`，由应用绘制跟手动画。

### 哔哩哔哩实验：预测性返回与无缝过渡

哔哩哔哩清单里是 `android:enableOnBackInvokedCallback="false"`，框架会认为该应用不请求预测性返回，拒绝它注册的回调。开启「哔哩哔哩预测性返回（实验）」后，模块在 `tv.danmaku.bili` 进程里把 `WindowOnBackInvokedDispatcher.isOnBackInvokedCallbackEnabled` 的三个静态重载都强制为 `true`。

视频详情页还有一层系统侧拦截：ColorOS 会给白名单三方应用自动登记 ViewSeamless 无缝过渡，点击封面时由 `OplusViewSeamlessRemoteManager.hookPerformClick` 把 `view_seamless_open` 写进启动 Intent。system_server 的 `OplusPredictiveBackAnimController.shouldInterceptPredictiveBackAnimation` 看到这个标记就判定为 ViewSeamless，直接打出 `disable predictive back anim and inject key event`，于是该页面只有按键注入、没有跟手动画。开启「关闭哔哩哔哩无缝过渡」后，模块让 `hookPerformClick` 空转，不再登记无缝过渡，返回手势重新走预测性返回；代价是打开视频时的无缝缩放过渡也会消失。


## 适用环境

- 一加 PLQ110，ColorOS 17.0.2.300（Android 17 / SDK 37），KernelSU root
- Zygisk LSPosed 2.2.3（libxposed API 102）
- 默认只处理 `com.android.systemui` 进程；开启「哔哩哔哩预测性返回（实验）」时额外处理 `tv.danmaku.bili`

## 作用域

- 推荐作用域：`com.android.systemui`；使用哔哩哔哩实验开关时追加 `tv.danmaku.bili`。
- `module.prop` 未声明 `staticScope`，可在 LSPosed 管理器中修改；但模块只在 SystemUI 进程生效。

## 使用

1. 在 LSPosed 管理器启用「ColorOS 返回增强」，作用域勾选 `com.android.systemui`，然后重启手机。
2. 打开「ColorOS 返回增强」，开启「恢复应用内跟手动画」。
   - 使用哔哩哔哩实验开关时，同时勾选作用域 `tv.danmaku.bili` 并开启「哔哩哔哩预测性返回（实验）」，强停哔哩哔哩后重新打开。
   - 视频详情页需要额外开启「关闭哔哩哔哩无缝过渡」（默认开启），同样要强停哔哩哔哩后重新打开。
3. 点「使用 Root 重启系统界面」，或执行：

   ```bash
   adb shell su -c 'kill -9 $(pidof com.android.systemui)'
   ```

4. 在实现了 `OnBackAnimationCallback` 的应用中从屏幕边缘慢滑，观察跟手动画。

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
