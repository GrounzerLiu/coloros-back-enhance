package io.github.grounzerliu.colorosbackenhance;

import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

/** 使用 Root 结束 SystemUI 进程；系统会在一两秒内自动把它重新拉起并重新加载 LSPosed 模块。 */
public final class SystemUiRestarter {
    public interface Callback {
        void onResult(boolean ok, String message);
    }

    private static final String CMD = "kill -9 $(pidof com.android.systemui) 2>/dev/null || pkill -9 -f com.android.systemui";
    private static final long TIMEOUT_SECONDS = 20;

    private SystemUiRestarter() {
    }

    public static void restart(Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        try {
            new Thread(() -> runRestart(main, callback), "ColorBackRestartSystemUi").start();
        } catch (Throwable t) {
            // 极端情况下连线程都创建失败，也要在主线程安全回报而不是抛出。
            final String message = "重启失败：" + t;
            if (callback != null) {
                main.post(() -> {
                    try {
                        callback.onResult(false, message);
                    } catch (Throwable ignored) {
                    }
                });
            }
        }
    }

    private static void runRestart(Handler main, Callback callback) {
        boolean ok = false;
        String message;
        Process process = null;
        final StringBuilder output = new StringBuilder();
        try {
            Process p = new ProcessBuilder("su", "-c", CMD)
                    .redirectErrorStream(true)
                    .start();
            process = p;
            Thread reader = new Thread(() -> {
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(p.getInputStream()))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        synchronized (output) {
                            if (output.length() < 1500) {
                                if (output.length() > 0) {
                                    output.append('\n');
                                }
                                output.append(line);
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }, "ColorBackRestartOutput");
            reader.setDaemon(true);
            reader.start();

            if (!p.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                p.destroy();
                message = "重启失败：等待 Root 命令超时（若弹出授权提示请先允许）";
            } else {
                // 让读取输出的线程短暂收尾，避免漏掉退出码失败时的错误信息。
                reader.join(1000);
                int code = p.exitValue();
                ok = code == 0;
                String out;
                synchronized (output) {
                    out = output.toString();
                }
                message = ok
                        ? "已结束系统界面进程，约 2 秒后会自动重启并加载模块"
                        : "重启失败（退出码 " + code + "）"
                                + (out.length() > 0 ? "：" + out : "，请确认已授予 Root");
            }
        } catch (Throwable t) {
            message = "重启失败：" + t;
        } finally {
            if (process != null) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
        final boolean result = ok;
        final String text = message;
        main.post(() -> {
            if (callback == null) {
                return;
            }
            try {
                callback.onResult(result, text);
            } catch (Throwable ignored) {
            }
        });
    }
}
