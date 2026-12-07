package com.akshaykadam.pixelboard.extension.rambler;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.LinearInterpolator;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

/** Canvas fallback for Rambler's API-33 RuntimeShader. Never changes the stock background. */
public final class GboardLegacyGlowRuntime {
    private static final WeakHashMap<View, Glow> ACTIVE = new WeakHashMap<>();
    private GboardLegacyGlowRuntime() {}

    public static void start(View view) {
        if (Build.VERSION.SDK_INT < 29 || Build.VERSION.SDK_INT >= 33 || view == null) return;
        Glow glow = ACTIVE.get(view);
        if (glow != null && !glow.disposed) return;
        glow = new Glow(view);
        ACTIVE.put(view, glow);
        view.getOverlay().add(glow);
        view.addOnAttachStateChangeListener(glow);
        view.getViewTreeObserver().addOnPreDrawListener(glow);
        glow.onPreDraw();
    }

    public static void level(View view, int level) {
        if (Build.VERSION.SDK_INT < 29 || Build.VERSION.SDK_INT >= 33 || view == null) return;
        start(view);
        Glow glow = ACTIVE.get(view);
        if (glow != null) {
            glow.level = Math.max(0, Math.min(100, level)) / 100f;
            glow.invalidateSelf();
        }
    }

    public static void stop(View view) {
        if (view == null || Build.VERSION.SDK_INT >= 33) return;
        Glow glow = ACTIVE.remove(view);
        if (glow != null) glow.dispose();
    }

    static boolean activeForTests(View view) {
        Glow glow = ACTIVE.get(view);
        return glow != null && !glow.disposed;
    }

    static final class Glow extends Drawable implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnPreDrawListener {
        private final WeakReference<View> host;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wave = new Path();
        private final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        private final float density;
        private LinearGradient gradient;
        private int shaderWidth;
        private float phase;
        private float level;
        private int opacity = 255;
        private boolean disposed;

        Glow(View view) {
            host = new WeakReference<>(view);
            density = view.getResources().getDisplayMetrics().density;
            animator.setDuration(2800);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(value -> {
                View v = host.get();
                if (disposed || v == null || !v.isShown() || !v.isAttachedToWindow()) {
                    animator.cancel();
                    return;
                }
                phase = (float) value.getAnimatedValue();
                invalidateSelf();
            });
        }

        @Override public boolean onPreDraw() {
            View v = host.get();
            if (disposed || v == null) return true;
            if (getBounds().width() != v.getWidth() || getBounds().height() != v.getHeight()) {
                setBounds(0, 0, v.getWidth(), v.getHeight());
            }
            boolean visible = v.isAttachedToWindow() && v.isShown();
            if (visible && ValueAnimator.areAnimatorsEnabled() && !animator.isStarted()) {
                animator.start();
            } else if ((!visible || !ValueAnimator.areAnimatorsEnabled()) && animator.isStarted()) {
                animator.cancel();
            }
            return true;
        }

        @Override public void draw(Canvas canvas) {
            int width = getBounds().width(), height = getBounds().height();
            if (disposed || width <= 0 || height <= 0) return;
            if (gradient == null || shaderWidth != width) {
                shaderWidth = width;
                gradient = new LinearGradient(0, 0, width, 0,
                        // PixelBoard 1.4.0 / Gboard 18.8.3 fmb.n and fmb.o.
                        // The stock LUT is fixed across the width; only its mask moves.
                        new int[]{0xff3186ff, 0xff9378ff, 0xfff96bd6, 0xfffc413f,
                                0xfffc413f, 0xffff6b2b, 0xfffec700, 0xffffdb0f,
                                0xff88de42, 0xff0ebc5f, 0xff0ebc5f, 0xff00a9bb,
                                0xff3c90ff, 0xff3186ff},
                        new float[]{.20f, .26f, .29f, .33f, .39f, .44f, .49f,
                                .57f, .61f, .67f, .74f, .78f, .82f, .90f},
                        Shader.TileMode.CLAMP);
            }
            paint.setShader(gradient);
            // Draw a feathered wave along the lower edge; leave labels and buttons readable.
            float amplitude = Math.min(height * .36f, (2.4f + 32f * level) * density);
            for (int layer = 0; layer < 6; layer++) {
                float scale = 1f - layer * .12f;
                wave.reset();
                wave.moveTo(0, height);
                for (int x = 0; x <= width; x += Math.max(1, width / 80)) {
                    float envelope = (float) Math.sin(Math.PI * x / width);
                    float oscillation = .7f + .3f * (float) Math.sin(x * 7f / width + phase * Math.PI * 2);
                    wave.lineTo(x, height - (2f * density + amplitude * scale * envelope * oscillation));
                }
                wave.lineTo(width, height);
                wave.close();
                paint.setAlpha(opacity * (24 + layer * 7) / 255);
                canvas.drawPath(wave, paint);
            }
        }

        void dispose() {
            if (disposed) return;
            disposed = true;
            animator.cancel();
            animator.removeAllUpdateListeners();
            View v = host.get();
            if (v != null) {
                v.getOverlay().remove(this);
                v.removeOnAttachStateChangeListener(this);
                if (v.getViewTreeObserver().isAlive()) v.getViewTreeObserver().removeOnPreDrawListener(this);
            }
        }
        @Override public void onViewDetachedFromWindow(View view) {
            dispose();
            if (ACTIVE.get(view) == this) ACTIVE.remove(view);
        }
        @Override public void onViewAttachedToWindow(View view) { onPreDraw(); }
        @Override public void setAlpha(int alpha) { opacity = alpha; invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
