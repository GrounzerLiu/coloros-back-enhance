# ColorOS 返回增强

一个面向 **ColorOS 17（Android 17）** 的 LSPosed 模块：在 SystemUI 进程修复系统边缘返回手势中丢失的**应用内预测性返回跟手进度**。

当前版本 **v0.2.1**（versionCode 3）。

## 已定位的问题与修复

ColorOS 17 对只实现 `android.window.OnBackAnimationCallback` 的应用，也会让 `BackAnimationController.isAppProgressGenerationAllowed()` 返回 `true`。于是 SystemUI 在 `dispatchOnBackProgressed()` 里跳过 `onBackProgressed` 回调，并且不接管触摸指针，应用只能收到 `onBackStarted` / `onBackCancelled` / `onBackInvoked`，拿不到逐帧进度。

开启「恢复应用内跟手动画」后，模块把 `isAppProgressGenerationAllowed()` 的 `true` 强制改为 `false`：SystemUI 重新接管触摸指针并向应用逐帧派发 `onBackProgressed`，由实现了 `OnBackAnimationCallback` 的应用绘制跟手动画。

验证记录：

- 最小测试 App（`io.github.grounzerliu.backgesturetest`，源码在 `D:\any\coloros-back\gesture-test`）直接实现 `OnBackAnimationCallback`。开启修复后实测 `STARTED → 130 次 PROGRESS → INVOKED`，界面上的方块随手指移动；v0.2.0 安装后复测 `STARTED → 130 次 PROGRESS → INVOKED`，无崩溃。
- FlClash 0.9.7 的 Flutter 回调类 `g60.onBackProgressed` 已能收到 180 多次调用（progress 0.12→0.55+，无异常），系统到 Flutter 引擎的链路已通；但 FlClash 使用自定义 Flutter 路由/转场，不消费该进度，界面仍无动画。这属于应用 Dart 层实现，不在本模块修补范围内。

## 适用环境

- 一加 PLQ110，ColorOS 17.0.2.300（Android 17 / SDK 37），已 root（KernelSU）
- Zygisk LSPosed 2.2.3（libxposed API 102）
- 模块仅在 `com.android.systemui` 进程安装修复 hook，不触碰其它应用进程

## 作用域

- `scope.list` 推荐作用域为 `com.android.systemui`。
- `module.prop` 不再声明 `staticScope`，可在 LSPosed 管理器中自行修改作用域；但模块只在 SystemUI 进程生效，勾选其它应用不会产生效果，取消勾选 SystemUI 则模块完全失效。

## 启动图标与界面

- **扁平化自适应图标**：靛蓝 `#4338CA` 纯色背景（无渐变、无阴影），叠放青绿 `#2DD4BF` 底卡（上一页面）与白色前卡（当前页面），前卡中央为靛蓝返回箭头；同时提供 Android 13+ 单色主题图标层（两张卡片轮廓 + 实心箭头）。设置页顶部复用同一标志（`ic_brand_mark.xml`），与启动图标一致。
- 设置页使用 Jetpack Compose + Material 3，跟随系统浅色/深色模式，只保留三个实用区块：
  - **LSPosed 连接状态**：显示是否已取得框架服务；修改设置会实时同步到 RemotePreferences；状态标签显示修复开关与「作用域可改」。
  - **重启系统界面**：通过 `su -c kill -9 $(pidof com.android.systemui) 2>/dev/null || pkill -9 -f com.android.systemui` 结束 SystemUI，系统约 2 秒内自动拉起并重新加载模块。等待 Root 命令超过 20 秒会超时返回，不卡死；结果会显示在卡片内并 Toast。
  - **恢复应用内跟手动画（默认关）**：唯一的修复开关；切换后需重启系统界面或重启手机生效。状态卡显示「修复 开/关」。
  - **项目仓库**：显示 `github.com/GrounzerLiu/coloros-back-enhance`，点「在浏览器中打开 GitHub 仓库」通过系统 `ACTION_VIEW` 跳转（优先 GitHub App 或默认浏览器）。

界面已移除没有实际用途的「运行时诊断日志」开关与「复现与取证」步骤卡，模块代码中对应的只读探针也一并删除，只保留一处理生成进度的修复 hook。

## 使用

1. 在 LSPosed 管理器启用「ColorOS 返回增强」，推荐作用域只勾选 `com.android.systemui`。首次启用后重启一次手机。
2. 打开「ColorOS 返回增强」，开启「恢复应用内跟手动画」，确认状态卡显示「修复 开」。
3. 更新过模块或切换开关后，点「使用 Root 重启系统界面」（或执行 `adb shell su -c 'kill -9 $(pidof com.android.systemui)'`）。
4. 在实现了 `OnBackAnimationCallback` 的应用里从屏幕边缘慢滑观察跟手动画。

开启修复后仍可用电脑查看修复日志（每条表示一次 true→false 拦截）：

```bash
adb logcat -s ColorBackProbe
```

## 稳定性加固（代码审查结果）

- 模块入口、配置监听、远程配置读取与唯一 hook 安装全部异常隔离；修复 hook 安装失败只记录日志，不影响 SystemUI 自身行为。
- 重载后的 Hook 列表使用同步列表；同一进程只安装一次 hook。
- 本地 SharedPreferences 读写、RemotePreferences 同步、LSPosed 服务绑定与注册均有异常保护；远程服务中途断开或写入失败不会把异常抛到设置页主线程。
- Root 重启带 20 秒超时、进程回收、独立输出读取线程与主线程回调保护；按钮禁用状态与 Toast 均有兜底。
- 仓库跳转捕获 `ActivityNotFoundException` 等异常，没有可用浏览器时 Toast 提示；每次点击只构造一次 Intent。
- `proguard-rules.pro` 已修正为本模块入口类 `io.github.grounzerliu.colorosbackenhance.ColorBackModule`（原规则遗留旧项目类名）；R8 产物经校验保留该类。
- 清理了从旧模板遗留的键盘图标与 `QUERY_ALL_PACKAGES` lint 注释。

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
├── ColorBackModule.java   # LSPosed 入口：唯一修复 hook 与配置监听
├── ColorBackApp.java      # 注册 XposedServiceHelper 监听
├── Prefs.java             # 远程配置键与常量
├── SettingsStore.java     # 本地草稿 ↔ LSPosed RemotePreferences 同步
├── SystemUiRestarter.java # 用 Root 重启 SystemUI（带超时与异常保护）
├── MainActivity.kt
├── SettingsScreen.kt      # Compose 设置页：状态、重启、修复开关、项目仓库
└── Theme.kt
app/src/main/res/
├── drawable/ic_launcher_background.xml   # 靛蓝纯色背景
├── drawable/ic_launcher_foreground.xml   # 青绿底卡 + 白色前卡 + 返回箭头
├── drawable/ic_launcher_monochrome.xml   # Android 13+ 单色主题图标
├── drawable/ic_brand_mark.xml            # 设置页头部同款标志
└── mipmap-anydpi-v26/ic_launcher*.xml    # 自适应图标入口
app/src/main/resources/META-INF/xposed/
├── module.prop            # libxposed API 102，作用域可编辑
├── scope.list             # 推荐作用域：com.android.systemui
└── java_init.list
```
