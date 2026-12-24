package io.github.grounzerliu.colorosbackenhance;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.libxposed.service.XposedService;

/**
 * 设置仓库：本地 SharedPreferences 是设置页立即生效的数据源；
 * 绑定到 LSPosed 服务后，把按应用配置镜像到框架的 RemotePreferences（组名 {@link Prefs#REMOTE_GROUP}），
 * 被注入的宿主进程（SystemUI 与哔哩哔哩）从那里读取自己的总开关与 hook 开关。
 */
public final class SettingsStore {
    private static final String TAG = "ColorBackEnhance";
    private static final String LOCAL_NAME = "settings";
    private static final String KEY_PENDING_SYNC = "pending_sync";
    private static final String KEY_MIGRATED = "migrated_v2";

    public interface Listener {
        void onSettingsChanged();
    }

    private static volatile SettingsStore sInstance;

    private final SharedPreferences local;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    private XposedService service;
    private SharedPreferences remote;

    private SettingsStore(Context context) {
        local = context.getSharedPreferences(LOCAL_NAME, Context.MODE_PRIVATE);
        migrateIfNeeded();
    }

    public static SettingsStore get(Context context) {
        if (sInstance == null) {
            synchronized (SettingsStore.class) {
                if (sInstance == null) {
                    sInstance = new SettingsStore(context.getApplicationContext());
                }
            }
        }
        return sInstance;
    }

    // ------------------------------------------------------------------ 迁移

    private void migrateIfNeeded() {
        try {
            if (local.getBoolean(KEY_MIGRATED, false)) {
                return;
            }
            Map<String, Boolean> migrated = ConfigMigration.fromLegacy(
                    local.contains(Prefs.KEY_FIX), local.getBoolean(Prefs.KEY_FIX, Prefs.DEFAULT_FIX),
                    local.contains(Prefs.KEY_BILI), local.getBoolean(Prefs.KEY_BILI, Prefs.DEFAULT_BILI),
                    local.contains(Prefs.KEY_BILI_SEAMLESS_OFF),
                    local.getBoolean(Prefs.KEY_BILI_SEAMLESS_OFF, Prefs.DEFAULT_BILI_SEAMLESS_OFF));
            SharedPreferences.Editor editor = local.edit();
            for (Map.Entry<String, Boolean> entry : migrated.entrySet()) {
                editor.putBoolean(entry.getKey(), entry.getValue());
            }
            editor.putBoolean(KEY_MIGRATED, true).apply();
            Log.i(TAG, "已把旧版配置迁移到按应用配置，共 " + migrated.size() + " 项");
        } catch (Throwable t) {
            Log.w(TAG, "迁移旧版配置失败", t);
        }
    }

    // ------------------------------------------------------------------ 读取

    public boolean isAppEnabled(String pkg) {
        return readLocalBoolean(Prefs.keyAppEnabled(pkg), ModuleCatalog.defaultAppEnabled(pkg));
    }

    public boolean isHookEnabled(String pkg, String hookId) {
        return readLocalBoolean(Prefs.keyHook(pkg, hookId),
                ModuleCatalog.defaultHookEnabled(pkg, hookId));
    }

    /** 总开关与单项开关同时打开时，该 hook 才真正生效。 */
    public boolean isHookActive(String pkg, String hookId) {
        return isAppEnabled(pkg) && isHookEnabled(pkg, hookId);
    }

    public int getEnabledAppCount() {
        int count = 0;
        for (ModuleCatalog.AppSpec app : ModuleCatalog.APPS) {
            if (isAppEnabled(app.pkg)) {
                count++;
            }
        }
        return count;
    }

    public int getActiveHookCount(String pkg) {
        if (!isAppEnabled(pkg)) {
            return 0;
        }
        ModuleCatalog.AppSpec app = ModuleCatalog.find(pkg);
        if (app == null) {
            return 0;
        }
        int count = 0;
        for (ModuleCatalog.HookSpec hook : app.hooks) {
            if (isHookEnabled(pkg, hook.id)) {
                count++;
            }
        }
        return count;
    }

    private boolean readLocalBoolean(String key, boolean def) {
        try {
            return local.getBoolean(key, def);
        } catch (Throwable t) {
            Log.w(TAG, "读取本地设置失败 " + key, t);
            return def;
        }
    }

    private void writeLocalBoolean(String key, boolean value) {
        try {
            local.edit().putBoolean(key, value).apply();
        } catch (Throwable t) {
            Log.w(TAG, "写入本地设置失败 " + key, t);
        }
    }

    public boolean isConnected() {
        return service != null && remote != null;
    }

    /** 框架名称、版本与 API 版本；未连接时返回空串。 */
    public String getFrameworkInfo() {
        XposedService s = service;
        if (s == null) {
            return "";
        }
        try {
            return s.getFrameworkName() + " " + s.getFrameworkVersion()
                    + " (API " + s.getApiVersion() + ")";
        } catch (Throwable t) {
            Log.w(TAG, "读取框架信息失败", t);
            return "";
        }
    }

    /** 请求 UI 重新读取一次状态（不改变配置）。 */
    public void refresh() {
        notifyListeners();
    }

    public void addListener(Listener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    private void notifyListeners() {
        for (Listener l : new ArrayList<>(listeners)) {
            try {
                l.onSettingsChanged();
            } catch (Throwable t) {
                Log.w(TAG, "监听回调异常", t);
            }
        }
    }

    // ------------------------------------------------------------------ 写入

    public void setAppEnabled(String pkg, boolean value) {
        writeLocalBoolean(Prefs.keyAppEnabled(pkg), value);
        pushOrMark();
        notifyListeners();
    }

    public void setHookEnabled(String pkg, String hookId, boolean value) {
        writeLocalBoolean(Prefs.keyHook(pkg, hookId), value);
        pushOrMark();
        notifyListeners();
    }

    private void pushOrMark() {
        SharedPreferences r = remote;
        if (r == null) {
            writeLocalBoolean(KEY_PENDING_SYNC, true);
            return;
        }
        try {
            SharedPreferences.Editor editor = r.edit();
            for (ModuleCatalog.AppSpec app : ModuleCatalog.APPS) {
                editor.putBoolean(Prefs.keyAppEnabled(app.pkg), isAppEnabled(app.pkg));
                for (ModuleCatalog.HookSpec hook : app.hooks) {
                    editor.putBoolean(Prefs.keyHook(app.pkg, hook.id), isHookEnabled(app.pkg, hook.id));
                }
            }
            // 兼容镜像：旧版模块只认这三个键。
            editor.putBoolean(Prefs.KEY_FIX,
                    isHookActive(Prefs.SYSTEMUI_PACKAGE, ModuleCatalog.HOOK_PROGRESS_DISPATCH));
            editor.putBoolean(Prefs.KEY_BILI, isAppEnabled(Prefs.BILI_PACKAGE));
            editor.putBoolean(Prefs.KEY_BILI_SEAMLESS_OFF,
                    isHookActive(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_SEAMLESS_OFF));
            editor.apply();
            writeLocalBoolean(KEY_PENDING_SYNC, false);
        } catch (Throwable t) {
            // 服务刚断开或写入失败时不能让它逃到主线程导致设置页崩溃。
            Log.w(TAG, "同步到 LSPosed 配置失败，标记待同步", t);
            writeLocalBoolean(KEY_PENDING_SYNC, true);
        }
    }

    // ------------------------------------------------------------------ LSPosed 服务

    public void onServiceBind(XposedService boundService) {
        main.post(() -> handleServiceBind(boundService));
    }

    public void onServiceDied(XposedService deadService) {
        main.post(() -> {
            if (service == deadService) {
                service = null;
                remote = null;
                notifyListeners();
            }
        });
    }

    private void handleServiceBind(XposedService boundService) {
        try {
            if (boundService == null) {
                notifyListeners();
                return;
            }
            SharedPreferences r = boundService.getRemotePreferences(Prefs.REMOTE_GROUP);
            if (r == null) {
                Log.w(TAG, "XposedService.getRemotePreferences 返回 null");
                notifyListeners();
                return;
            }
            boolean pending = readLocalBoolean(KEY_PENDING_SYNC, false);
            boolean remoteHasNew = r.contains(Prefs.keyAppEnabled(Prefs.SYSTEMUI_PACKAGE));
            if (pending || !r.contains(Prefs.KEY_FIX)) {
                // 本地有未同步改动，或框架里还没有任何配置：把本地推到框架。
                service = boundService;
                remote = r;
                pushOrMark();
            } else if (remoteHasNew) {
                // 框架里已有按应用配置（例如重装模块）：以框架为准拉回本地。
                for (ModuleCatalog.AppSpec app : ModuleCatalog.APPS) {
                    writeLocalBoolean(Prefs.keyAppEnabled(app.pkg),
                            r.getBoolean(Prefs.keyAppEnabled(app.pkg),
                                    ModuleCatalog.defaultAppEnabled(app.pkg)));
                    for (ModuleCatalog.HookSpec hook : app.hooks) {
                        writeLocalBoolean(Prefs.keyHook(app.pkg, hook.id),
                                r.getBoolean(Prefs.keyHook(app.pkg, hook.id),
                                        ModuleCatalog.defaultHookEnabled(app.pkg, hook.id)));
                    }
                }
                writeLocalBoolean(KEY_PENDING_SYNC, false);
                service = boundService;
                remote = r;
            } else {
                // 框架只有旧版单开关：映射成按应用配置后写回本地与框架。
                Map<String, Boolean> migrated = ConfigMigration.fromLegacy(
                        true, r.getBoolean(Prefs.KEY_FIX, Prefs.DEFAULT_FIX),
                        true, r.getBoolean(Prefs.KEY_BILI, Prefs.DEFAULT_BILI),
                        r.contains(Prefs.KEY_BILI_SEAMLESS_OFF),
                        r.getBoolean(Prefs.KEY_BILI_SEAMLESS_OFF, Prefs.DEFAULT_BILI_SEAMLESS_OFF));
                for (Map.Entry<String, Boolean> entry : migrated.entrySet()) {
                    writeLocalBoolean(entry.getKey(), entry.getValue());
                }
                writeLocalBoolean(KEY_MIGRATED, true);
                service = boundService;
                remote = r;
                pushOrMark();
            }
            Log.i(TAG, "已连接 LSPosed，framework=" + getFrameworkInfo()
                    + " systemui=" + isAppEnabled(Prefs.SYSTEMUI_PACKAGE)
                    + "/" + isHookEnabled(Prefs.SYSTEMUI_PACKAGE, ModuleCatalog.HOOK_PROGRESS_DISPATCH)
                    + " bili=" + isAppEnabled(Prefs.BILI_PACKAGE)
                    + "/" + isHookEnabled(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_FORCE_PREDICTIVE)
                    + "/" + isHookEnabled(Prefs.BILI_PACKAGE, ModuleCatalog.HOOK_SEAMLESS_OFF));
        } catch (Throwable t) {
            Log.w(TAG, "连接 LSPosed 服务失败", t);
        }
        notifyListeners();
    }
}