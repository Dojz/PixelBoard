package com.akshaykadam.pixelboard.extension.rambler;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.os.SystemClock;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.LinearInterpolator;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

/** Sampled software port of the stock primary glow shader, for API 29-32. */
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
        if (!ACTIVE.containsKey(view)) start(view);
        Glow glow = ACTIVE.get(view);
        if (glow != null) {
            if (glow.processing) return;
            glow.targetLevel = level < glow.config.threshold ? 0 : Math.max(0, Math.min(100, level)) / 100f;
            glow.fadeGradient(0);
            glow.invalidateSelf();
        }
    }

    public static void processing(View view) {
        if (Build.VERSION.SDK_INT < 29 || Build.VERSION.SDK_INT >= 33 || view == null) return;
        start(view);
        Glow glow = ACTIVE.get(view);
        glow.processing = true;
        glow.targetLevel = -.1f;
        glow.fadeGradient(glow.config.gradient ? 1 : 0);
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
        private final GboardStockGlowConfig config;
        private final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        private final float density;
        private Bitmap bitmap;
        private int[] pixels;
        private float level, targetLevel, moveX, moveZ;
        private float gradientMix, gradientFrom, gradientTarget;
        private long gradientStart, lastFrame;
        private boolean dirty = true;
        private boolean processing;
        private int opacity = 255;
        private boolean disposed;

        Glow(View view) { this(view, new GboardStockGlowConfig(view)); }

        Glow(View view, GboardStockGlowConfig settings) {
            host = new WeakReference<>(view);
            config = settings;
            gradientMix = gradientTarget = config.gradient ? 1 : 0;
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
                long now = SystemClock.uptimeMillis();
                if (now-lastFrame >= 33) {
                    tick(now);
                    invalidateSelf();
                }
            });
        }

        @Override public boolean onPreDraw() {
            View v = host.get();
            if (disposed || v == null) return true;
            if (getBounds().width() != v.getWidth() || getBounds().height() != v.getHeight()) {
                setBounds(0, 0, v.getWidth(), v.getHeight());
                dirty = true;
            }
            boolean visible = v.isAttachedToWindow() && v.isShown();
            if (visible && ValueAnimator.areAnimatorsEnabled() && !animator.isStarted()) {
                animator.start();
            } else if ((!visible || !ValueAnimator.areAnimatorsEnabled()) && animator.isStarted()) {
                animator.cancel();
            }
            return true;
        }

        void fadeGradient(float target) {
            if (gradientTarget == target) return;
            gradientFrom = gradientMix;
            gradientTarget = target;
            gradientStart = SystemClock.uptimeMillis();
        }

        void tick(long now) {
            dirty = true;
            float dt = lastFrame == 0 ? 0 : Math.min(100, Math.max(0, now-lastFrame));
            lastFrame = now;
            level += Math.signum(targetLevel-level)*Math.min(Math.abs(targetLevel-level),.005f*dt);
            moveX += -.21f*dt/1000;
            moveZ += (9*level+1)*.95f*config.speed*dt/1000;
            float t = Math.min(1,Math.max(0,(now-gradientStart)/300f));
            // ValueAnimator's default AccelerateDecelerateInterpolator.
            t = .5f-.5f*(float)Math.cos(Math.PI*t);
            gradientMix = gradientFrom+(gradientTarget-gradientFrom)*t;
        }

        @Override public void draw(Canvas canvas) {
            int width=getBounds().width(), height=getBounds().height();
            if (disposed || width<=0 || height<=0) return;
            int w=Math.min(width,192), h=Math.min(height,48);
            if (bitmap==null || bitmap.getWidth()!=w || bitmap.getHeight()!=h) {
                bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                pixels=new int[w*h];
                dirty=true;
            }
            if (dirty) {
            for (int x=0;x<w;x++) {
                float px=(x+.5f)*width/w;
                int rgb=GboardStockGlowMath.mix(config.color,
                        GboardStockGlowMath.gradient(px/width),gradientMix)&0x00ffffff;
                for (int y=0;y<h;y++) {
                    float py=(y+.5f)*height/h;
                    float a=GboardStockGlowMath.alpha(px,py,width,height,density,
                            level,moveX,moveZ,config.grid);
                    pixels[y*w+x]=(Math.round(255*a)<<24)|rgb;
                }
            }
            bitmap.setPixels(pixels,0,w,0,0,w,h);
            dirty=false;
            }
            paint.setFilterBitmap(true);
            paint.setAlpha(opacity);
            canvas.drawBitmap(bitmap,null,getBounds(),paint);
        }

        void dispose() {
            if (disposed) return;
            disposed = true;
            animator.cancel();
            animator.removeAllUpdateListeners();
            bitmap = null;
            pixels = null;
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
