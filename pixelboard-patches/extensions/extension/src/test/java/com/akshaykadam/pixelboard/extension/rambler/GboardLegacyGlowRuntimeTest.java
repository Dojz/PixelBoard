package com.akshaykadam.pixelboard.extension.rambler;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.widget.FrameLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {29, 30, 31, 32}, manifest = Config.NONE)
public class GboardLegacyGlowRuntimeTest {
    @Test public void startStopPreserveBackgroundAndAllowRestart() {
        View view = new View(RuntimeEnvironment.getApplication());
        ColorDrawable background = new ColorDrawable(Color.DKGRAY);
        view.setBackground(background);
        GboardLegacyGlowRuntime.start(view);
        GboardLegacyGlowRuntime.start(view);
        assertTrue(GboardLegacyGlowRuntime.activeForTests(view));
        assertSame(background, view.getBackground());
        GboardLegacyGlowRuntime.level(view, -10);
        GboardLegacyGlowRuntime.level(view, 200);
        GboardLegacyGlowRuntime.stop(view);
        GboardLegacyGlowRuntime.stop(view);
        assertFalse(GboardLegacyGlowRuntime.activeForTests(view));
        assertSame(background, view.getBackground());
        GboardLegacyGlowRuntime.start(view);
        assertTrue(GboardLegacyGlowRuntime.activeForTests(view));
        GboardLegacyGlowRuntime.stop(view);
    }

    @Test public void detachingKeyboardReleasesOverlay() {
        try (org.robolectric.android.controller.ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class).setup()) {
            FrameLayout root = new FrameLayout(controller.get());
            controller.get().setContentView(root);
            View view = new View(controller.get());
            root.addView(view, new FrameLayout.LayoutParams(400, 60));
            GboardLegacyGlowRuntime.start(view);
            assertTrue(GboardLegacyGlowRuntime.activeForTests(view));
            root.removeView(view);
            assertFalse(GboardLegacyGlowRuntime.activeForTests(view));
        }
    }

    @Test @Config(sdk = 33) public void android13KeepsNativeRenderer() {
        View view = new View(RuntimeEnvironment.getApplication());
        ColorDrawable background = new ColorDrawable(Color.BLACK);
        view.setBackground(background);
        GboardLegacyGlowRuntime.start(view);
        GboardLegacyGlowRuntime.level(view, 100);
        assertFalse(GboardLegacyGlowRuntime.activeForTests(view));
        assertSame(background, view.getBackground());
    }


    @Test @Config(sdk = 30) @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void speakingUsesOneThemeColorAndSoftMask() {
        View view = new View(RuntimeEnvironment.getApplication());
        GboardLegacyGlowRuntime.Glow glow = new GboardLegacyGlowRuntime.Glow(view);
        glow.setBounds(0,0,400,80);
        glow.fadeGradient(0);
        glow.tick(100000);
        Bitmap bitmap=Bitmap.createBitmap(400,80,Bitmap.Config.ARGB_8888);
        glow.draw(new Canvas(bitmap));
        int bottom=bitmap.getPixel(200,79), top=bitmap.getPixel(200,2);
        assertTrue(Color.alpha(bottom)>100);
        assertTrue(Color.alpha(top)<Color.alpha(bottom)/10);
        // Alpha can vary, but the RGB hue must not sweep blue/red/green across the header.
        for (int x=30;x<370;x+=40) {
            int p=bitmap.getPixel(x,79);
            assertTrue(Math.abs(Color.red(p)-Color.red(bottom))<=3);
            assertTrue(Math.abs(Color.green(p)-Color.green(bottom))<=3);
            assertTrue(Math.abs(Color.blue(p)-Color.blue(bottom))<=3);
        }
        glow.dispose();
    }


    @Test @Config(sdk = 30) @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void audioFadesInitialGradientToThemeColorIn300ms() {
        View view=new View(RuntimeEnvironment.getApplication());
        GboardStockGlowConfig settings=new GboardStockGlowConfig(view);
        settings.gradient=true;
        settings.color=0xff669df6;
        GboardLegacyGlowRuntime.Glow glow=new GboardLegacyGlowRuntime.Glow(view,settings);
        glow.setBounds(0,0,400,80);
        Bitmap bitmap=Bitmap.createBitmap(400,80,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        glow.draw(canvas);
        int initial=bitmap.getPixel(140,79);
        assertTrue(Color.red(initial)>Color.blue(initial));
        glow.fadeGradient(0);
        long start=android.os.SystemClock.uptimeMillis();
        glow.tick(start+150);
        bitmap.eraseColor(Color.TRANSPARENT);
        glow.draw(canvas);
        int middle=bitmap.getPixel(140,79);
        glow.tick(start+300);
        bitmap.eraseColor(Color.TRANSPARENT);
        glow.draw(canvas);
        int end=bitmap.getPixel(140,79);
        assertTrue(Color.blue(end)>Color.red(end));
        assertTrue(Color.red(middle)<Color.red(initial) && Color.red(middle)>Color.red(end));
        glow.dispose();
    }

    @Test public void stockMaskMovesWithTimeAndRespondsToLevel() {
        float idle=GboardStockGlowMath.alpha(180,48,400,80,1,0,0,0,.27f);
        float loud=GboardStockGlowMath.alpha(180,48,400,80,1,1,0,0,.27f);
        float moved=GboardStockGlowMath.alpha(180,48,400,80,1,0,-.42f,1.9f,.27f);
        assertTrue(loud>idle);
        assertTrue(Math.abs(moved-idle)>.00001f);
        for (int y=0;y<80;y++) {
            float a=GboardStockGlowMath.alpha(100,y,400,80,1,.7f,-1,2,.27f);
            assertTrue(Float.isFinite(a) && a>=0 && a<=1);
        }
    }

    @Test public void processingAndStopReleaseTheSameOverlay() {
        View view=new View(RuntimeEnvironment.getApplication());
        GboardLegacyGlowRuntime.processing(view);
        assertTrue(GboardLegacyGlowRuntime.activeForTests(view));
        GboardLegacyGlowRuntime.level(view,100);
        GboardLegacyGlowRuntime.stop(view);
        assertFalse(GboardLegacyGlowRuntime.activeForTests(view));
    }
}
