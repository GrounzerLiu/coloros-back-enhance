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
 * LSPosed 入口，按包名分别安装两类 hook。
 *
 * <p>SystemUI 进程（com.android.systemui）：ColorOS 17 对实现了 OnBackAnimationCallback
 * 的应用也会令 BackAnimationController.isAppProgressGenerationAllowed() 返回 true，
 * 导致 SystemUI 跳过 onBackProgressed 派发且不接管触摸指针。修复开关打开后把
 * true 改成 false，让 SystemUI 重新逐帧派发进度。</p>
 *
 * <p>哔哩哔哩进程（tv.danmaku.bili，实验）：B 站清单里 enableOnBackInvokedCallback="false"，
 * 框架认为该应用不请求预测性返回，androidx 注册的回调会被拒收。开关打开后把
 * WindowOnBackInvokedDispatcher.isOnBackInvokedCallbackEnabled 的各重载强制为 true。</p>
 *
 * <p>所有初始化、配置读取和反射步骤都做了异常隔离，任何一步失败只记录日志，
 * 不影响宿主自身行为。</p>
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
    private volatile boolean fix = Prefs.DEFAULT_FIX;
    private volatile boolean bili = Prefs.DEFAULT_BILI;
    private volatile boolean loggedBiliForce;
    private volatile boolean biliSeamlessOff = Prefs.DEFAULT_BILI_SEAMLESS_OFF;
    private volatile boolean loggedSeamless;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
            (sp, key) -> {
                try {
                    if (key == null || Prefs.KEY_FIX.equals(key) || Prefs.KEY_BILI.equals(key)
                            || Prefs.KEY_BILI_SEAMLESS_OFF.equals(key)) {
                        reload();
                        plog(Log.INFO, P + "远程配置变更 " + key + " fix=" + fix + " bili=" + bili
                                + " seamlessOff=" + biliSeamlessOff);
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
            boolean isSystemUi = Prefs.SYSTEMUI_PACKAGE.equals(pkg);
            boolean isBili = Prefs.BILI_PACKAGE.equals(pkg);
            if (!isSystemUi && !isBili) {
                plog(Log.INFO, P + "跳过无关进程 pkg=" + pkg);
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
                plog(Log.INFO, P + "onPackageReady pkg=" + pkg + " fix=" + fix + " bili=" + bili);
                if (!hooked) {
                    hooked = true;
                    if (isSystemUi) {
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

    private void reload() {
        SharedPreferences p = prefs;
        if (p == null) {
            return;
        }
        try {
            fix = p.getBoolean(Prefs.KEY_FIX, Prefs.DEFAULT_FIX);
        } catch (Throwable t) {
            plog(Log.WARN, P + "读取远程配置 fix 失败，沿用当前值: " + t, t);
        }
        try {
            bili = p.getBoolean(Prefs.KEY_BILI, Prefs.DEFAULT_BILI);
        } catch (Throwable t) {
            plog(Log.WARN, P + "读取远程配置 bili 失败，沿用当前值: " + t, t);
        }
        try {
            biliSeamlessOff = p.getBoolean(Prefs.KEY_BILI_SEAMLESS_OFF, Prefs.DEFAULT_BILI_SEAMLESS_OFF);
        } catch (Throwable t) {
            plog(Log.WARN, P + "读取远程配置 seamlessOff 失败，沿用当前值: " + t, t);
        }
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
                if (fix && orig) {
                    plog(Log.INFO, P + "FIX isAppProgressGenerationAllowed true -> false");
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
     * 判定 ViewSeamless，"disable predictive back anim and inject key event"，
     * 视频详情页因此没有跟手动画。拦掉这个入口后不再登记无缝过渡，返回手势重新走预测性返回。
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
                if (!bili || !biliSeamlessOff) {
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
                if (!bili) {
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
