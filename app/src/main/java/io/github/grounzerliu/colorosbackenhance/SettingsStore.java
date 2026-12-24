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
 * 被注入的宿主进程（SystemUI 与哔哩哔哩）从那里读取各自的开关。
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

    public boolean getFix() {
        return readLocalBoolean(Prefs.KEY_FIX, Prefs.DEFAULT_FIX);
    }

    public boolean getBiliFix() {
        return readLocalBoolean(Prefs.KEY_BILI, Prefs.DEFAULT_BILI);
    }

    public boolean getBiliSeamlessOff() {
        return readLocalBoolean(Prefs.KEY_BILI_SEAMLESS_OFF, Prefs.DEFAULT_BILI_SEAMLESS_OFF);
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

    public void setFix(boolean value) {
        writeLocalBoolean(Prefs.KEY_FIX, value);
        pushOrMark();
        notifyListeners();
    }

    public void setBiliFix(boolean value) {
        writeLocalBoolean(Prefs.KEY_BILI, value);
        pushOrMark();
        notifyListeners();
    }

    public void setBiliSeamlessOff(boolean value) {
        writeLocalBoolean(Prefs.KEY_BILI_SEAMLESS_OFF, value);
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
            r.edit()
                    .putBoolean(Prefs.KEY_FIX, getFix())
                    .putBoolean(Prefs.KEY_BILI, getBiliFix())
                    .putBoolean(Prefs.KEY_BILI_SEAMLESS_OFF, getBiliSeamlessOff())
                    .apply();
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
            if (pending || !r.contains(Prefs.KEY_FIX)) {
                // 本地有未同步改动，或框架里还没有配置：把本地推到框架。
                r.edit()
                        .putBoolean(Prefs.KEY_FIX, getFix())
                        .putBoolean(Prefs.KEY_BILI, getBiliFix())
                        .putBoolean(Prefs.KEY_BILI_SEAMLESS_OFF, getBiliSeamlessOff())
                        .apply();
                writeLocalBoolean(KEY_PENDING_SYNC, false);
            } else {
                // 框架里已有配置（例如重装模块）：以框架为准拉回本地。
                boolean remoteFix = r.getBoolean(Prefs.KEY_FIX, Prefs.DEFAULT_FIX);
                boolean remoteBili = r.getBoolean(Prefs.KEY_BILI, Prefs.DEFAULT_BILI);
                boolean remoteSeamlessOff = r.getBoolean(Prefs.KEY_BILI_SEAMLESS_OFF, Prefs.DEFAULT_BILI_SEAMLESS_OFF);
                writeLocalBoolean(Prefs.KEY_FIX, remoteFix);
                writeLocalBoolean(Prefs.KEY_BILI, remoteBili);
                writeLocalBoolean(Prefs.KEY_BILI_SEAMLESS_OFF, remoteSeamlessOff);
                writeLocalBoolean(KEY_PENDING_SYNC, false);
            }
            service = boundService;
            remote = r;
            Log.i(TAG, "已连接 LSPosed，fix=" + getFix() + " bili=" + getBiliFix()
                    + " seamlessOff=" + getBiliSeamlessOff());
        } catch (Throwable t) {
            Log.w(TAG, "连接 LSPosed 服务失败", t);
        }
        notifyListeners();
    }
}
