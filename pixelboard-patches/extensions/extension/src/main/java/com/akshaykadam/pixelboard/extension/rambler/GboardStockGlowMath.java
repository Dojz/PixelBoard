package com.akshaykadam.pixelboard.extension.rambler;

/**
 * Software translation of the 18.8.3 fmb distance/noise shader and flx vertical mask.
 * Coordinates are physical pixels. Sampling resolution does not change the noise scale.
 * Auxiliary stock highlight layers and flx's horizontal entrance/exit choreography are not included.
 */
final class GboardStockGlowMath {
    private GboardStockGlowMath() {}
    static final int[] COLORS = {0xff3186ff, 0xff9378ff, 0xfff96bd6, 0xfffc413f,
            0xfffc413f, 0xffff6b2b, 0xfffec700, 0xffffdb0f, 0xff88de42,
            0xff0ebc5f, 0xff0ebc5f, 0xff00a9bb, 0xff3c90ff, 0xff3186ff};
    static final float[] STOPS = {.20f,.26f,.29f,.33f,.39f,.44f,.49f,
            .57f,.61f,.67f,.74f,.78f,.82f,.90f};
    static int gradient(float x) {
        int i = 1;
        while (i < STOPS.length && x > STOPS[i]) i++;
        if (x <= STOPS[0]) return COLORS[0];
        if (i == STOPS.length) return COLORS[i - 1];
        return mix(COLORS[i - 1], COLORS[i], (x-STOPS[i-1])/(STOPS[i]-STOPS[i-1]));
    }
    static int mix(int a, int b, float t) {
        int r = Math.round(((a>>16)&255)*(1-t)+((b>>16)&255)*t);
        int g = Math.round(((a>>8)&255)*(1-t)+((b>>8)&255)*t);
        int blue = Math.round((a&255)*(1-t)+(b&255)*t);
        return 0xff000000 | r<<16 | g<<8 | blue;
    }
    static float range(float x, float a, float b) {
        float da=x-a, db=x-b;
        return Math.min(Math.abs(da),Math.abs(db))*Math.signum(da*db);
    }
    static float rect(float x,float y,float x1,float y1,float x2,float y2) {
        float dx=range(x,x1,x2),dy=range(y,y1,y2);
        if (dx<0 && dy<0) return Math.max(dx,dy);
        return (float)Math.hypot(Math.max(dx,0),Math.max(dy,0));
    }
    static float noise(float x,float y,float height,float moveX,float moveZ,float grid) {
        return Math.max(0,Math.min(1, .5f+.5f*simplex(
                (x/height+moveX)*grid,y/height*grid,moveZ*grid)));
    }
    static float alpha(float x,float y,float width,float height,float density,
                       float level,float moveX,float moveZ,float grid) {
        // fhf.m: inset=-15dp, corner=38dp, feather=6dp.
        float inset=29*density, corner=38*density, feather=6*density;
        float offset=-(37+20*level)*density;
        float d=rect(x,y-offset,inset,inset,width-inset,height-inset);
        float n=noise(x,y,height,moveX,moveZ,grid);
        float n1=noise(x,height*.5f,height,moveX,moveZ,grid);
        d+=(n1-.5f)*(13+25*level)*density;
        float a=1f/(1f+(float)Math.exp(-(d-corner-feather)/feather/.5f/(1+2*n)));
        // flx.onBoundsChange: y=2h/3, feather=h/3.
        float maskDistance=rect(x,y,0,height*2/3,width,height*2/3+10000);
        float mask=1f/(1f+(float)Math.exp(2*(maskDistance-height/3)/(height/3)));
        return a*mask;
    }
    static float simplex(float x,float y,float z) {
        float skew=(x+y+z)*.3333333f;
        float sx=(float)Math.floor(x+skew),sy=(float)Math.floor(y+skew),sz=(float)Math.floor(z+skew);
        float u=(sx+sy+sz)*.1666667f;
        float cx=x-sx+u,cy=y-sy+u,cz=z-sz+u;
        float ex=cx>=cy?1:0,ey=cy>=cz?1:0,ez=cz>=cx?1:0;
        float ax=ex*(1-ez),ay=ey*(1-ex),az=ez*(1-ey);
        float bx=1-ez*(1-ex),by=1-ex*(1-ey),bz=1-ey*(1-ez);
        return 32*(corner(sx,sy,sz,cx,cy,cz)
                +corner(sx+ax,sy+ay,sz+az,cx-ax+.1666667f,cy-ay+.1666667f,cz-az+.1666667f)
                +corner(sx+bx,sy+by,sz+bz,cx-bx+.3333334f,cy-by+.3333334f,cz-bz+.3333334f)
                +corner(sx+1,sy+1,sz+1,cx-1+.5000001f,cy-1+.5000001f,cz-1+.5000001f));
    }
    static float corner(float x,float y,float z,float cx,float cy,float cz) {
        float w=Math.max(.6f-cx*cx-cy*cy-cz*cz,0);
        if (w==0) return 0;
        // Intentional signed 32-bit wraparound matches the stock integer hash.
        int a=(int)x*1671731+10139267,b=(int)y*1671731+10139267,c=(int)z*1671731+10139267;
        a+=b*c; b+=c*a; c+=a*b;
        a=(10-(a+a/65536)%10)%10;
        b=(10-(b+b/65536)%10)%10;
        c=(10-(c+c/65536)%10)%10;
        a+=b*c; b+=c*a; c+=a*b;
        return w*w*w*w*((float)Math.sin(a)*cx+(float)Math.cos(b)*cy+(float)Math.sin(c)*cz);
    }
}
