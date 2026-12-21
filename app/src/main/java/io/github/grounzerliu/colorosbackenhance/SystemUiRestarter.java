package io.github.grounzerliu.colorosbackenhance;

import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/** 使用 Root 结束 SystemUI 进程；系统会在一两秒内自动把它重新拉起并重新加载 LSPosed 模块。 */
public final class SystemUiRestarter {
    public interface Callback {
        void onResult(boolean ok, String message);
    }

    private static final String CMD = "kill -9 $(pidof com.android.systemui) 2>/dev/null || pkill -9 -f com.android.systemui";

    private SystemUiRestarter() {
    }

    public static void restart(Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            boolean ok = false;
            String message;
            try {
                Process process = new ProcessBuilder("su", "-c", CMD)
                        .redirectErrorStream(true)
                        .start();
                StringBuilder output = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (output.length() > 0) {
                            output.append('\n');
                        }
                        output.append(line);
                    }
                }
                int code = process.waitFor();
                ok = code == 0;
                message = ok
                        ? "已结束系统界面进程，约 2 秒后会自动重启并加载模块"
                        : "重启失败（退出码 " + code + "）" + (output.length() > 0 ? "：" + output : "，请确认已授予 Root");
            } catch (Throwable t) {
                message = "重启失败：" + t;
            }
            final boolean result = ok;
            final String text = message;
            main.post(() -> callback.onResult(result, text));
        }, "ColorBackRestartSystemUi").start();
    }
}
