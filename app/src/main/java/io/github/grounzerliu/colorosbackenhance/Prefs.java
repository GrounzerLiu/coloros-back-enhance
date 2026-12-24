package io.github.grounzerliu.colorosbackenhance;

/** 设置仓库与 Hook 侧共用的常量与键名。 */
public final class Prefs {
    public static final String REMOTE_GROUP = "coloros_back_enhance";

    // 旧版（v0.2–v0.4）单开关键名：保留用于配置迁移和旧版模块兼容镜像。
    public static final String KEY_FIX = "fix_enabled";
    public static final String KEY_BILI = "bili_enabled";
    public static final String KEY_BILI_SEAMLESS_OFF = "bili_seamless_off";

    public static final boolean DEFAULT_FIX = false;
    public static final boolean DEFAULT_BILI = false;
    public static final boolean DEFAULT_BILI_SEAMLESS_OFF = true;

    public static final String SYSTEMUI_PACKAGE = "com.android.systemui";
    public static final String BILI_PACKAGE = "tv.danmaku.bili";

    /** 按应用配置：app.<pkg>.enabled 为总开关，app.<pkg>.hook.<hookId> 为单项 hook。 */
    public static final String APP_KEY_PREFIX = "app.";
    public static final String HOOK_KEY_MARK = ".hook.";

    public static String keyAppEnabled(String pkg) {
        return APP_KEY_PREFIX + pkg + ".enabled";
    }

    public static String keyHook(String pkg, String hookId) {
        return APP_KEY_PREFIX + pkg + HOOK_KEY_MARK + hookId;
    }

    /** 是否为按应用配置键（用于推送/拉取与监听过滤）。 */
    public static boolean isAppKey(String key) {
        return key != null && key.startsWith(APP_KEY_PREFIX);
    }

    private Prefs() {
    }
}
