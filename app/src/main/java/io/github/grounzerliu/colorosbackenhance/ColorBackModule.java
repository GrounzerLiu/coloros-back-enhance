package io.github.grounzerliu.colorosbackenhance;

import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.Keep;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * LSPosed 入口，只作用于 SystemUI 进程（com.android.systemui）。
 *
 * <p>修复：ColorOS 17 对实现了 OnBackAnimationCallback 的应用也会令
 * BackAnimationController.isAppProgressGenerationAllowed() 返回 true，
 * 导致 SystemUI 跳过 onBackProgressed 派发且不劫持指针。修复开关打开后把
 * true 改成 false，让 SystemUI 重新逐帧派发进度。其余 hook 均为只读诊断探针。</p>
 *
 * <p>所有安装步骤、配置读取和探针描述都做了异常隔离，任何一步失败只记录日志，
 * 不影响 SystemUI 自身行为，也不让异常逃出 LSPosed 入口。</p>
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

    private final Object initLock = new Object();
    private final List<XposedInterface.HookHandle> hooks =
            Collections.synchronizedList(new ArrayList<>());
    private boolean initialized;
    private boolean hooked;
    private SharedPreferences prefs;
    private volatile boolean probe = Prefs.DEFAULT_PROBE;
    private volatile boolean fix = Prefs.DEFAULT_FIX;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
            (sp, key) -> {
                try {
                    if (key == null || Prefs.KEY_PROBE.equals(key) || Prefs.KEY_FIX.equals(key)) {
                        reload();
                        plog(Log.INFO, P + "远程配置变更 " + key + " probe=" + probe + " fix=" + fix);
                    }
                } catch (Throwable t) {
                    try {
                        plog(Log.WARN, P + "处理配置变更异常: " + t, t);
                    } catch (Throwable ignored) {
                    }
                }
            };

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        try {
            plog(Log.INFO, P + "模块已加载 process="
                    + (param == null ? "null" : param.getProcessName()));
        } catch (Throwable t) {
            try {
                plog(Log.WARN, P + "onModuleLoaded 异常: " + t, t);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        try {
            String pkg = param == null ? null : param.getPackageName();
            if (!Prefs.SYSTEMUI_PACKAGE.equals(pkg)) {
                plog(Log.INFO, P + "跳过非 SystemUI 进程 pkg=" + pkg);
                return;
            }
            synchronized (initLock) {
                if (!initialized) {
                    initialized = true;
                    try {
                        SharedPreferences p = getRemotePreferences(Prefs.REMOTE_GROUP);
                        if (p == null) {
                            plog(Log.WARN, P + "远程配置为空，使用默认值");
                        } else {
                            prefs = p;
                            p.registerOnSharedPreferenceChangeListener(prefsListener);
                        }
                    } catch (Throwable t) {
                        plog(Log.WARN, P + "远程配置不可用，使用默认值: " + t, t);
                    }
                }
                reload();
                plog(Log.INFO, P + "onPackageReady pkg=" + pkg
                        + " probe=" + probe + " fix=" + fix);
                if (!hooked) {
                    hooked = true;
                    try {
                        hookSystemUi(param.getClassLoader());
                    } catch (Throwable t) {
                        plog(Log.ERROR, P + "hookSystemUi 异常: " + t, t);
                    }
                }
            }
        } catch (Throwable t) {
            try {
                plog(Log.ERROR, P + "onPackageReady 异常: " + t, t);
            } catch (Throwable ignored) {
            }
        }
    }

    private void reload() {
        SharedPreferences p = prefs;
        if (p == null) {
            return;
        }
        try {
            boolean newProbe = p.getBoolean(Prefs.KEY_PROBE, Prefs.DEFAULT_PROBE);
            boolean newFix = p.getBoolean(Prefs.KEY_FIX, Prefs.DEFAULT_FIX);
            probe = newProbe;
            fix = newFix;
        } catch (Throwable t) {
            plog(Log.WARN, P + "读取远程配置失败，沿用当前值: " + t, t);
        }
    }

    // ------------------------------------------------------------------ hook 安装

    private void hookSystemUi(ClassLoader cl) {
        String bac = "com.android.wm.shell.back.BackAnimationController";

        // 先安装修复 hook：诊断探针缺失或方法签名变化都不应影响修复本身。
        hookAppProgressAllowed(cl, bac);

        hookProbe(cl, bac, "onBackNavigationInfoReceived",
                (chain, ret) -> "onBackNavigationInfoReceived info=" + chain.getArg(0),
                "android.window.BackNavigationInfo", "android.window.BackTouchTracker");
        hookProbe(cl, bac, "onThresholdCrossed",
                (chain, ret) -> "onThresholdCrossed");
        hookProbe(cl, bac, "onMove",
                (chain, ret) -> "onMove swipeEdge=" + chain.getArg(0),
                "int");
        hookProbe(cl, bac, "onGestureFinished",
                (chain, ret) -> "onGestureFinished");
        hookProbe(cl, bac, "dispatchOnBackStarted",
                (chain, ret) -> "dispatchOnBackStarted cb=" + chain.getArg(0) + " event=" + chain.getArg(1),
                "android.window.IOnBackInvokedCallback", "android.window.BackMotionEvent");
        hookProbe(cl, bac, "dispatchOnBackProgressed",
                (chain, ret) -> "dispatchOnBackProgressed cb=" + chain.getArg(0) + " event=" + chain.getArg(1),
                "android.window.IOnBackInvokedCallback", "android.window.BackMotionEvent");
        hookProbe(cl, bac, "dispatchOnBackInvoked",
                (chain, ret) -> "dispatchOnBackInvoked cb=" + chain.getArg(0),
                "android.window.IOnBackInvokedCallback");
        hookProbe(cl, bac, "tryDispatchOnBackStarted",
                (chain, ret) -> "tryDispatchOnBackStarted cb=" + chain.getArg(0) + " event=" + chain.getArg(1),
                "android.window.IOnBackInvokedCallback", "android.window.BackMotionEvent");
        hookProbe(cl, bac, "tryPilferPointers",
                (chain, ret) -> "tryPilferPointers");
        hookProbe(cl, bac, "setTriggerBack",
                (chain, ret) -> "setTriggerBack trigger=" + chain.getArg(0),
                "boolean");
        hookProbe(cl, bac, "shouldDispatchToAnimator",
                (chain, ret) -> "shouldDispatchToAnimator -> " + ret);
        hookProbe(cl, bac, "shouldCancelBackNavigation",
                (chain, ret) -> "shouldCancelBackNavigation -> " + ret,
                "android.window.BackNavigationInfo");
        hookProbe(cl, bac, "onMotionEvent",
                (chain, ret) -> "onMotionEvent x=" + chain.getArg(0) + " y=" + chain.getArg(1)
                        + " action=" + chain.getArg(2) + " swipeEdge=" + chain.getArg(3),
                "float", "float", "int", "int", "int");
        plog(Log.INFO, P + "SystemUI hooks installed=" + hooks.size());
    }

    /**
     * 修复 hook：fix 打开时把 isAppProgressGenerationAllowed() 的 true 改为 false。
     * false 时 SystemUI 会 pilfer 指针并向应用逐帧派发 onBackProgressed。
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

    private static Class<?>[] resolveTypes(ClassLoader cl, String... names) {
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
                        plog(Log.WARN, P + "缺少参数类型 " + n + "，跳过该探针: " + t);
                        return null;
                    }
            }
        }
        return out;
    }

    private interface Describer {
        String describe(XposedInterface.Chain chain, Object result);
    }

    /**
     * 只读探针 hook：probe 关闭时直接调用原方法；打开时进入前、返回后各记录一行，
     * 原方法抛出的异常会原样重抛（不改变原行为）。安装失败只记日志并继续下一个探针。
     */
    private void hookProbe(ClassLoader cl, String className, String methodName,
                           Describer describer, String... parameterTypeNames) {
        String label = className.substring(className.lastIndexOf('.') + 1) + "." + methodName;
        try {
            Class<?> c = Class.forName(className, false, cl);
            Class<?>[] parameterTypes = resolveTypes(cl, parameterTypeNames);
            if (parameterTypes == null) {
                return;
            }
            Method m = c.getDeclaredMethod(methodName, parameterTypes);
            m.setAccessible(true);
            XposedInterface.HookHandle handle = hook(m).intercept(chain -> {
                if (!probe) {
                    return chain.proceed();
                }
                String enter = null;
                try {
                    enter = describer.describe(chain, "<enter>");
                    if (enter != null) {
                        plog(Log.INFO, P + label + " → " + enter);
                    }
                } catch (Throwable ignored) {
                    enter = null;
                }
                try {
                    Object ret = chain.proceed();
                    if (enter != null) {
                        try {
                            plog(Log.INFO, P + label + " ← " + describer.describe(chain, ret));
                        } catch (Throwable ignored) {
                        }
                    }
                    return ret;
                } catch (Throwable t) {
                    try {
                        plog(Log.WARN, P + label + " threw " + t, t);
                    } catch (Throwable ignored) {
                    }
                    throw t;
                }
            });
            hooks.add(handle);
        } catch (Throwable t) {
            plog(Log.ERROR, P + "hook 失败 " + className + "." + methodName + ": " + t, t);
        }
    }
}
