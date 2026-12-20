package dev.dahlia.editor;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Native seek semantics with a button-shaped fill and an always visible time. */
final class FadeControl extends SeekBar {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final String title;
    private final int limit;
    private String value;
    int millis(){return Math.min(limit,getProgress()*50);}
    void setMillis(int ms){setProgress((Math.min(limit,ms)+25)/50);}
    FadeControl(Editor e,LinearLayout parent,boolean intro,int length,int initial,Editor.Change change){
        super(e);
        dp=getResources().getDisplayMetrics().density;
        title=intro?"Fade in":"Fade out";
        limit=Math.min(10000,length);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setThumb(null);setProgressDrawable(null);setBackground(null);
        setPadding(e.dp(9),0,e.dp(9),0);
        setMax((limit+49)/50);setKeyProgressIncrement(1);
        setMillis(initial);
        describe(initial);
        setOnSeekBarChangeListener(new OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int n,boolean user){
                describe(millis());change.apply(millis());invalidate();
            }
        });
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,e.dp(64),1);
        params.setMargins(e.dp(4),e.dp(5),e.dp(4),e.dp(5));
        parent.addView(this,params);
    }
    private void describe(int ms){
        value=ms==0?"Off":String.format(Locale.US,"%.2f s",ms/1000f);
        setContentDescription(title+" "+value);
        if(android.os.Build.VERSION.SDK_INT>=30)setStateDescription(value);
    }
    @Override protected synchronized void onDraw(Canvas c){
        float w=getWidth(),h=getHeight(),r=16*dp;
        float x=9*dp+(w-18*dp)*getProgress()/getMax();
        paint.setColor(0xff1b1c1e);c.drawRoundRect(0,0,w,h,r,r,paint);
        paint.setColor(0xff693856);
        if(getProgress()>0)c.drawRoundRect(0,0,Math.min(w,x+7*dp),h,r,r,paint);
        paint.setTextAlign(Paint.Align.CENTER);paint.setColor(Color.WHITE);
        paint.setTextSize(14*dp);paint.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText(title,w/2,21*dp,paint);
        paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(13*dp);
        c.drawText(value,w/2,39*dp,paint);
        paint.setColor(0x55ffffff);c.drawRoundRect(9*dp,h-12*dp,w-9*dp,h-10*dp,dp,dp,paint);
        paint.setColor(((Editor)getContext()).palette.accent);c.drawCircle(x,h-11*dp,5*dp,paint);
    }
}
