package io.github.grounzerliu.colorosbackenhance;

import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.Keep;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * LSPosed 入口。
 *
 * <p>当前阶段是「诊断探针」：在 SystemUI 的 BackAnimationController 与应用进程的
 * WindowOnBackInvokedDispatcher 包装器上挂只读日志 hook，确认 ColorOS 17 下
 * 单 Activity 应用（如 FlClash）的预测性返回回调链到底断在哪一环。
 * 探针只读取参数并调用 {@code Log.i}，不改变原方法行为。</p>
 */
@Keep
public class ColorBackModule extends XposedModule {
    private static final String LOG_TAG = "ColorBackProbe";
    private static final String P = "ColorBackProbe: ";

    private static void plog(int level, String message) {
        plog(level, message, null);
    }

    private static void plog(int level, String message, Throwable t) {
        if (t != null) {
            Log.e(LOG_TAG, message, t);
        } else if (level >= Log.ERROR) {
            Log.e(LOG_TAG, message);
        } else if (level >= Log.WARN) {
            Log.w(LOG_TAG, message);
        } else {
            Log.i(LOG_TAG, message);
        }
    }

    private SharedPreferences prefs;
    private volatile boolean probe = Prefs.DEFAULT_PROBE;
    private volatile boolean fix = Prefs.DEFAULT_FIX;
    private final List<XposedInterface.HookHandle> hooks = new ArrayList<>();

    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
            (sp, key) -> {
                if (key == null) {
                    reload();
                } else if (Prefs.KEY_PROBE.equals(key) || Prefs.KEY_FIX.equals(key)) {
                    reload();
                    plog(Log.INFO, P + "远程配置变更 " + key + " probe=" + probe + " fix=" + fix);
                }
            };

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        plog(Log.INFO, P + "模块已加载 process=" + param.getProcessName());
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        String pkg = param.getPackageName();
        try {
            prefs = getRemotePreferences(Prefs.REMOTE_GROUP);
            if (prefs != null) {
                prefs.registerOnSharedPreferenceChangeListener(prefsListener);
            }
        } catch (Throwable t) {
            plog(Log.WARN, P + "远程配置不可用，使用默认值 " + t, t);
        }
        reload();
        plog(Log.INFO, P + "onPackageReady pkg=" + pkg
                + " probe=" + probe + " fix=" + fix);
        if (Prefs.SYSTEMUI_PACKAGE.equals(pkg)) {
            hookSystemUi(param.getClassLoader(), pkg);
        } else if (Prefs.APP_PACKAGE.equals(pkg)) {
            hookApp(param.getClassLoader(), pkg);
        }
    }

    private void reload() {
        SharedPreferences p = prefs;
        if (p == null) {
            return;
        }
        probe = p.getBoolean(Prefs.KEY_PROBE, Prefs.DEFAULT_PROBE);
        fix = p.getBoolean(Prefs.KEY_FIX, Prefs.DEFAULT_FIX);
    }

    // ------------------------------------------------------------------ 探针安装

    private void hookSystemUi(ClassLoader cl, String process) {
        // BackAnimationController：帧驱动分发核心
        String bac = "com.android.wm.shell.back.BackAnimationController";
        hookProbe(cl, bac, "onBackNavigationInfoReceived",
                types(cl, "android.window.BackNavigationInfo", "android.window.BackTouchTracker"),
                (chain, ret) -> "onBackNavigationInfoReceived info=" + chain.getArg(0));
        hookProbe(cl, bac, "onThresholdCrossed", types(cl),
                (chain, ret) -> "onThresholdCrossed");
        hookProbe(cl, bac, "onMove", types(cl, "int"),
                (chain, ret) -> "onMove swipeEdge=" + chain.getArg(0));
        hookProbe(cl, bac, "onGestureFinished", types(cl),
                (chain, ret) -> "onGestureFinished");
        hookProbe(cl, bac, "dispatchOnBackStarted",
                types(cl, "android.window.IOnBackInvokedCallback", "android.window.BackMotionEvent"),
                (chain, ret) -> "dispatchOnBackStarted cb=" + chain.getArg(0) + " event=" + chain.getArg(1));
        hookProbe(cl, bac, "dispatchOnBackProgressed",
                types(cl, "android.window.IOnBackInvokedCallback", "android.window.BackMotionEvent"),
                (chain, ret) -> "dispatchOnBackProgressed cb=" + chain.getArg(0) + " event=" + chain.getArg(1));
        hookProbe(cl, bac, "dispatchOnBackInvoked",
                types(cl, "android.window.IOnBackInvokedCallback"),
                (chain, ret) -> "dispatchOnBackInvoked cb=" + chain.getArg(0));
        hookProbe(cl, bac, "tryDispatchOnBackStarted",
                types(cl, "android.window.IOnBackInvokedCallback", "android.window.BackMotionEvent"),
                (chain, ret) -> "tryDispatchOnBackStarted cb=" + chain.getArg(0) + " event=" + chain.getArg(1));
        hookProbe(cl, bac, "tryPilferPointers", types(cl),
                (chain, ret) -> "tryPilferPointers");
        hookProbe(cl, bac, "setTriggerBack", types(cl, "boolean"),
                (chain, ret) -> "setTriggerBack trigger=" + chain.getArg(0));
        hookAppProgressAllowed(cl, bac);
        hookProbe(cl, bac, "shouldDispatchToAnimator", types(cl),
                (chain, ret) -> "shouldDispatchToAnimator -> " + ret);
        hookProbe(cl, bac, "shouldCancelBackNavigation",
                types(cl, "android.window.BackNavigationInfo"),
                (chain, ret) -> "shouldCancelBackNavigation -> " + ret);
        hookProbe(cl, bac, "onMotionEvent", types(cl, "float", "float", "int", "int", "int"),
                (chain, ret) -> "onMotionEvent x=" + chain.getArg(0) + " y=" + chain.getArg(1)
                        + " action=" + chain.getArg(2) + " swipeEdge=" + chain.getArg(3));
        plog(Log.INFO, P + "SystemUI hooks installed=" + hooks.size() + " process=" + process);
    }

    /**
     * 修复 hook：ColorOS 17 对 FlClash 这类只实现 OnBackAnimationCallback 的应用也会令
     * isAppProgressGenerationAllowed() 返回 true，导致 SystemUI 在 dispatchOnBackProgressed
     * 里跳过 onBackProgressed 且不劫持指针，应用只能收到 onBackStarted / onBackCancelled。
     * 打开修复开关后强制返回 false：SystemUI 会正常 pilfer 指针并向应用逐帧派发进度。
     */
    private void hookAppProgressAllowed(ClassLoader cl, String className) {
        String methodName = "isAppProgressGenerationAllowed";
        try {
            Class<?> c = Class.forName(className, false, cl);
            Method m = c.getDeclaredMethod(methodName);
            m.setAccessible(true);
            hooks.add(hook(m).intercept(chain -> {
                Object ret = chain.proceed();
                boolean orig = Boolean.TRUE.equals(ret);
                if (probe) {
                    plog(Log.INFO, P + "BackAnimationController.isAppProgressGenerationAllowed -> " + ret);
                }
                if (fix && orig) {
                    plog(Log.INFO, P + "FIX isAppProgressGenerationAllowed true -> false");
                    return Boolean.FALSE;
                }
                return ret;
            }));
        } catch (Throwable t) {
            plog(Log.ERROR, P + "hook 失败 " + className + "." + methodName + ": " + t, t);
        }
    }

    private void hookApp(ClassLoader cl, String process) {
        // 应用进程侧：framework 的 IOnBackInvokedCallback 包装器与进度动画器
        String wrapper = "android.window.WindowOnBackInvokedDispatcher$OnBackInvokedCallbackWrapper";
        hookProbe(cl, wrapper, "onBackStarted", types(cl, "android.window.BackMotionEvent"),
                (chain, ret) -> "app wrapper.onBackStarted event=" + chain.getArg(0));
        hookProbe(cl, wrapper, "onBackProgressed", types(cl, "android.window.BackMotionEvent"),
                (chain, ret) -> "app wrapper.onBackProgressed event=" + chain.getArg(0));
        hookProbe(cl, wrapper, "onBackCancelled", types(cl),
                (chain, ret) -> "app wrapper.onBackCancelled");
        hookProbe(cl, wrapper, "onBackInvoked", types(cl),
                (chain, ret) -> "app wrapper.onBackInvoked");
        hookProbe(cl, wrapper, "setTriggerBack", types(cl, "boolean"),
                (chain, ret) -> "app wrapper.setTriggerBack " + chain.getArg(0));
        String bpa = "android.window.BackProgressAnimator";
        hookProbe(cl, bpa, "onBackStarted",
                types(cl, "android.window.BackMotionEvent", "android.window.BackProgressAnimator$ProgressCallback", "android.window.OnBackAnimationCallback"),
                (chain, ret) -> "app BackProgressAnimator.onBackStarted event=" + chain.getArg(0) + " cb=" + chain.getArg(2));
        hookProbe(cl, bpa, "onBackProgressed", types(cl, "android.window.BackMotionEvent"),
                (chain, ret) -> "app BackProgressAnimator.onBackProgressed event=" + chain.getArg(0));
        hookProbe(cl, bpa, "onBackCancelled", types(cl, "java.lang.Runnable"),
                (chain, ret) -> "app BackProgressAnimator.onBackCancelled");
        String dispatcher = "android.window.WindowOnBackInvokedDispatcher";
        hookProbe(cl, dispatcher, "onBackStarted",
                types(cl, "android.window.OnBackInvokedCallback", "android.window.BackEvent", "boolean"),
                (chain, ret) -> "dispatcher.onBackStarted cb=" + chain.getArg(0) + " event=" + chain.getArg(1) + " observerOnly=" + chain.getArg(2));
        hookProbe(cl, dispatcher, "onBackInvoked", types(cl, "android.window.OnBackInvokedCallback"),
                (chain, ret) -> "dispatcher.onBackInvoked cb=" + chain.getArg(0));
        hookFlutterCallbackProbe(cl);
        plog(Log.INFO, P + "App hooks installed=" + hooks.size() + " process=" + process);
    }

    /**
     * FlClash 0.9.7（Flutter）的 OnBackAnimationCallback 实现类在 dex 中为默认包的 g60
     * （jadx 反编译文件显示为 defpackage.g60，但运行时类名是 "g60"）。
     * 仅加探针，确认 framework 的 BackProgressAnimator 是否把进度送到 Flutter 的回调。
     */
    private void hookFlutterCallbackProbe(ClassLoader cl) {
        String name = "g60";
        try {
            Class.forName(name, false, cl);
        } catch (Throwable t) {
            plog(Log.INFO, P + "Flutter callback probe skipped (" + name + " not found)");
            return;
        }
        hookProbe(cl, name, "onBackStarted", types(cl, "android.window.BackEvent"),
                (chain, ret) -> "flutter g60.onBackStarted event=" + chain.getArg(0));
        hookProbe(cl, name, "onBackProgressed", types(cl, "android.window.BackEvent"),
                (chain, ret) -> "flutter g60.onBackProgressed event=" + chain.getArg(0));
        hookProbe(cl, name, "onBackInvoked", types(cl),
                (chain, ret) -> "flutter g60.onBackInvoked");
        hookProbe(cl, name, "onBackCancelled", types(cl),
                (chain, ret) -> "flutter g60.onBackCancelled");
        plog(Log.INFO, P + "Flutter callback hooks installed: " + name);
    }

    private static Class<?>[] types(ClassLoader cl, String... names) {
        Class<?>[] out = new Class<?>[names.length];
        for (int i = 0; i < names.length; i++) {
            String n = names[i];
            switch (n) {
                case "int": out[i] = int.class; break;
                case "float": out[i] = float.class; break;
                case "boolean": out[i] = boolean.class; break;
                default:
                    try {
                        out[i] = Class.forName(n, false, cl);
                    } catch (Throwable t) {
                        throw new IllegalStateException("找不到参数类型 " + n, t);
                    }
            }
        }
        return out;
    }

    private interface Describer {
        String describe(XposedInterface.Chain chain, Object result);
    }

    /** 只读探针 hook：进入前不做任何修改，调用原方法后记录返回值；若原方法抛异常也记录。 */
    private void hookProbe(ClassLoader cl, String className, String methodName, Class<?>[] parameterTypes, Describer describer) {
        String label = className.substring(className.lastIndexOf('.') + 1) + "." + methodName;
        try {
            Class<?> c = Class.forName(className, false, cl);
            Method m = c.getDeclaredMethod(methodName, parameterTypes);
            m.setAccessible(true);
            XposedInterface.HookHandle handle = hook(m).intercept(chain -> {
                if (!probe) {
                    return chain.proceed();
                }
                String enter = null;
                try {
                    enter = describer.describe(chain, "<enter>");
                    plog(Log.INFO, P + label + " → " + enter);
                } catch (Throwable ignored) {
                }
                try {
                    Object ret = chain.proceed();
                    try {
                        if (fix && enter != null) {
                            plog(Log.INFO, P + label + " ← " + describer.describe(chain, ret));
                        } else if (enter != null) {
                            plog(Log.INFO, P + label + " ← " + describer.describe(chain, ret));
                        }
                    } catch (Throwable ignored) {
                    }
                    return ret;
                } catch (Throwable t) {
                    plog(Log.WARN, P + label + " threw " + t, t);
                    throw t;
                }
            });
            hooks.add(handle);
        } catch (Throwable t) {
            plog(Log.ERROR, P + "hook 失败 " + className + "." + methodName + ": " + t, t);
        }
    }
}