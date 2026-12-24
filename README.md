# ColorOS 返回增强

面向 ColorOS 17（Android 17）的 LSPosed 模块：在 SystemUI 进程修复系统边缘返回手势丢失的应用内预测性返回跟手进度，并可选地为单独关闭了预测性返回的应用（实验：哔哩哔哩）强制打开该能力。

哔哩哔哩实验另有一项独立开关：视频详情页等由「ViewSeamless 无缝过渡」打开的页面会被 ColorOS 判定为 ViewSeamless 并禁用预测性返回动画，模块可以关掉这段过渡，把跟手动画拿回来。
另有页内返回修复：为仍用旧式 `onBackPressed()` 分发的视频详情页注册预测性返回代理，手势期间由模块绘制窗口缩放跟手动画，松手后先交给该页面自己的返回分发，评论详情等内部浮层优先关闭。


## 原理与修复

ColorOS 17 对只实现 `android.window.OnBackAnimationCallback` 的应用，也会让 `BackAnimationController.isAppProgressGenerationAllowed()` 返回 `true`。SystemUI 因此在 `dispatchOnBackProgressed()` 里跳过 `onBackProgressed` 回调，也不接管触摸指针，应用收不到逐帧进度。

开启修复后，模块把该方法的 `true` 强制改为 `false`，让 SystemUI 重新接管触摸指针并逐帧派发 `onBackProgressed`，由应用绘制跟手动画。

### 哔哩哔哩实验：预测性返回与无缝过渡

哔哩哔哩清单里是 `android:enableOnBackInvokedCallback="false"`，框架会认为该应用不请求预测性返回，拒绝它注册的回调。开启「哔哩哔哩预测性返回（实验）」后，模块在 `tv.danmaku.bili` 进程里把 `WindowOnBackInvokedDispatcher.isOnBackInvokedCallbackEnabled` 的三个静态重载都强制为 `true`。

视频详情页还有一层系统侧拦截：ColorOS 会给白名单三方应用自动登记 ViewSeamless 无缝过渡，点击封面时由 `OplusViewSeamlessRemoteManager.hookPerformClick` 把 `view_seamless_open` 写进启动 Intent。system_server 的 `OplusPredictiveBackAnimController.shouldInterceptPredictiveBackAnimation` 看到这个标记就判定为 ViewSeamless，直接打出 `disable predictive back anim and inject key event`，于是该页面只有按键注入、没有跟手动画。开启「关闭哔哩哔哩无缝过渡」后，模块让 `hookPerformClick` 空转，不再登记无缝过渡，返回手势重新走预测性返回；代价是打开视频时的无缝缩放过渡也会消失。

### 哔哩哔哩页内返回路由与跟手动画

B站视频详情页仍重写 `Activity.onBackPressed()`，由 `BackActionRepository` 依次让评论详情等内部浮层消费返回。强制打开预测性返回后，`OnBackPressedDispatcher` 没有启用的 `OnBackPressedCallback`，系统按跨 Activity 返回处理并在手势结束时直接结束视频页，评论详情里返回就会退回上一页。

开启「强制启用预测性返回」后，模块为 `UnitedBizDetailsActivity` 额外注册一个 `OnBackAnimationCallback` 代理，系统改为把返回交给应用处理：拖动时按 `BackEvent` 进度缩小窗口内容并加圆角，松手时先调用该 Activity 自己的 `onBackPressed()`，评论详情等内部浮层优先关闭；页内没有消费者时仍按默认逻辑结束视频页。SystemUI 的跟手进度派发修复（首页开关）同时生效。


## 适用环境

- 一加 PLQ110，ColorOS 17.0.2.300（Android 17 / SDK 37），KernelSU root
- Zygisk LSPosed 2.2.3（libxposed API 102）
- 默认只处理 `com.android.systemui` 进程；开启「哔哩哔哩预测性返回（实验）」时额外处理 `tv.danmaku.bili`

## 作用域

- 推荐作用域：`com.android.systemui`；使用哔哩哔哩实验开关时追加 `tv.danmaku.bili`。
- `module.prop` 未声明 `staticScope`，可在 LSPosed 管理器中修改；但模块只在 SystemUI 进程生效。

## 使用

模块 App 分三个页签：**首页**（连接状态、设备信息、重启 SystemUI）、**应用**（支持的应用列表，每个应用一个总开关，点进详情单独开关它的 hook）、**设置**（外观：主题模式与动态取色）。

1. 在 LSPosed 管理器启用「ColorOS 返回增强」，作用域勾选 `com.android.systemui`；使用哔哩哔哩实验时追加 `tv.danmaku.bili`，然后重启手机。
2. 打开「ColorOS 返回增强 → 应用」：
   - 打开「系统界面」总开关，详情里的「恢复应用内跟手动画」默认开启；改完点「使用 Root 重启系统界面」让 SystemUI 重新加载模块。
   - 打开「哔哩哔哩」总开关，详情里可分别控制「强制启用预测性返回」与「关闭 ViewSeamless 无缝过渡」（后者默认开启）；改完需强停哔哩哔哩后重新打开。
3. 也可以手动重启 SystemUI：

   ```bash
   adb shell su -c 'kill -9 $(pidof com.android.systemui)'
   ```

4. 在实现了 `OnBackAnimationCallback` 的应用中从屏幕边缘慢滑，观察跟手动画。

应用列表与详情页会显示模块实测的适配版本（系统界面按 ColorOS 构建号，哔哩哔哩按 versionName / versionCode）。若与当前安装版本不一致会给出提示——hook 依赖被 hook 应用的类结构，版本不同可能失效，遇到问题请附上该版本号反馈。

配置键按应用命名（`app.<包名>.enabled` 与 `app.<包名>.hook.<hook>`），升级到 0.5.0 时会自动从旧的全局开关迁移。App 内的界面跳转支持预测性返回手势：详情页是覆盖在列表上的独立页面，滑入滑出时列表保持可见。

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
├── ColorBackModule.java    # LSPosed 入口：按应用/hook 判定与配置监听
├── BiliBackAnimator.java   # B站视频详情页返回手势的窗口跟手动画
├── ColorBackApp.java       # 注册 XposedServiceHelper 监听
├── ModuleCatalog.java      # 支持的应用、hook 与实测版本
├── ConfigMigration.java    # 旧键 → 按应用键迁移
├── Prefs.java              # 配置键与常量
├── SettingsStore.java      # 本地设置 ↔ RemotePreferences 同步
├── AppearanceStore.java    # 主题 / 动态取色
├── SystemUiRestarter.java  # Root 重启 SystemUI
├── MainActivity.kt
├── Theme.kt                # 亮暗色板与动态取色
└── ui/
    ├── ColorBackApp.kt     # 根导航（页签过渡 + 详情覆盖层 + 预测返回）
    ├── Components.kt       # 通用组件与底栏
    ├── HomeScreen.kt       # 首页
    ├── AppsScreen.kt       # 应用列表
    ├── AppDetailScreen.kt  # 应用详情
    ├── SettingsScreen.kt   # 设置
    ├── VersionUi.kt        # 适配版本对比
    └── DetailUi.kt         # 详情页 hook 文案
app/src/main/resources/META-INF/xposed/
├── module.prop             # libxposed API 102
├── scope.list              # com.android.systemui
└── java_init.list
```
