package io.github.grounzerliu.colorosbackenhance;

import android.app.Application;
import android.util.Log;

import io.github.libxposed.service.XposedServiceHelper;

/** 注册 LSPosed 服务监听，拿到模块设置与框架之间的远程配置通道。 */
public class ColorBackApp extends Application {
    private static final String TAG = "ColorBackEnhance";

    @Override
    public void onCreate() {
        super.onCreate();
        final SettingsStore store = SettingsStore.get(this);
        try {
            XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
                @Override
                public void onServiceBind(io.github.libxposed.service.XposedService service) {
                    store.onServiceBind(service);
                }

                @Override
                public void onServiceDied(io.github.libxposed.service.XposedService service) {
                    store.onServiceDied(service);
                }
            });
        } catch (Throwable t) {
            // 框架服务不可用时只失去远程同步能力，设置页本身仍应正常打开。
            Log.w(TAG, "注册 LSPosed 服务监听失败", t);
        }
    }
}
