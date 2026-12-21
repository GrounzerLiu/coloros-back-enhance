package io.github.grounzerliu.colorosbackenhance;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

import io.github.libxposed.service.XposedService;

/**
 * 设置仓库：本地 SharedPreferences 是设置页立即生效的数据源；
 * 绑定到 LSPosed 服务后，把配置镜像到框架的 RemotePreferences（组名 {@link Prefs#REMOTE_GROUP}），
 * 被注入的 SystemUI / 应用进程从那里读取。
 */
public final class SettingsStore {
    private static final String TAG = "ColorBackEnhance";
    private static final String LOCAL_NAME = "settings";
    private static final String KEY_PENDING_SYNC = "pending_sync";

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

    // ------------------------------------------------------------------ 读取

    public boolean getProbe() {
        return local.getBoolean(Prefs.KEY_PROBE, Prefs.DEFAULT_PROBE);
    }

    public boolean getFix() {
        return local.getBoolean(Prefs.KEY_FIX, Prefs.DEFAULT_FIX);
    }

    public boolean isConnected() {
        return service != null && remote != null;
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

    public void setProbe(boolean value) {
        local.edit().putBoolean(Prefs.KEY_PROBE, value).apply();
        pushOrMark();
        notifyListeners();
    }

    public void setFix(boolean value) {
        local.edit().putBoolean(Prefs.KEY_FIX, value).apply();
        pushOrMark();
        notifyListeners();
    }

    private void pushOrMark() {
        SharedPreferences r = remote;
        if (r == null) {
            local.edit().putBoolean(KEY_PENDING_SYNC, true).apply();
            return;
        }
        r.edit()
                .putBoolean(Prefs.KEY_PROBE, getProbe())
                .putBoolean(Prefs.KEY_FIX, getFix())
                .apply();
        local.edit().putBoolean(KEY_PENDING_SYNC, false).apply();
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
            SharedPreferences r = boundService.getRemotePreferences(Prefs.REMOTE_GROUP);
            if (r == null) {
                Log.w(TAG, "XposedService.getRemotePreferences 返回 null");
                return;
            }
            boolean pending = local.getBoolean(KEY_PENDING_SYNC, false);
            if (pending || !r.contains(Prefs.KEY_PROBE)) {
                // 本地有未同步改动，或框架里还没有配置：把本地推到框架。
                r.edit()
                        .putBoolean(Prefs.KEY_PROBE, getProbe())
                        .putBoolean(Prefs.KEY_FIX, getFix())
                        .apply();
                local.edit().putBoolean(KEY_PENDING_SYNC, false).apply();
            } else {
                // 框架里已有配置（例如重装模块）：以框架为准拉回本地。
                local.edit()
                        .putBoolean(Prefs.KEY_PROBE, r.getBoolean(Prefs.KEY_PROBE, Prefs.DEFAULT_PROBE))
                        .putBoolean(Prefs.KEY_FIX, r.getBoolean(Prefs.KEY_FIX, Prefs.DEFAULT_FIX))
                        .putBoolean(KEY_PENDING_SYNC, false)
                        .apply();
            }
            service = boundService;
            remote = r;
            Log.i(TAG, "已连接 LSPosed，probe=" + getProbe() + " fix=" + getFix());
        } catch (Throwable t) {
            Log.w(TAG, "连接 LSPosed 服务失败", t);
        }
        notifyListeners();
    }
}
