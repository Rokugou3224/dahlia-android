package dev.dahlia.editor;

import android.view.*;

/** Foreground layers handle their own touches before the stage receives them. */
final class PreviewGestures implements View.OnTouchListener {
    final Editor e;
    long lastUp;
    int taps,origin;
    float x,y,sx,sy;
    boolean scrub,moving,pinch;
    float span,zoom;
    Timeline.Clip target;
    PreviewGestures(Editor editor){e=editor;}
    void cancel(){
        Stage s=e.stage;
        if(moving&&s.clip!=null)s.offset(s.clip.shiftX,s.clip.shiftY,s.canvas.getWidth(),s.canvas.getHeight());
        target=null;moving=pinch=false;taps=0;
    }
    float shift(float value,int size){
        return e.stage.guides&&Math.abs(value*size)<e.dp(5)?0:LayoutMath.clamp(value,-.9f,.9f);
    }
    public boolean onTouch(View view,MotionEvent event){
        Stage stage=e.stage;
        View canvas=stage.canvas;
        int w=canvas.getWidth(),h=canvas.getHeight();
        float dx=event.getX()-x,dy=event.getY()-y;
        long now=event.getEventTime();
        if(event.getPointerCount()>2||event.getActionMasked()==MotionEvent.ACTION_CANCEL||stage.composing){cancel();return true;}
        if(event.getPointerCount()==2){
            if(target==null||target!=stage.clip||w==0||h==0){cancel();return true;}
            float distance=(float)Math.hypot(event.getX(1)-event.getX(),event.getY(1)-event.getY());
            if(event.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN){
                span=Math.max(1,distance);pinch=true;
                if(!moving){sx=target.shiftX;sy=target.shiftY;}
                moving=true;e.pause();
            }
            if(pinch){
                zoom=LayoutMath.clamp(target.look.zoom*distance/span,1,6);
                stage.transform(sx,sy,zoom,w,h);
            }
            return true;
        }
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(!e.prefs().getBoolean("gestures",false)||now-lastUp>ViewConfiguration.getDoubleTapTimeout()||Math.hypot(dx,dy)>e.dp(44))taps=0;
                pinch=false;taps++;x=event.getX();y=event.getY();scrub=moving=false;origin=e.strip.getProgress();
                target=taps==1&&e.player!=null&&!e.player.getPlayWhenReady()&&x>=canvas.getLeft()&&x<canvas.getRight()&&y>=canvas.getTop()&&y<canvas.getBottom()?stage.clip:null;
                break;
            case MotionEvent.ACTION_MOVE:
                if(pinch)return true;
                if(target!=null&&target==stage.clip&&w>0&&h>0&&(moving||Math.hypot(dx,dy)>e.dp(6))){
                    if(!moving)e.pause();
                    moving=true;sx=shift(target.shiftX+dx/w,w);sy=shift(target.shiftY+dy/h,h);
                    stage.offset(sx,sy,w,h);
                }else if(taps==2&&(scrub||Math.abs(dx)>Math.max(e.dp(10),Math.abs(dy)))){
                    if(!scrub)e.pause();
                    scrub=true;
                    e.seek(e.strip.clampTime(origin+dx*Math.min(15000,e.duration)/Math.max(1,view.getWidth())));
                }
                break;
            case MotionEvent.ACTION_UP:
                lastUp=now;
                if(moving){e.positionClip(target,sx,sy,pinch?zoom:target.look.zoom);pinch=false;moving=false;taps=0;target=null;}
                else if(scrub){e.persist();taps=0;}
                else if(taps==2&&dy>e.dp(48)&&dy>Math.abs(dx)*1.4f){taps=0;e.extractCurrent();}
                else if(Math.hypot(dx,dy)>e.dp(12)||now-event.getDownTime()>450)taps=0;
                else if(taps==3){taps=0;e.pause();e.edit("Split");}
                break;
        }
        return true;
    }
}
