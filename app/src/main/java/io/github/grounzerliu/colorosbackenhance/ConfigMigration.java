package io.github.grounzerliu.colorosbackenhance;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 旧版单开关配置（v0.2–v0.4）到按应用配置（v0.5.0）的迁移映射。
 * 纯函数、不依赖 Android，便于单元测试。
 */
public final class ConfigMigration {
    /**
     * 由旧键值推导全部按应用配置键。
     *
     * @param hasFix      本地是否有旧键 fix_enabled
     * @param fix         旧键 fix_enabled 的值
     * @param hasBili     本地是否有旧键 bili_enabled
     * @param bili        旧键 bili_enabled 的值
     * @param hasSeamless 本地是否有旧键 bili_seamless_off
     * @param seamless    旧键 bili_seamless_off 的值
     * @return 新键到值的映射（含总开关与各项 hook）
     */
    public static Map<String, Boolean> fromLegacy(
            boolean hasFix, boolean fix,
            boolean hasBili, boolean bili,
            boolean hasSeamless, boolean seamless) {
        Map<String, Boolean> out = new LinkedHashMap<>();

        boolean systemUiOn = hasFix ? fix : Prefs.DEFAULT_FIX;
        out.put(Prefs.keyAppEnabled(Prefs.SYSTEMUI_PACKAGE), systemUiOn);
        out.put(Prefs.keyHook(Prefs.SYSTEMUI_PACKAGE, ModuleCatalog.HOOK_PROGRESS_DISPATCH), systemUiOn);

        boolean biliOn = hasBili ? bili : Prefs.DEFAULT_BILI;
        out.put(Prefs.keyAppEnabled(Prefs.BILI_PACKAGE), biliOn);
        out.put(Prefs.keyHook(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_FORCE_PREDICTIVE), biliOn);

        boolean seamlessOn = hasSeamless ? seamless : Prefs.DEFAULT_BILI_SEAMLESS_OFF;
        out.put(Prefs.keyHook(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_SEAMLESS_OFF), seamlessOn);
        return out;
    }

    private ConfigMigration() {
    }
}