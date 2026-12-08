package com.akshaykadam.pixelboard.extension.rambler;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Color;
import android.graphics.Shader;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {29, 30, 31, 32}, manifest = Config.NONE)
public class GboardSkiaShaderTest {
    @Test public void constructingAndConfiguringGraphDoesNotLoadNativeLibrary() {
        // The ARM64 library cannot load in this desktop process. Startup, settings
        // and original shader constructors must work without initializing it.
        try (GboardSkiaShader leaf=new GboardSkiaShader("layout(color) uniform half4 c; half4 main(float2 p) { return c; }");
             GboardSkiaShader mask=new GboardSkiaShader("uniform shader input_shader; half4 main(float2 p) { return input_shader.eval(p); }")) {
            leaf.setColorUniform("c",Color.BLUE);
            mask.setInputShader("input_shader",leaf);
            assertTrue(mask instanceof Shader);
        }
    }

    @Test public void lookupTableFilterDoesNotCallMissingAndroid33Api() {
        Bitmap bitmap=Bitmap.createBitmap(2,1,Bitmap.Config.ARGB_8888);
        BitmapShader shader=new BitmapShader(bitmap,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
        GboardSkiaShader.setBitmapFilterMode(shader,2);
        bitmap.recycle();
    }

    @Test @Config(sdk=30) public void missingSystemAccentFallsBackWithoutBreakingFactory() {
        int color=GboardSkiaShader.getThemeColor(RuntimeEnvironment.getApplication(),17170494);
        assertEquals(255,Color.alpha(color));
    }
}

