# LSPosed 通过 META-INF/xposed/java_init.list 反射实例化模块入口，不能混淆或删除。
-keep class io.github.grounzerliu.xiaobuimeenhance.XiaobuImeEnhanceModule { *; }

# 设置页通过框架提供的 XposedService 回调恢复配置，保留服务库相关实现即可（由引用链自动保留）。
-keep class io.github.libxposed.service.** { *; }
-keep class io.github.libxposed.service.interfaces.** { *; }
