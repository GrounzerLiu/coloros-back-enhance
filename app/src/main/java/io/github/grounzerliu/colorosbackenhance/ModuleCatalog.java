package io.github.grounzerliu.colorosbackenhance;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 受支持应用与 hook 的静态目录。UI 的列表/详情页、设置仓库与注入模块都从这里取规格，
 * 新增受支持应用时只需在这里加一条规格并在 ColorBackModule 里加对应 hook。
 */
public final class ModuleCatalog {
    /** SystemUI 侧：强制 isAppProgressGenerationAllowed 返回 false，恢复逐帧进度派发。 */
    public static final String HOOK_PROGRESS_DISPATCH = "progress_dispatch";
    /** B站：强制 isOnBackInvokedCallbackEnabled 返回 true，让内置预测性返回生效。 */
    public static final String HOOK_FORCE_PREDICTIVE = "force_predictive";
    /** B站：拦掉 ViewSeamless 无缝过渡登记，拿回视频详情页的跟手动画。 */
    public static final String HOOK_SEAMLESS_OFF = "seamless_off";

    public static final class HookSpec {
        public final String id;
        public final boolean defaultOn;

        HookSpec(String id, boolean defaultOn) {
            this.id = id;
            this.defaultOn = defaultOn;
        }
    }

    public static final class AppSpec {
        public final String pkg;
        public final String fallbackName;
        /** 模块适配（实测通过）的应用版本名。 */
        public final String testedVersionName;
        /** 应用 versionCode；无意义时用 -1。 */
        public final long testedVersionCode;
        /** 系统应用用系统构建前缀判断版本；无此判断时用 null。 */
        public final String testedBuildPrefix;
        public final List<HookSpec> hooks;

        AppSpec(String pkg, String fallbackName, String testedVersionName,
                long testedVersionCode, String testedBuildPrefix, HookSpec... hooks) {
            this.pkg = pkg;
            this.fallbackName = fallbackName;
            this.testedVersionName = testedVersionName;
            this.testedVersionCode = testedVersionCode;
            this.testedBuildPrefix = testedBuildPrefix;
            List<HookSpec> list = new ArrayList<>();
            Collections.addAll(list, hooks);
            this.hooks = Collections.unmodifiableList(list);
        }

        public HookSpec hook(String hookId) {
            for (HookSpec h : hooks) {
                if (h.id.equals(hookId)) {
                    return h;
                }
            }
            return null;
        }
    }

    public static final AppSpec SYSTEMUI = new AppSpec(
            Prefs.SYSTEMUI_PACKAGE, "系统界面",
            "17.99.02.1020", -1L, "PLQ110_17.0.2.300",
            new HookSpec(HOOK_PROGRESS_DISPATCH, Prefs.DEFAULT_FIX));

    public static final AppSpec BILI = new AppSpec(
            Prefs.BILI_PACKAGE, "哔哩哔哩",
            "9.25.0", 9250300L, null,
            new HookSpec(HOOK_FORCE_PREDICTIVE, Prefs.DEFAULT_BILI),
            new HookSpec(HOOK_SEAMLESS_OFF, Prefs.DEFAULT_BILI_SEAMLESS_OFF));

    public static final List<AppSpec> APPS =
            Collections.unmodifiableList(java.util.Arrays.asList(SYSTEMUI, BILI));

    public static AppSpec find(String pkg) {
        for (AppSpec a : APPS) {
            if (a.pkg.equals(pkg)) {
                return a;
            }
        }
        return null;
    }

    public static boolean defaultAppEnabled(String pkg) {
        return false;
    }

    public static boolean defaultHookEnabled(String pkg, String hookId) {
        AppSpec app = find(pkg);
        if (app == null) {
            return false;
        }
        HookSpec h = app.hook(hookId);
        return h != null && h.defaultOn;
    }

    /** 旧版总开关键名（v0.2–v0.4），用于模块侧在远程还没有按应用键时的兼容回退。 */
    public static String legacyMasterKey(String pkg) {
        if (Prefs.SYSTEMUI_PACKAGE.equals(pkg)) {
            return Prefs.KEY_FIX;
        }
        if (Prefs.BILI_PACKAGE.equals(pkg)) {
            return Prefs.KEY_BILI;
        }
        return null;
    }

    /** 旧版单项 hook 键名；没有对应旧键时返回 null。 */
    public static String legacyHookKey(String pkg, String hookId) {
        if (Prefs.SYSTEMUI_PACKAGE.equals(pkg) && HOOK_PROGRESS_DISPATCH.equals(hookId)) {
            return Prefs.KEY_FIX;
        }
        if (Prefs.BILI_PACKAGE.equals(pkg) && HOOK_FORCE_PREDICTIVE.equals(hookId)) {
            return Prefs.KEY_BILI;
        }
        if (Prefs.BILI_PACKAGE.equals(pkg) && HOOK_SEAMLESS_OFF.equals(hookId)) {
            return Prefs.KEY_BILI_SEAMLESS_OFF;
        }
        return null;
    }

    private ModuleCatalog() {
    }
}