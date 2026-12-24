package io.github.grounzerliu.colorosbackenhance;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.window.BackEvent;

/**
 * B站视频详情页的预测性返回跟手动画：系统把返回交给应用自己绘制后，
 * 用 BackEvent 进度缩放整个窗口内容，松手时再交给 B站自己的 onBackPressed 消费内部浮层。
 */
final class BiliBackAnimator {
    private static final String TAG = "ColorBackProbe";
    private static final float MAX_SCALE_DELTA = 0.10f;
    private static final float CORNER_DP = 26f;

    private final Activity activity;
    private View content;
    private View decor;
    private Drawable originalBackground;
    private ViewOutlineProvider originalOutlineProvider;
    private float density;
    private float progress;
    private boolean active;
    private ValueAnimator animator;
    private int loggedSteps = -1;

    BiliBackAnimator(Activity activity) {
        this.activity = activity;
    }

    void onStarted(Object event) {
        if (!(event instanceof BackEvent) || !prepare()) {
            return;
        }
        cancelAnimator();
        active = true;
        float p = ((BackEvent) event).getProgress();
        apply(p);
        Log.i(TAG, "BILI anim: started p=" + p + " content=" + content.getClass().getName()
                + " w=" + content.getWidth() + " h=" + content.getHeight());
    }

    void onProgressed(Object event) {
        if (!active || !(event instanceof BackEvent) || animator != null) {
            return;
        }
        float p = ((BackEvent) event).getProgress();
        apply(p);
        int step = (int) (p * 4f);
        if (step != loggedSteps) {
            loggedSteps = step;
            Log.i(TAG, "BILI anim: progressed p=" + p + " scale=" + content.getScaleX());
        }
    }

    void onCancelled() {
        if (!active) {
            return;
        }
        Log.i(TAG, "BILI anim: cancelled p=" + progress);
        animateTo(0f, 170L, true);
    }

    /** 先执行返回路由（关闭评论详情等），再让窗口内容回到原尺寸。 */
    void onInvoked(Runnable backAction) {
        if (!active) {
            backAction.run();
            return;
        }
        Log.i(TAG, "BILI anim: invoked p=" + progress);
        try {
            backAction.run();
        } finally {
            animateTo(0f, 150L, true);
        }
    }

    private boolean prepare() {
        if (content != null) {
            return true;
        }
        try {
            Window window = activity.getWindow();
            if (window == null) {
                return false;
            }
            decor = window.getDecorView();
            if (!(decor instanceof ViewGroup) || ((ViewGroup) decor).getChildCount() == 0) {
                Log.w(TAG, "BILI anim: decor has no content child");
                return false;
            }
            content = ((ViewGroup) decor).getChildAt(0);
            density = activity.getResources().getDisplayMetrics().density;
            originalBackground = decor.getBackground();
            originalOutlineProvider = content.getOutlineProvider();
            decor.setBackground(new ColorDrawable(0xFF08080A));
            content.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    float radius = CORNER_DP * density * progress;
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
                }
            });
            content.setClipToOutline(true);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "BILI anim: prepare failed " + t, t);
            content = null;
            return false;
        }
    }

    private void apply(float raw) {
        if (content == null) {
            return;
        }
        float p = Math.max(0f, Math.min(1f, raw));
        progress = p;
        float w = content.getWidth();
        float h = content.getHeight();
        float scale = 1f - MAX_SCALE_DELTA * p;
        content.setPivotX(w / 2f);
        content.setPivotY(h / 2f);
        content.setScaleX(scale);
        content.setScaleY(scale);
        content.setTranslationX(w * 0.025f * p);
        content.invalidateOutline();
    }

    private void animateTo(float target, long duration, boolean cleanup) {
        cancelAnimator();
        final ValueAnimator next = ValueAnimator.ofFloat(progress, target);
        next.setDuration(duration);
        next.setInterpolator(new DecelerateInterpolator(1.6f));
        next.addUpdateListener(a -> apply((float) a.getAnimatedValue()));
        next.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (animator != next) {
                    return;
                }
                animator = null;
                if (cleanup) {
                    cleanup();
                }
            }
        });
        animator = next;
        next.start();
    }

    private void cancelAnimator() {
        ValueAnimator old = animator;
        animator = null;
        if (old != null) {
            old.cancel();
        }
    }

    private void cleanup() {
        active = false;
        cancelAnimator();
        if (content != null) {
            content.setScaleX(1f);
            content.setScaleY(1f);
            content.setTranslationX(0f);
            content.setClipToOutline(false);
            if (originalOutlineProvider != null) {
                content.setOutlineProvider(originalOutlineProvider);
            }
            content.invalidateOutline();
        }
        if (decor != null) {
            decor.setBackground(originalBackground);
        }
        Log.i(TAG, "BILI anim: cleaned up");
    }
}