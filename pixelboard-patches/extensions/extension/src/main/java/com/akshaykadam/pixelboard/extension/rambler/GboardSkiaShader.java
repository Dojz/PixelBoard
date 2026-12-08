package com.akshaykadam.pixelboard.extension.rambler;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import java.nio.ByteBuffer;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.ImageInfo;
import org.jetbrains.skia.RuntimeEffect;
import org.jetbrains.skia.RuntimeShaderBuilder;
import org.jetbrains.skia.Surface;

/**
 * Executes original SkSL source with a separately bundled Skia runtime.
 * The Android Shader base is a type carrier, not a native HWUI shader. Callers
 * must render through render() rather than installing this object in a Paint.
 * Runtime initialization is lazy so loading this class cannot initialize native
 * code during onboarding or settings startup.
 */
public class GboardSkiaShader extends Shader implements AutoCloseable {
    private final String source;
    private final Map<String, Object> uniforms = new LinkedHashMap<>();
    private final Map<String, Shader> children = new LinkedHashMap<>();
    private final java.util.Set<String> buffers = new java.util.HashSet<>();
    private RuntimeEffect effect;
    private Shader platform;
    private final Map<String,Color> colors = new LinkedHashMap<>();
    private boolean closed;

    public GboardSkiaShader(String source) {
        if (source == null) throw new NullPointerException("shader source");
        this.source = source;
    }

    public void setFloatUniform(String name, float value) { floats(name, new float[]{value}); }
    public void setFloatUniform(String name, float a, float b) { floats(name, new float[]{a,b}); }
    public void setFloatUniform(String name, float a, float b, float c) { floats(name, new float[]{a,b,c}); }
    public void setFloatUniform(String name, float a, float b, float c, float d) { floats(name,new float[]{a,b,c,d}); }
    public void setFloatUniform(String name, float[] values) { floats(name,values.clone()); }
    private void floats(String name, float[] values) { checkOpen(); uniforms.put(name,values); }
    public void setIntUniform(String name, int value) { ints(name,new int[]{value}); }
    public void setIntUniform(String name, int a, int b) { ints(name,new int[]{a,b}); }
    public void setIntUniform(String name, int a, int b, int c) { ints(name,new int[]{a,b,c}); }
    public void setIntUniform(String name, int a, int b, int c, int d) { ints(name,new int[]{a,b,c,d}); }
    public void setIntUniform(String name, int[] values) { ints(name,values.clone()); }
    private void ints(String name, int[] values) { checkOpen(); uniforms.put(name,values); }
    public void setColorUniform(String name, int color) {
        setColorUniform(name,Color.valueOf(color));
    }
    public void setColorUniform(String name, long color) { setColorUniform(name,Color.valueOf(color)); }
    public void setColorUniform(String name, Color color) {
        floats(name,color.convert(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB)).getComponents());
        colors.put(name,color);
    }
    public void setInputShader(String name, Shader shader) {
        checkOpen();
        if (shader == null) throw new NullPointerException("child shader");
        children.put(name,shader);
        buffers.remove(name);
    }
    public void setInputBuffer(String name, android.graphics.BitmapShader shader) {
        setInputShader(name,shader); buffers.add(name);
    }

    private void checkOpen() {
        if (closed) throw new IllegalStateException("Shader is closed");
    }

    /** Produces a premultiplied sRGB image; Canvas applies the original layer blend mode. */
    public Bitmap render(int width, int height) {
        return renderRegion(width, height, 0, 0);
    }

    private Bitmap renderRegion(int width, int height, int left, int top) {
        checkOpen();
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Empty shader bounds");
        try (org.jetbrains.skia.Shader shader = snapshot(width,height,new IdentityHashMap<>());
             Surface surface = Surface.Companion.makeRasterN32Premul(width,height);
             org.jetbrains.skia.Paint paint = new org.jetbrains.skia.Paint();
             org.jetbrains.skia.Bitmap pixels = new org.jetbrains.skia.Bitmap()) {
            paint.setShader(shader);
            surface.getCanvas().clear(0);
            surface.getCanvas().translate(-left, -top);
            surface.getCanvas().drawRect(new org.jetbrains.skia.Rect(left, top, left+width, top+height),paint);
            if (!pixels.allocN32Pixels(width,height,false) || !surface.readPixels(pixels,0,0)) {
                throw new IllegalStateException("Could not read Skia shader pixels");
            }
            // Explicit RGBA bytes avoid platform-dependent Skia N32 channel order.
            ImageInfo info = new ImageInfo(width,height,org.jetbrains.skia.ColorType.RGBA_8888,
                    org.jetbrains.skia.ColorAlphaType.PREMUL,null);
            byte[] rgba = pixels.readPixels(info,width*4,0,0);
            if (rgba == null) throw new IllegalStateException("Could not convert shader pixels");
            Bitmap bitmap = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
            bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(rgba));
            return bitmap;
        }
    }

    private org.jetbrains.skia.Shader snapshot(int width,int height,
            IdentityHashMap<GboardSkiaShader,Boolean> visiting) {
        checkOpen();
        if (visiting.put(this,Boolean.TRUE) != null) throw new IllegalArgumentException("Cyclic shader graph");
        try {
            if (effect == null) effect = RuntimeEffect.Companion.makeForShader(source);
            try (RuntimeShaderBuilder builder = new RuntimeShaderBuilder(effect)) {
                for (Map.Entry<String,Object> entry : uniforms.entrySet()) {
                    String name=entry.getKey(); Object value=entry.getValue();
                    if (value instanceof float[]) builder.uniform(name,(float[])value);
                    else {
                        int[] v=(int[])value;
                        switch(v.length) {
                            case 1: builder.uniform(name,v[0]); break;
                            case 2: builder.uniform(name,v[0],v[1]); break;
                            case 3: builder.uniform(name,v[0],v[1],v[2]); break;
                            case 4: builder.uniform(name,v[0],v[1],v[2],v[3]); break;
                            default: throw new IllegalArgumentException("Unsupported integer uniform length: "+v.length);
                        }
                    }
                }
                for (Map.Entry<String,Shader> entry : children.entrySet()) {
                    Shader child=entry.getValue(); String name=entry.getKey();
                    int childWidth=name.equals("in_gradient_lut")?256:
                            name.equals("inGoogleColorsGradient")?1000:width;
                    int childHeight=name.equals("in_gradient_lut") || name.equals("inGoogleColorsGradient")?1:height;
                    try (org.jetbrains.skia.Shader input = child instanceof GboardSkiaShader
                            ? ((GboardSkiaShader)child).snapshot(width,height,visiting)
                            : importAndroidShader(child,childWidth,childHeight)) {
                        builder.child(name,input);
                    }
                }
                Matrix local=new Matrix();
                if (!getLocalMatrix(local)) return GboardSkiaInterop.makeShader(builder,null);
                float[] m=new float[9]; local.getValues(m);
                return GboardSkiaInterop.makeShader(builder,m);
            }
        } finally { visiting.remove(this); }
    }

    private static org.jetbrains.skia.Shader importAndroidShader(Shader shader,int width,int height) {
        Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        try {
            Paint paint=new Paint(); paint.setShader(shader);
            synchronized (FILTER_MODES) { paint.setFilterBitmap(Integer.valueOf(2).equals(FILTER_MODES.get(shader))); }
            new Canvas(bitmap).drawRect(0,0,width,height,paint);
            ByteBuffer bytes=ByteBuffer.allocate(width*height*4);
            bitmap.copyPixelsToBuffer(bytes);
            ImageInfo info=new ImageInfo(width,height,org.jetbrains.skia.ColorType.RGBA_8888,
                    org.jetbrains.skia.ColorAlphaType.PREMUL,null);
            try (Image image=Image.Companion.makeRaster(info,bytes.array(),width*4)) {
                return GboardSkiaInterop.imageShader(image,paint.isFilterBitmap());
            }
        } finally { bitmap.recycle(); }
    }


    // API-specific types are isolated from the class verified on Android 10-12.
    private static final class Api33 {
        static Shader snapshot(GboardSkiaShader graph, IdentityHashMap<GboardSkiaShader,Boolean> visiting) {
            graph.checkOpen();
            if (visiting.put(graph,Boolean.TRUE) != null) throw new IllegalArgumentException("Cyclic shader graph");
            try {
                if (graph.platform == null) graph.platform=new android.graphics.RuntimeShader(graph.source);
                android.graphics.RuntimeShader result=(android.graphics.RuntimeShader)graph.platform;
                for (Map.Entry<String,Object> entry : graph.uniforms.entrySet()) {
                    Color color=graph.colors.get(entry.getKey());
                    if (color != null) result.setColorUniform(entry.getKey(),color);
                    else if (entry.getValue() instanceof float[]) result.setFloatUniform(entry.getKey(),(float[])entry.getValue());
                    else result.setIntUniform(entry.getKey(),(int[])entry.getValue());
                }
                for (Map.Entry<String,Shader> entry : graph.children.entrySet()) {
                    Shader child=entry.getValue();
                    if (graph.buffers.contains(entry.getKey())) {
                        result.setInputBuffer(entry.getKey(),(android.graphics.BitmapShader)child);
                        continue;
                    }
                    result.setInputShader(entry.getKey(),child instanceof GboardSkiaShader
                            ? snapshot((GboardSkiaShader)child,visiting) : child);
                }
                Matrix matrix=new Matrix(); graph.getLocalMatrix(matrix);
                result.setLocalMatrix(matrix);
                return result;
            } finally { visiting.remove(graph); }
        }
        static void filter(android.graphics.BitmapShader shader,int mode) { shader.setFilterMode(mode); }
    }

    /** Called instead of Canvas.drawRoundRect only in the original glow Drawable. */
    public static void drawRoundRect(Canvas canvas, float left, float top, float right,
            float bottom, float rx, float ry, Paint original) {
        Shader shader=original.getShader();
        if (!(shader instanceof GboardSkiaShader)) {
            canvas.drawRoundRect(left,top,right,bottom,rx,ry,original);
            return;
        }
        GboardSkiaShader graph=(GboardSkiaShader)shader;
        Paint composite=new Paint(original);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            composite.setShader(Api33.snapshot(graph,new IdentityHashMap<>()));
            canvas.drawRoundRect(left,top,right,bottom,rx,ry,composite);
            return;
        }
        int x=(int)Math.floor(left), y=(int)Math.floor(top);
        int width=(int)Math.ceil(right)-x, height=(int)Math.ceil(bottom)-y;
        if (width<=0 || height<=0) return;
        Bitmap pixels=graph.renderRegion(width,height,x,y);
        // Hardware Canvas records the bitmap; it must remain valid until replay.
        // Its Java/native lifetime is retained by the display list, not recycled here.
        android.graphics.BitmapShader texture=new android.graphics.BitmapShader(pixels,
                Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
        Matrix matrix=new Matrix(); matrix.setTranslate(x,y); texture.setLocalMatrix(matrix);
        composite.setShader(texture);
        canvas.drawRoundRect(left,top,right,bottom,rx,ry,composite);
    }

    public static int getThemeColor(android.content.Context context,int resource) {
        try { return context.getColor(resource); }
        catch (android.content.res.Resources.NotFoundException missing) {
            if (android.os.Build.VERSION.SDK_INT>=31 || resource!=17170494) throw missing;
            android.util.TypedValue accent=new android.util.TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.colorAccent,accent,true)) {
                if (accent.resourceId!=0) return context.getColor(accent.resourceId);
                if (accent.type>=android.util.TypedValue.TYPE_FIRST_COLOR_INT &&
                    accent.type<=android.util.TypedValue.TYPE_LAST_COLOR_INT) return accent.data;
            }
            return 0xff8ab4f8;
        }
    }

    public static void setBitmapFilterMode(android.graphics.BitmapShader shader,int mode) {
        if (android.os.Build.VERSION.SDK_INT>=33) Api33.filter(shader,mode);
        // Legacy LUT import uses the Paint's filtering mode (linear for mode 2).
        synchronized (FILTER_MODES) { FILTER_MODES.put(shader,mode); }
    }
    private static final java.util.Map<Shader,Integer> FILTER_MODES=new java.util.WeakHashMap<>();

    @Override public void close() {
        if (closed) return;
        closed=true;
        children.clear(); uniforms.clear(); colors.clear(); buffers.clear(); platform=null;
        if (effect != null) { effect.close(); effect=null; }
    }
}

