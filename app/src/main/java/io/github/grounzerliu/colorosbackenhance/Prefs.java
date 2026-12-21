package io.github.grounzerliu.colorosbackenhance;

/** 设置页与 Hook 侧共用的常量。 */
public final class Prefs {
    public static final String REMOTE_GROUP = "coloros_back_enhance";
    /** 运行时诊断日志：在 SystemUI 与应用进程里打印回调链日志（tag=ColorBackProbe）。 */
    public static final String KEY_PROBE = "probe_enabled";
    /** 修复开关（实验）。 */
    public static final String KEY_FIX = "fix_enabled";

    public static final boolean DEFAULT_PROBE = true;
    public static final boolean DEFAULT_FIX = false;

    public static final String SYSTEMUI_PACKAGE = "com.android.systemui";
    public static final String APP_PACKAGE = "com.follow.clash";

    private Prefs() {
    }
}
