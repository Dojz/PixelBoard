package com.akshaykadam.pixelboard.extension.rambler;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.util.TypedValue;
import android.view.View;
import java.lang.reflect.Method;

/** Version-specific reads, matching fhf.m/fmd.r in the audited 18.8.3 base. */
final class GboardStockGlowConfig {
    int color = 0xff669df6;
    float grid = .27f, speed = 1;
    boolean gradient;
    long threshold;
    GboardStockGlowConfig(View view) {
        Context context=view.getContext();
        TypedValue accent=new TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.colorAccent,accent,true)
                && accent.type>=TypedValue.TYPE_FIRST_COLOR_INT
                && accent.type<=TypedValue.TYPE_LAST_COLOR_INT) color=accent.data;
        ClassLoader loader=context.getClassLoader();
        try {
            Class<?> slw=loader.loadClass("slw");
            int seed=(Integer)call(slw,"n",null,
                    new Class<?>[]{Resources.Theme.class,int.class,int.class},
                    context.getTheme(),0,2130969828);
            boolean action=(Boolean)call(slw,"z",null,
                    new Class<?>[]{Context.class,int.class},context,2130969024);
            int paletteSize=4;
            if (action) {
                seed=android.os.Build.VERSION.SDK_INT >= 31 ? context.getColor(17170494) : color;
                Class<?> rrp=loader.loadClass("rrp");
                Object theme=call(rrp,"r",null,new Class<?>[]{Context.class},context);
                boolean dynamic=(Boolean)call(rrp,"z",theme,new Class<?>[]{Context.class},context);
                if (!dynamic) {
                    Object provider=call(loader.loadClass("pjh"),"aD",null,
                            new Class<?>[]{Context.class},context);
                    ColorStateList keys=(ColorStateList)call(loader.loadClass("nin"),"a",
                            provider,new Class<?>[]{String.class},".keytop.for-action-key");
                    if (keys!=null) seed=keys.getDefaultColor();
                }
                paletteSize=1;
            }
            if ((seed >>> 24) != 0) color=seed;
            int[] palette=(int[])call(loader.loadClass("owe"),"a",null,
                    new Class<?>[]{int.class,Context.class,int.class},seed,context,paletteSize);
            if (palette.length>1) color=palette[1];
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Keep the Android theme accent if the private palette provider changes.
        }
        try {
            Class<?> config=loader.loadClass("fmd");
            Object instance=call(config,"r",null,new Class<?>[0]);
            grid=(Float)call(config,"k",instance,new Class<?>[0]);
            speed=(Float)call(config,"l",instance,new Class<?>[0]);
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
        try {
            gradient=(Boolean)flag(loader,"aw");
            threshold=(Long)flag(loader,"aj");
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
    }
    private static Object flag(ClassLoader loader,String name) throws ReflectiveOperationException {
        java.lang.reflect.Field field=loader.loadClass("ndf").getDeclaredField(name);
        field.setAccessible(true);
        return call(loader.loadClass("omh"),"g",field.get(null),new Class<?>[0]);
    }
    private static Object call(Class<?> owner,String name,Object target,Class<?>[] types,
                               Object... args) throws ReflectiveOperationException {
        Method method=owner.getDeclaredMethod(name,types);
        method.setAccessible(true);
        return method.invoke(target,args);
    }
}
