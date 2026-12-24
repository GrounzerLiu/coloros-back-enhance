package io.github.grounzerliu.colorosbackenhance;

/** 设置仓库与 Hook 侧共用的常量。 */
public final class Prefs {
    public static final String REMOTE_GROUP = "coloros_back_enhance";
    /** 修复开关：强制 isAppProgressGenerationAllowed 返回 false，恢复向应用派发进度。 */
    public static final String KEY_FIX = "fix_enabled";
    /** 实验开关：对哔哩哔哩强制 isOnBackInvokedCallbackEnabled 返回 true。 */
    public static final String KEY_BILI = "bili_enabled";
    /** 实验开关：关闭哔哩哔哩的 ViewSeamless 无缝过渡，恢复视频页预测性返回动画。 */
    public static final String KEY_BILI_SEAMLESS_OFF = "bili_seamless_off";

    public static final boolean DEFAULT_FIX = false;
    public static final boolean DEFAULT_BILI = false;
    public static final boolean DEFAULT_BILI_SEAMLESS_OFF = true;

    public static final String SYSTEMUI_PACKAGE = "com.android.systemui";
    public static final String BILI_PACKAGE = "tv.danmaku.bili";

    private Prefs() {
    }
}
