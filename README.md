# ColorOS 返回增强

一个面向 **ColorOS 17（Android 17）** 的 LSPosed 模块：在 SystemUI 进程修复系统边缘返回手势中丢失的**应用内预测性返回跟手进度**。

当前版本 **v0.2.0**（versionCode 2）。

## 已定位的问题与修复

ColorOS 17 对只实现 `android.window.OnBackAnimationCallback` 的应用，也会让 `BackAnimationController.isAppProgressGenerationAllowed()` 返回 `true`。于是 SystemUI 在 `dispatchOnBackProgressed()` 里跳过 `onBackProgressed` 回调，并且不劫持指针，应用只能收到 `onBackStarted` / `onBackCancelled` / `onBackInvoked`，拿不到逐帧进度。

开启「恢复应用内跟手动画」后，模块把 `isAppProgressGenerationAllowed()` 的 `true` 强制改为 `false`：SystemUI 重新接管触摸指针并向应用逐帧派发 `onBackProgressed`，由实现了 `OnBackAnimationCallback` 的应用绘制跟手动画。

验证记录：

- 最小测试 App（`io.github.grounzerliu.backgesturetest`，源码在 `D:\any\coloros-back\gesture-test`）直接实现 `OnBackAnimationCallback`。开启修复后实测 `started=1 progressed=74` 并触发 `INVOKED`，界面上的方块随手指移动。
- FlClash 0.9.7 的 Flutter 回调类 `g60.onBackProgressed` 也已收到 180 多次调用（progress 0.12→0.55+，无异常），说明系统到 Flutter 引擎的链路打通；但 FlClash 使用自定义 Flutter 路由/转场，不消费该进度，界面仍无动画。这属于应用 Dart 层实现，不在本模块修补范围内，项目已不再针对 FlClash 做适配。

## 适用环境

- 一加 PLQ110，ColorOS 17.0.2.300（Android 17 / SDK 37），已 root（KernelSU）
- Zygisk LSPosed 2.2.3（libxposed API 102）
- 模块仅在 `com.android.systemui` 进程安装 hook

## 作用域

- `scope.list` 推荐作用域为 `com.android.systemui`。
- `module.prop` 不再声明 `staticScope`，因此可在 LSPosed 管理器中自行修改作用域；但修复和探针只在 SystemUI 进程生效，勾选其它应用不会产生额外效果，取消勾选 SystemUI 则模块完全失效。

## 启动图标

v0.2.0 更换了启动图标：扁平化自适应图标，无渐变与阴影。靛蓝纯色背景上叠放青绿底卡（上一页面）与白色前卡（当前页面），前卡中央为返回箭头；同时提供 Android 13+ 单色主题图标层；设置页顶部图标复用同一扁平标志（`ic_brand_mark.xml`），与启动图标保持一致。

## 界面

设置页使用 Jetpack Compose + Material 3 编写，跟随系统浅色/深色模式：

- **LSPosed 连接状态**：显示是否已取得框架服务；修改设置会实时同步到 RemotePreferences。
- **重启系统界面**：通过 `su -c kill -9 $(pidof com.android.systemui)` 结束 SystemUI，系统约 2 秒内自动拉起并重新加载模块。首次使用需要到 KernelSU 授权；等待 Root 命令超过 20 秒会超时返回，不会卡死。
- **运行时诊断日志（默认开）**：只读探针，记录 SystemUI 的 `BackAnimationController` 回调分发（日志标签 `ColorBackProbe`）。
- **恢复应用内跟手动画（默认关）**：启用上述修复；切换后需重启系统界面或重启手机。

## 使用与取证

1. 在 LSPosed 管理器启用「ColorOS 返回增强」，推荐作用域只勾选 `com.android.systemui`（可自行修改作用域）。首次启用后重启一次手机。
2. 打开「ColorOS 返回增强」，打开「恢复应用内跟手动画」，状态卡显示「修复 开」。
3. 更新过模块或切换开关后，点「使用 Root 重启系统界面」（或 `adb shell su -c 'kill -9 $(pidof com.android.systemui)'`）。
4. 在实现了 `OnBackAnimationCallback` 的应用里从屏幕边缘慢滑观察跟手动画。

抓取探针日志：

```bash
adb logcat -s ColorBackProbe
```

开启修复时日志会出现 `FIX isAppProgressGenerationAllowed true -> false`；诊断日志打开时，SystemUI 会输出 `BackAnimationController.*` 的进入/返回日志。

## 稳定性加固（v0.2.0 代码审查结果）

- `ColorBackModule.onPackageReady`、`onModuleLoaded`、配置监听和每个 hook 安装都做了异常隔离；修复 hook 优先安装，单个探针因 ROM 方法签名变化而缺失时只跳过该探针，不影响修复或 SystemUI。
- 反射类型解析改为在安装阶段逐项检查，缺失类型记录日志后跳过，不再让 `ClassNotFoundException` 抛出模块入口。
- 重载后的 Hook 列表使用同步列表；同一进程只安装一次 hook。
- 远程配置读取/同步、本地 SharedPreferences 读写、LSPosed 服务绑定与注册全部加异常保护；远程服务中途断开不会把异常抛到设置页主线程。
- Root 重启增加 20 秒超时、进程回收与主线程回调保护，调用方异常不会崩溃。
- 复制命令对剪贴板服务缺失/系统限制做兜底，Toast 使用 applicationContext；重启回调同样捕获异常。
- 修正 `proguard-rules.pro` 中遗留的旧模块类名（原规则误写为 `io.github.grounzerliu.xiaobuimeenhance.XiaobuImeEnhanceModule`），确保 R8 明确保留本模块入口。
- 清理从旧模板遗留的键盘图标与 `QUERY_ALL_PACKAGES` lint 注释。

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
├── SystemUiRestarter.java # 用 Root 重启 SystemUI（带超时与异常保护）
├── MainActivity.kt
├── SettingsScreen.kt      # Compose 设置页
└── Theme.kt
app/src/main/res/
├── drawable/ic_launcher_background.xml   # 靛蓝纯色背景
├── drawable/ic_launcher_foreground.xml   # 青绿底卡 + 白色前卡 + 返回箭头
├── drawable/ic_launcher_monochrome.xml   # Android 13+ 单色主题图标
└── mipmap-anydpi-v26/ic_launcher*.xml    # 自适应图标入口
app/src/main/resources/META-INF/xposed/
├── module.prop            # libxposed API 102，作用域可编辑
├── scope.list             # 推荐作用域：com.android.systemui
└── java_init.list
```
