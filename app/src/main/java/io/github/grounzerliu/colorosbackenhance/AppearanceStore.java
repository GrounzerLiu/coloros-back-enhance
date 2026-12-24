package io.github.grounzerliu.colorosbackenhance;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/** 本软件外观设置：只保存在本地，不同步到模块配置。 */
public final class AppearanceStore {
    private static final String TAG = "ColorBackEnhance";
    private static final String LOCAL_NAME = "ui";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_DYNAMIC_COLOR = "dynamic_color";

    public enum ThemeMode {
        SYSTEM, LIGHT, DARK
    }

    public interface Listener {
        void onAppearanceChanged();
    }

    private static volatile AppearanceStore sInstance;

    private final SharedPreferences local;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();

    private AppearanceStore(Context context) {
        local = context.getSharedPreferences(LOCAL_NAME, Context.MODE_PRIVATE);
    }

    public static AppearanceStore get(Context context) {
        if (sInstance == null) {
            synchronized (AppearanceStore.class) {
                if (sInstance == null) {
                    sInstance = new AppearanceStore(context.getApplicationContext());
                }
            }
        }
        return sInstance;
    }

    public ThemeMode getThemeMode() {
        try {
            String value = local.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name());
            return ThemeMode.valueOf(value == null ? ThemeMode.SYSTEM.name() : value);
        } catch (Throwable t) {
            Log.w(TAG, "读取主题模式失败", t);
            return ThemeMode.SYSTEM;
        }
    }

    public void setThemeMode(ThemeMode mode) {
        try {
            local.edit().putString(KEY_THEME_MODE, mode.name()).apply();
        } catch (Throwable t) {
            Log.w(TAG, "写入主题模式失败", t);
        }
        notifyListeners();
    }

    public boolean isDynamicColor() {
        try {
            return local.getBoolean(KEY_DYNAMIC_COLOR, true);
        } catch (Throwable t) {
            return true;
        }
    }

    public void setDynamicColor(boolean enabled) {
        try {
            local.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply();
        } catch (Throwable t) {
            Log.w(TAG, "写入动态取色失败", t);
        }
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
                l.onAppearanceChanged();
            } catch (Throwable t) {
                Log.w(TAG, "外观监听回调异常", t);
            }
        }
    }

}