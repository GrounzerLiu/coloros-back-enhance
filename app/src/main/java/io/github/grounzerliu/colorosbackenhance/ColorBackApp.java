package io.github.grounzerliu.colorosbackenhance;

import android.app.Application;

import io.github.libxposed.service.XposedServiceHelper;

/** 注册 LSPosed 服务监听，拿到模块设置与框架之间的远程配置通道。 */
public class ColorBackApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        final SettingsStore store = SettingsStore.get(this);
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
    }
}
