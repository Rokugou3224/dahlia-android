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
    static void follow(ExoPlayer side,long target,long loop,boolean force){
        float speed=side.getPlaybackParameters().speed;
        if(force || !side.getPlayWhenReady()){
            if(speed!=1)side.setPlaybackSpeed(1);
            if(Math.abs(difference(target,side.getCurrentPosition(),loop))>15)side.seekTo(target);
            if(!side.getPlayWhenReady())side.play();
        }else if(side.isPlaying()){
            float next=rate(difference(target,side.getCurrentPosition(),loop),speed);
            if(next!=speed)side.setPlaybackSpeed(next);
        }
    }
}
