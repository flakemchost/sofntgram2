package com.sofnt.messenger.ui;

/** Heights in pixels. The bitmap can end early, but cannot escape the native header. */
final class ProfileGeometry {
    static int height(int preset,int pixels,int percent,int screen,int natural,int tall) {
        switch (preset) {
            case 0: return Math.max(1,Math.round(natural*.72f));
            case 2: return natural+tall;
            case 3: return Math.max(1,pixels);
            case 4: return Math.max(1,Math.round(screen*Math.max(1,Math.min(100,percent))/100f));
            default: return natural;
        }
    }
    static int padding(int height,int natural,int screen) {
        return Math.max(0,Math.min(height,screen)-natural);
    }
    static int bannerClip(int requested,int natural,int edge) {
        if (edge<=0) return 0;
        if (requested>=natural || natural<=0) return edge;
        return Math.min(requested,Math.round(edge*(requested/(float)natural)));
    }
    static float ringOuter(float side,float stroke,float gap,boolean outside) {
        return outside ? side/2f+gap+stroke : side/2f;
    }
    static float scale(float width,float height,float iw,float ih,boolean cover) {
        return cover ? Math.max(width/iw,height/ih) : Math.min(width/iw,height/ih);
    }
}
