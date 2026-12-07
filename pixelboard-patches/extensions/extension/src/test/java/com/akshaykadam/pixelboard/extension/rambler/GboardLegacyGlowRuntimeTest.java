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
    public void usesStockBlueRedGreenGradientPositions() {
        View view = new View(RuntimeEnvironment.getApplication());
        GboardLegacyGlowRuntime.Glow glow = new GboardLegacyGlowRuntime.Glow(view);
        glow.setBounds(0, 0, 1000, 80);
        Bitmap bitmap = Bitmap.createBitmap(1000, 80, Bitmap.Config.ARGB_8888);
        glow.draw(new Canvas(bitmap));
        int blue = bitmap.getPixel(100, 79);
        int red = bitmap.getPixel(350, 79);
        int green = bitmap.getPixel(750, 79);
        assertTrue(Color.alpha(blue) > 0 && Color.blue(blue) > Color.red(blue));
        assertTrue(Color.alpha(red) > 0 && Color.red(red) > Color.green(red) * 2);
        assertTrue(Color.alpha(green) > 0 && Color.green(green) > Color.red(green) * 2);
        glow.dispose();
        bitmap.recycle();
    }

    @Test @Config(sdk = 30) @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void drawsColoredPixelsAndLeavesTextAreaClear() {
        View view = new View(RuntimeEnvironment.getApplication());
        GboardLegacyGlowRuntime.Glow glow = new GboardLegacyGlowRuntime.Glow(view);
        glow.setBounds(0, 0, 400, 80);
        Bitmap bitmap = Bitmap.createBitmap(400, 80, Bitmap.Config.ARGB_8888);
        glow.draw(new Canvas(bitmap));
        assertEquals(0, Color.alpha(bitmap.getPixel(200, 2)));
        int colored = 0;
        for (int x = 20; x < 380; x++) {
            int pixel = bitmap.getPixel(x, 79);
            if (Color.alpha(pixel) > 0 && (Color.red(pixel) != Color.green(pixel)
                    || Color.green(pixel) != Color.blue(pixel))) colored++;
        }
        assertTrue("Expected a visible multicolor strip", colored > 200);
        glow.dispose();
    }
}
