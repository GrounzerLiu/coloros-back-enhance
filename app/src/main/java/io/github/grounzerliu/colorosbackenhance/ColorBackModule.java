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
 * <p>ColorOS 17 对实现了 OnBackAnimationCallback 的应用也会令
 * BackAnimationController.isAppProgressGenerationAllowed() 返回 true，
 * 导致 SystemUI 跳过 onBackProgressed 派发且不接管触摸指针。修复开关打开后把
 * true 改成 false，让 SystemUI 重新逐帧派发进度。</p>
 *
 * <p>只安装这一处 hook。所有初始化、配置读取和反射步骤都做了异常隔离，
 * 任何一步失败只记录日志，不影响 SystemUI 自身行为。</p>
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
    private volatile boolean fix = Prefs.DEFAULT_FIX;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
            (sp, key) -> {
                try {
                    if (key == null || Prefs.KEY_FIX.equals(key)) {
                        reload();
                        plog(Log.INFO, P + "远程配置变更 " + key + " fix=" + fix);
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
                plog(Log.INFO, P + "onPackageReady pkg=" + pkg + " fix=" + fix);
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
            fix = p.getBoolean(Prefs.KEY_FIX, Prefs.DEFAULT_FIX);
        } catch (Throwable t) {
            plog(Log.WARN, P + "读取远程配置失败，沿用当前值: " + t, t);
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
}
