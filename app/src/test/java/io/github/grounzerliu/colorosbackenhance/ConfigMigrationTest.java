package io.github.grounzerliu.colorosbackenhance;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Map;

public class ConfigMigrationTest {
    @Test
    public void keyBuildersUseAppNamespace() {
        assertEquals("app.com.android.systemui.enabled",
                Prefs.keyAppEnabled(Prefs.SYSTEMUI_PACKAGE));
        assertEquals("app.tv.danmaku.bili.hook.seamless_off",
                Prefs.keyHook(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_SEAMLESS_OFF));
        assertTrue(Prefs.isAppKey(Prefs.keyAppEnabled(Prefs.BILI_PACKAGE)));
        assertFalse(Prefs.isAppKey(Prefs.KEY_FIX));
    }

    @Test
    public void migrationKeepsLegacyEnabledState() {
        Map<String, Boolean> out = ConfigMigration.fromLegacy(
                true, true, true, true, true, true);
        assertTrue(out.get(Prefs.keyAppEnabled(Prefs.SYSTEMUI_PACKAGE)));
        assertTrue(out.get(Prefs.keyHook(Prefs.SYSTEMUI_PACKAGE, ModuleCatalog.HOOK_PROGRESS_DISPATCH)));
        assertTrue(out.get(Prefs.keyAppEnabled(Prefs.BILI_PACKAGE)));
        assertTrue(out.get(Prefs.keyHook(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_FORCE_PREDICTIVE)));
        assertTrue(out.get(Prefs.keyHook(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_SEAMLESS_OFF)));
    }

    @Test
    public void migrationUsesDefaultsWhenLegacyMissing() {
        Map<String, Boolean> out = ConfigMigration.fromLegacy(
                false, true, false, true, false, false);
        assertFalse(out.get(Prefs.keyAppEnabled(Prefs.SYSTEMUI_PACKAGE)));
        assertFalse(out.get(Prefs.keyAppEnabled(Prefs.BILI_PACKAGE)));
        // seamless 旧版默认就是打开。
        assertTrue(out.get(Prefs.keyHook(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_SEAMLESS_OFF)));
        assertEquals(5, out.size());
    }

    @Test
    public void catalogDefaultsAndLegacyKeys() {
        assertTrue(ModuleCatalog.defaultHookEnabled(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_SEAMLESS_OFF));
        assertFalse(ModuleCatalog.defaultHookEnabled(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_FORCE_PREDICTIVE));
        assertFalse(ModuleCatalog.defaultAppEnabled(Prefs.SYSTEMUI_PACKAGE));
        assertEquals(Prefs.KEY_FIX, ModuleCatalog.legacyMasterKey(Prefs.SYSTEMUI_PACKAGE));
        assertEquals(Prefs.KEY_BILI, ModuleCatalog.legacyMasterKey(Prefs.BILI_PACKAGE));
        assertEquals(Prefs.KEY_BILI_SEAMLESS_OFF,
                ModuleCatalog.legacyHookKey(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_SEAMLESS_OFF));
    }
}