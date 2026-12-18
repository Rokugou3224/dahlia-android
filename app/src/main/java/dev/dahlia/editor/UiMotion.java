package dev.dahlia.editor;

import android.animation.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;

final class UiMotion {
    static final int FULL=2, REDUCED=1, OFF=0;
    static final String[] modes={"Off","Reduced","Full"};
    static int mode(Editor e){return e.prefs().getInt("uiMotion",FULL);}
    static int active(Editor e){return ValueAnimator.areAnimatorsEnabled()?mode(e):OFF;}
    static void enter(Editor e,View v,int ms,int distance){
        int m=active(e);
        v.animate().cancel();v.setTranslationY(0);v.setAlpha(1);
        if(m==OFF)return;
        v.setAlpha(.35f);
        if(m==FULL)v.setTranslationY(e.dp(distance));
        v.animate().alpha(1).translationY(0).setDuration(m==FULL?ms:110)
            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }
    static void settings(PreferencesPage p,Runnable back){
        Editor e=p.e;
        p.page("Animations",back);
        p.note("Full adds movement and loading effects. Reduced uses short fades. Off skips Dahlia’s interface animations. Video effects stay the same.");
        LinearLayout row=e.row(p.content);
        for(int i=2;i>=0;i--){
            int choice=i;
            e.button(row,modes[i],mode(e)==i,()->{
                e.prefs().edit().putInt("uiMotion",choice).apply();
                settings(p,back);
            });
        }
        Switch launch=new Switch(e);launch.setText("Opening animation");launch.setTextColor(e.palette.text);
        launch.setMinHeight(e.dp(56));launch.setChecked(e.enabled("Opening animation"));
        launch.setOnCheckedChangeListener((v,on)->e.prefs().edit().putBoolean("Opening animation",on).apply());
        p.content.addView(launch,-1,-2);
        p.note("The flower blooms for 850 ms on a fresh launch in Full mode. Tap anywhere to skip.");
        if(!ValueAnimator.areAnimatorsEnabled())p.note("Android has disabled animations on this device.");
        e.button(p.content,"Replay animation",true,()->{
            if(active(e)==OFF){e.toast("Animations are off");return;}
            play(e,(ViewGroup)p.d.getWindow().getDecorView());
        });
    }
    static void play(Editor e,ViewGroup host){
        if(active(e)==OFF || !host.isAttachedToWindow())return;
        Intro flower=new Intro(e,host);
        host.addView(flower,new ViewGroup.LayoutParams(-1,-1));
        flower.postOnAnimation(()->{if(flower.isAttachedToWindow())flower.start();});
    }
    static final class Intro extends FrameLayout {
        final ValueAnimator clock=ValueAnimator.ofFloat(0,1);
        final ViewGroup host;
        final Bloom mark;
        final boolean full;
        Intro(Editor e,ViewGroup h){
            super(e);host=h;full=active(e)==FULL;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            setBackgroundColor(e.palette.base);
            mark=new Bloom(e,true);
            addView(mark,new LayoutParams(e.dp(156),e.dp(156),Gravity.CENTER));
            clock.setDuration(full?850:150);
            clock.setInterpolator(new android.view.animation.LinearInterpolator());
            clock.addUpdateListener(a->frame((float)a.getAnimatedValue()));
            clock.addListener(new AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(Animator a){if(getParent()==host)host.removeView(Intro.this);}
            });
            frame(0);
        }
        void frame(float t){
            if(!full){setAlpha(1-t);return;}
            float u=Math.min(1,t*1.55f),r=(1-u)*(1-u)*(1-u);
            float scale=1-.83f*r+.07f*(float)Math.sin(Math.PI*u);
            mark.setScaleX(scale);mark.setScaleY(scale);mark.setRotation(-65*r);
            mark.bloom(t);
            setAlpha(Math.min(1,(1-t)*850/200));
        }
        void start(){clock.start();}
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                setAlpha(0);host.post(()->host.removeView(this));
            }
            return false;
        }
        @Override protected void onDetachedFromWindow(){
            clock.removeAllListeners();clock.cancel();super.onDetachedFromWindow();
        }
    }
    static View shimmer(Editor e){
        return new View(e){
            final Paint paint=new Paint();
            final Matrix shift=new Matrix();
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
                if(w>0)paint.setShader(new LinearGradient(0,0,w,0,new int[]{e.palette.card,e.palette.accent,e.palette.card},null,Shader.TileMode.CLAMP));
            }
            @Override protected void onDraw(Canvas c){
                if(active(e)!=FULL||paint.getShader()==null)return;
                shift.setTranslate(getWidth()*(getDrawingTime()%1100/550f-1),0);
                paint.getShader().setLocalMatrix(shift);
                c.drawRoundRect(0,0,getWidth(),getHeight(),getHeight()/2f,getHeight()/2f,paint);
                postInvalidateOnAnimation();
            }
        };
    }
    static void export(Editor e,LinearLayout panel){
        if(active(e)!=FULL)return;
        Bloom mark=new Bloom(e,true);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(e.dp(54),e.dp(54));lp.gravity=Gravity.CENTER;
        panel.addView(mark,lp);
        ObjectAnimator spin=ObjectAnimator.ofFloat(mark,"rotation",0,360);
        spin.setDuration(4000);spin.setRepeatCount(ValueAnimator.INFINITE);
        spin.setInterpolator(new android.view.animation.LinearInterpolator());
        mark.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){spin.start();}
            public void onViewDetachedFromWindow(View v){spin.cancel();}
        });
    }
}
