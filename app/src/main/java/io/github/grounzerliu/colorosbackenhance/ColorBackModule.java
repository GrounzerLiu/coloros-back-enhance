package io.github.grounzerliu.colorosbackenhance;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.util.Log;

import androidx.annotation.Keep;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * LSPosed 入口：按当前进程包名安装该应用的 hook，并按 RemotePreferences 里的按应用配置决定是否生效。
 *
 * <p>SystemUI（com.android.systemui）：ColorOS 17 对实现了 OnBackAnimationCallback 的应用也会令
 * BackAnimationController.isAppProgressGenerationAllowed() 返回 true，导致 SystemUI 跳过
 * onBackProgressed 派发且不接管触摸指针；hook 开关打开后把 true 改成 false。</p>
 *
 * <p>哔哩哔哩（tv.danmaku.bili）：B 站清单关闭了 enableOnBackInvokedCallback，框架会拒收它注册的回调；
 * hook 开关打开后把 WindowOnBackInvokedDispatcher.isOnBackInvokedCallbackEnabled 的各重载强制为 true。
 * 另有 ViewSeamless 拦截，避免视频详情页被系统判定为无缝过渡而禁用预测返回动画。</p>
 */
@Keep
public class ColorBackModule extends XposedModule {
    private static final String LOG_TAG = "ColorBackProbe";
    private static final String P = "ColorBackProbe: ";
    private static final String WOBID_CLASS = "android.window.WindowOnBackInvokedDispatcher";

    private static void plog(int level, String message) {
        plog(level, message, null);
    }

    private static void plog(int level, String message, Throwable t) {
        try {
            Log.println(level, LOG_TAG, message
                    + (t == null ? "" : " | " + t.getClass().getSimpleName() + ": " + t.getMessage()));
        } catch (Throwable ignored) {
        }
    }

    private final Object initLock = new Object();
    private final List<XposedInterface.HookHandle> hooks =
            Collections.synchronizedList(new ArrayList<>());

    private boolean initialized;
    private boolean hooked;
    private SharedPreferences prefs;
    private volatile String targetPkg;
    private volatile boolean appEnabled;
    private volatile boolean fix = Prefs.DEFAULT_FIX;
    private volatile boolean bili = Prefs.DEFAULT_BILI;
    private volatile boolean biliSeamlessOff = Prefs.DEFAULT_BILI_SEAMLESS_OFF;
    private volatile boolean loggedFix;
    private volatile boolean loggedBiliForce;
    private volatile boolean loggedSeamless;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
            (sp, key) -> {
                try {
                    reload();
                    plog(Log.INFO, P + "远程配置变更 key=" + key + " " + state());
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
            if (ModuleCatalog.find(pkg) == null) {
                plog(Log.INFO, P + "跳过无关进程 pkg=" + pkg);
                return;
            }
            targetPkg = pkg;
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
                plog(Log.INFO, P + "onPackageReady pkg=" + pkg + " " + state());
                if (!hooked) {
                    hooked = true;
                    if (Prefs.SYSTEMUI_PACKAGE.equals(pkg)) {
                        try {
                            hookSystemUi(param.getClassLoader());
                        } catch (Throwable t) {
                            plog(Log.ERROR, P + "hookSystemUi 异常: " + t, t);
                        }
                    } else {
                        try {
                            hookBili(param.getClassLoader());
                        } catch (Throwable t) {
                            plog(Log.ERROR, P + "hookBili 异常: " + t, t);
                        }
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

    private String state() {
        return "app=" + appEnabled + " fix=" + fix + " bili=" + bili
                + " seamlessOff=" + biliSeamlessOff;
    }

    private void reload() {
        SharedPreferences p = prefs;
        String pkg = targetPkg;
        if (p == null || pkg == null) {
            return;
        }
        appEnabled = readWithLegacy(p, Prefs.keyAppEnabled(pkg),
                ModuleCatalog.legacyMasterKey(pkg), ModuleCatalog.defaultAppEnabled(pkg), "app");
        if (Prefs.SYSTEMUI_PACKAGE.equals(pkg)) {
            fix = readWithLegacy(p, Prefs.keyHook(pkg, ModuleCatalog.HOOK_PROGRESS_DISPATCH),
                    Prefs.KEY_FIX, ModuleCatalog.defaultHookEnabled(pkg, ModuleCatalog.HOOK_PROGRESS_DISPATCH),
                    "progress");
        } else if (Prefs.BILI_PACKAGE.equals(pkg)) {
            bili = readWithLegacy(p, Prefs.keyHook(pkg, ModuleCatalog.HOOK_FORCE_PREDICTIVE),
                    Prefs.KEY_BILI, ModuleCatalog.defaultHookEnabled(pkg, ModuleCatalog.HOOK_FORCE_PREDICTIVE),
                    "forcePredictive");
            biliSeamlessOff = readWithLegacy(p, Prefs.keyHook(pkg, ModuleCatalog.HOOK_SEAMLESS_OFF),
                    Prefs.KEY_BILI_SEAMLESS_OFF,
                    ModuleCatalog.defaultHookEnabled(pkg, ModuleCatalog.HOOK_SEAMLESS_OFF), "seamlessOff");
        }
    }

    private static boolean readWithLegacy(SharedPreferences p, String key, String legacyKey,
            boolean def, String label) {
        try {
            if (p.contains(key)) {
                return p.getBoolean(key, def);
            }
        } catch (Throwable t) {
            plog(Log.WARN, P + "读取配置 " + label + " 失败: " + t, t);
        }
        if (legacyKey != null) {
            try {
                return p.getBoolean(legacyKey, def);
            } catch (Throwable t) {
                plog(Log.WARN, P + "读取旧配置 " + label + " 失败: " + t, t);
            }
        }
        return def;
    }

    private void hookSystemUi(ClassLoader cl) {
        String bac = "com.android.wm.shell.back.BackAnimationController";
        try {
            Class<?> c = Class.forName(bac, false, cl);
            Method m = c.getDeclaredMethod("isAppProgressGenerationAllowed");
            m.setAccessible(true);
            hooks.add(hook(m).intercept(chain -> {
                Object ret = chain.proceed();
                boolean orig = Boolean.TRUE.equals(ret);
                if (appEnabled && fix && orig) {
                    if (!loggedFix) {
                        loggedFix = true;
                        plog(Log.INFO, P + "FIX isAppProgressGenerationAllowed true -> false");
                    }
                    return Boolean.FALSE;
                }
                return ret;
            }));
            plog(Log.INFO, P + "SystemUI fix hook installed");
        } catch (Throwable t) {
            plog(Log.ERROR, P + "hook 失败 " + bac + ".isAppProgressGenerationAllowed: " + t, t);
        }
    }

    private void hookBili(ClassLoader cl) {
        try {
            Class<?> c = Class.forName(WOBID_CLASS, false, cl);
            int installed = 0;
            installed += hookBiliOverload(c, new Class<?>[]{Context.class});
            installed += hookBiliOverload(c, new Class<?>[]{
                    ActivityInfo.class, ApplicationInfo.class, Supplier.class});
            installed += hookBiliOverload(c, new Class<?>[]{
                    ActivityInfo.class, ApplicationInfo.class, Supplier.class, Context.class});
            if (installed == 0) {
                plog(Log.ERROR, P + "BILI 未匹配到任何 isOnBackInvokedCallbackEnabled 重载");
            } else {
                plog(Log.INFO, P + "BILI flag hooks installed: " + installed);
            }
        } catch (Throwable t) {
            plog(Log.ERROR, P + "hookBili 失败 " + WOBID_CLASS + ": " + t, t);
        }
        hookBiliSeamless(cl);
    }

    /**
     * 关闭哔哩哔哩的 ViewSeamless 无缝过渡。OPPO 会给白名单三方应用自动登记共享元素动画：
     * 点击封面时 OplusViewSeamlessRemoteManager.hookPerformClick 会把 view_seamless_open
     * 写进启动 Intent；system_server 的 OplusPredictiveBackAnimController 看到该标记就
     * 判定 ViewSeamless，禁用预测性返回动画并改为按键注入。拦掉这个入口后不再登记无缝过渡。
     */
    private void hookBiliSeamless(ClassLoader cl) {
        String cls = "android.app.viewseamless.OplusViewSeamlessRemoteManager";
        try {
            Class<?> c = Class.forName(cls, false, cl);
            Method target = null;
            for (Method m : c.getDeclaredMethods()) {
                if ("hookPerformClick".equals(m.getName()) && m.getParameterTypes().length == 1) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                plog(Log.WARN, P + "BILI 未找到 " + cls + ".hookPerformClick(View)");
                return;
            }
            target.setAccessible(true);
            hooks.add(hook(target).intercept(chain -> {
                if (!appEnabled || !biliSeamlessOff) {
                    return chain.proceed();
                }
                if (!loggedSeamless) {
                    loggedSeamless = true;
                    plog(Log.INFO, P + "BILI 已拦截 ViewSeamless 无缝过渡登记");
                }
                return null;
            }));
            plog(Log.INFO, P + "BILI seamless hook installed");
        } catch (ClassNotFoundException e) {
            plog(Log.WARN, P + "BILI 无 ViewSeamless 入口（非 OPPO 机型？）: " + e);
        } catch (Throwable t) {
            plog(Log.ERROR, P + "hookBiliSeamless 失败: " + t, t);
        }
    }

    private int hookBiliOverload(Class<?> c, Class<?>[] params) {
        try {
            Method m = c.getDeclaredMethod("isOnBackInvokedCallbackEnabled", params);
            m.setAccessible(true);
            hooks.add(hook(m).intercept(chain -> {
                if (!appEnabled || !bili) {
                    return chain.proceed();
                }
                Object orig = chain.proceed();
                if (!loggedBiliForce) {
                    loggedBiliForce = true;
                    plog(Log.INFO, P + "BILI flag orig=" + orig + " -> true (" + describe(params) + ")");
                }
                return Boolean.TRUE;
            }));
            return 1;
        } catch (NoSuchMethodException e) {
            plog(Log.WARN, P + "BILI 无重载 isOnBackInvokedCallbackEnabled(" + describe(params) + ")");
            return 0;
        } catch (Throwable t) {
            plog(Log.WARN, P + "BILI hook 重载失败(" + describe(params) + "): " + t, t);
            return 0;
        }
    }

    private static String describe(Class<?>[] params) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < params.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(params[i].getSimpleName());
        }
        return sb.toString();
    }
}