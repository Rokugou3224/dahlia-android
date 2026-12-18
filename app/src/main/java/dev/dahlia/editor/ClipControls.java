package dev.dahlia.editor;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.widget.*;
import java.util.Locale;

/** Stage timing and geometry changes until Done, then record one undo step. */
final class ClipControls {
    final Editor e;
    final LinearLayout page;
    final Timeline.Clip clip;
    final TextView summary;
    SeekBar speed,length,in,out;
    int angle;
    boolean muted,crop,followPitch;
    static float rate(int step){return step<=38?(step+2)/20f:step<=98?2+(step-38)/10f:step-90;}
    static int step(float rate){return rate<=2?Math.round(rate*20)-2:rate<=8?38+Math.round((rate-2)*10):90+Math.round(rate);}
    ClipControls(Editor editor,int index,Timeline.Clip c,Dialog box,LinearLayout root){
        e=editor;page=root;clip=c;followPitch=c.followPitch;angle=c.rotation;muted=c.mute;crop=c.fill;
        summary=e.label(page,"",16,40);
        if(c.photo())length=slider("Photo duration",Math.max(600,c.length/100),Math.max(1,c.length/100),1);
        else{
            speed=slider("Playback speed",140,step(c.speed),0);
            QuickEdits.check(e,page,"Change pitch with speed",followPitch)
                .setOnCheckedChangeListener((v,checked)->followPitch=checked);
            LinearLayout rates=e.row(page);
            for(float r:new float[]{.5f,1,2,4})e.button(rates,r==1?"1×":r+"×",false,()->{speed.setProgress(step(r));update();});
        }
        in=slider("Fade in",200,Math.round(c.fadeIn/50f),0);
        out=slider("Fade out",200,Math.round(c.fadeOut/50f),0);
        update();
        LinearLayout options=e.row(page);
        CheckBox fill=QuickEdits.check(e,page,"Center crop",crop);
        fill.setOnCheckedChangeListener((v,b)->crop=b);
        if(!c.photo())QuickEdits.check(e,page,"Mute clip",muted).setOnCheckedChangeListener((v,b)->muted=b);
        TextView rotate=e.button(options,"Rotate · "+angle+"°",false,()->{});
        rotate.setOnClickListener(v->{angle=(angle+90)%360;rotate.setText("Rotate · "+angle+"°");});
        e.button(options,"Reset fades",false,()->{in.setProgress(0);out.setProgress(0);update();});
        int initialIn=in.getProgress(),initialOut=out.getProgress();
        box.findViewById(android.R.id.button1).setOnClickListener(v->{
            int ms=duration();
            int fadeIn=in.getProgress()==initialIn?Math.min(ms,c.fadeIn):fade(in);
            int fadeOut=out.getProgress()==initialOut?Math.min(ms,c.fadeOut):fade(out);
            if(ms==c.length && selectedRate()==c.speed && angle==c.rotation && muted==c.mute &&
                crop==c.fill && followPitch==c.followPitch && fadeIn==c.fadeIn && fadeOut==c.fadeOut){
                box.dismiss();return;
            }
            if(speed!=null&&rate(speed.getProgress())>8&&ms<40){e.toast("Use a longer clip or lower speed.");return;}
            if((long)e.duration-c.length+ms>Integer.MAX_VALUE||ms==Integer.MAX_VALUE){e.toast("Choose a faster speed for this clip.");return;}
            Timeline.Clip next=new Timeline.Clip(c.uri,c.photo()?0:c.from,c.photo()?ms:c.to,c.mime,
                selectedRate(),angle,muted,crop,fadeIn,fadeOut,c.shiftX,c.shiftY,followPitch,c.look);
            box.dismiss();e.replace(index,next);
        });
    }
    float selectedRate(){return speed==null?1:speed.getProgress()==step(clip.speed)?clip.speed:rate(speed.getProgress());}
    int duration(){return length!=null?(length.getProgress()==Math.max(1,clip.length/100)?clip.length:length.getProgress()*100):Math.max(1,Math.round((clip.to-clip.from)/selectedRate()));}
    int fade(SeekBar b){return Math.min(duration(),b.getProgress()*50);}
    SeekBar slider(String name,int max,int progress,int min){
        TextView title=e.label(page,name,14,28);
        SeekBar b=new SeekBar(e);b.setTag(title);b.setContentDescription(name);
        b.setMax(max);b.setMin(min);b.setProgress(progress);
        ColorStateList accent=ColorStateList.valueOf(e.palette.accent);
        b.setProgressTintList(accent);b.setThumbTintList(accent);
        b.setProgressBackgroundTintList(ColorStateList.valueOf(e.palette.muted));
        page.addView(b,-1,e.dp(46));e.listen(b,v->update());return b;
    }
    void update(){
        int ms=duration();summary.setText(e.time(ms)+(speed!=null&&speed.getProgress()>98?"   ·   Original audio off":"   ·   Duration"));
        if(speed!=null)((TextView)speed.getTag()).setText(String.format(Locale.US,"Playback speed   %.2f×",selectedRate()));
        for(SeekBar b:new SeekBar[]{in,out}){
            b.setMax((Math.min(ms,10000)+49)/50);
            ((TextView)b.getTag()).setText(b.getContentDescription()+"   "+(fade(b)==0?"Off":String.format(Locale.US,"%.2f s",fade(b)/1000f)));
        }
    }
}
