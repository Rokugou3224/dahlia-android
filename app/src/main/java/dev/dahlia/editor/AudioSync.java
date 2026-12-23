package dev.dahlia.editor;

import androidx.media3.exoplayer.ExoPlayer;

/** Track project time without continually flushing a playing audio decoder. */
final class AudioSync {
    static long difference(long target,long actual,long loop){
        long delta=target-actual;
        if(loop>0){
            delta%=loop;
            if(delta>loop/2)delta-=loop;
            if(delta< -loop/2)delta+=loop;
        }
        return delta;
    }
    static float rate(long drift,float previous){
        if(Math.abs(drift)<35)return 1;
        // Hysteresis must never continue correcting in the wrong direction after an overshoot.
        if(Math.abs(drift)<85)return (previous-1)*drift>0?previous:1;
        return drift>0?1.025f:.975f;
    }
    // Allow the decoder to settle after a seek. All calls run on the editor thread.
    private static final java.util.WeakHashMap<ExoPlayer,Long> lastSeek=new java.util.WeakHashMap<>();
    static boolean realign(long drift,long sinceSeek){
        return Math.abs(drift)>=240 && sinceSeek>=1500;
    }
    static void follow(ExoPlayer side,long target,long loop,boolean force){
        float speed=side.getPlaybackParameters().speed;
        long drift=difference(target,side.getCurrentPosition(),loop);
        long now=android.os.SystemClock.elapsedRealtime();
        Long last=lastSeek.get(side);
        if(force || !side.getPlayWhenReady() || (side.isPlaying() && realign(drift,last==null?Long.MAX_VALUE:now-last))){
            if(speed!=1)side.setPlaybackSpeed(1);
            if(Math.abs(drift)>15){lastSeek.put(side,now);side.seekTo(target);}
            if(!side.getPlayWhenReady())side.play();
        }else if(side.isPlaying()){
            float next=rate(drift,speed);
            if(next!=speed)side.setPlaybackSpeed(next);
        }
    }
}
