package io.github.grounzerliu.colorosbackenhance;

/** 设置页与 Hook 侧共用的常量。 */
public final class Prefs {
    public static final String REMOTE_GROUP = "coloros_back_enhance";
    /** 运行时诊断日志：在 SystemUI 进程记录预测性返回分发回调（tag=ColorBackProbe）。 */
    public static final String KEY_PROBE = "probe_enabled";
    /** 修复开关：强制 isAppProgressGenerationAllowed 返回 false，恢复向应用派发进度。 */
    public static final String KEY_FIX = "fix_enabled";

    public static final boolean DEFAULT_PROBE = true;
    public static final boolean DEFAULT_FIX = false;

    public static final String SYSTEMUI_PACKAGE = "com.android.systemui";

    private Prefs() {
    }
}
