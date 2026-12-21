package io.github.grounzerliu.colorosbackenhance;

/** 设置仓库与 Hook 侧共用的常量。 */
public final class Prefs {
    public static final String REMOTE_GROUP = "coloros_back_enhance";
    /** 修复开关：强制 isAppProgressGenerationAllowed 返回 false，恢复向应用派发进度。 */
    public static final String KEY_FIX = "fix_enabled";

    public static final boolean DEFAULT_FIX = false;

    public static final String SYSTEMUI_PACKAGE = "com.android.systemui";

    private Prefs() {
    }
}
