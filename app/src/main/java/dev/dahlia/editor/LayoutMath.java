package dev.dahlia.editor;

/** Shared normalized geometry for the editor, stills and GPU export. */
final class LayoutMath {
    static float clamp(float v,float low,float high) {
        return Math.max(low, Math.min(high,v));
    }
    static float scale(float width,float height,float iw,float ih,float fraction) {
        return Math.min(width/iw,height/ih)*fraction;
    }
    static float center(float desired,float span) {
        return clamp(desired,span/2,1-span/2);
    }
    static long musicTime(long position,long start,long length) {
        long elapsed=Math.max(0,position-start);
        return length>0 ? elapsed%length : elapsed;
    }
}
