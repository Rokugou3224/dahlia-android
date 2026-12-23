package dev.dahlia.editor;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Adjust {
    final Editor e;
    final Timeline timeline;
    final Timeline.Clip clip;
    final int index;
    final boolean motion;
    final Dialog dialog;
    final TextView value;
    final TextView[] choices;
    final SeekBar bar,hue;
    final LinearLayout rgb;
    final SeekBar[] channels=new SeekBar[3];
    final TextView[] amounts=new TextView[3];
    int dark,light;
    Look graded(Look src){return src.colors(color).tones(dark,light);}
    final CheckBox all;
    final int[] color=new int[Look.labels.length];
    int selected,duration;
    ValueAnimator animation;
    static void open(Editor e,boolean motion){
        e.pause();
        Timeline t=e.draft.timeline;
        int pos=e.strip.getProgress();
        if(pos>=t.total && e.duration>t.total){e.toast("Select a main clip first.");return;}
        new Adjust(e,t.index(pos),motion).show();
    }
    Adjust(Editor e,int index,boolean motion){
        this.e=e;this.index=index;this.motion=motion;
        timeline=e.draft.timeline;clip=timeline.clips.get(index);
        for(int i=0;i<color.length;i++)color[i]=clip.look.value(i);
        duration=clip.look.ms;dark=clip.look.shadowHue;light=clip.look.lightHue;
        selected=motion?clip.look.entrance:0;
        dialog=new Dialog(e,e.palette.light?android.R.style.Theme_Material_Light_Dialog_NoActionBar:android.R.style.Theme_Material_Dialog_NoActionBar);
        LinearLayout panel=e.column();
        panel.setBackgroundColor(e.palette.base);
        panel.setPadding(e.dp(8),0,e.dp(8),e.dp(6));
        LinearLayout top=e.row(panel);
        e.button(top,"Cancel",false,dialog::dismiss);
        e.label(top,motion?"Entrance":"Adjust",16,46);
        e.button(top,"Apply",true,this::apply);
        HorizontalScrollView scroll=new HorizontalScrollView(e);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row=new LinearLayout(e);scroll.addView(row);
        panel.addView(scroll,-1,e.dp(52));
        String[] labels=motion?Look.entrances:Look.labels;
        choices=new TextView[labels.length];
        for(int i=0;i<labels.length;i++){
            if(i==11||i==12)continue;
            int id=i;
            TextView chip=new TextView(e);choices[i]=chip;
            chip.setGravity(Gravity.CENTER);chip.setPadding(e.dp(14),0,e.dp(14),0);
            chip.setTextSize(15);chip.setOnClickListener(v->select(id));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,e.dp(46));
            lp.setMargins(e.dp(3),e.dp(3),e.dp(3),0);row.addView(chip,lp);
        }
        value=e.label(panel,"",15,26);value.setTextColor(e.palette.accent);
        value.setOnClickListener(v->{
            if(motion)EditorTools.number(e,"Entrance duration in milliseconds",duration,100,3000,n->{duration=n;select(selected);});
            else EditorTools.number(e,Look.labels[selected],color[selected],selected==5||selected>=13?0:-100,100,n->{color[selected]=n;select(selected);e.stage.grade(graded(clip.look));});
        });
        bar=new SeekBar(e);bar.setThumbTintList(ColorStateList.valueOf(e.palette.accent));
        bar.setProgressTintList(ColorStateList.valueOf(e.palette.accent));
        panel.addView(bar,-1,e.dp(44));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){if(motion)replay();}
            public void onProgressChanged(SeekBar b,int p,boolean user){
                if(!user)return;
                if(motion){
                    int start=timeline.offsets[index];
                    duration=Math.max(100,Math.min(3000,BeatEdit.snap(e.draft.mix,(int)Math.min(Integer.MAX_VALUE,(long)start+100+p*50),35)-start));
                }
                else{color[selected]=p-(selected==5||selected>=13?0:100);e.stage.grade(graded(clip.look));}
                refresh();
            }
        });
        rgb=e.column();
        if(!motion){
            panel.addView(rgb,-1,-2);
            int[] accents=e.palette.light?new int[]{0xffbd2443,0xff08733a,0xff205ac0}:new int[]{0xffff8899,0xff6ade9a,0xff86baff};
            for(int k=0;k<3;k++){
                int id=k+10;
                LinearLayout line=e.row(rgb);
                TextView amount=amounts[k]=e.label(line,"",14,44);
                amount.setLayoutParams(new LinearLayout.LayoutParams(e.dp(100),e.dp(44)));
                amount.setTextColor(accents[k]);
                SeekBar channel=channels[k]=new SeekBar(e);
                channel.setMax(200);channel.setContentDescription(Look.labels[id]);
                channel.setThumbTintList(ColorStateList.valueOf(accents[k]));
                channel.setProgressTintList(ColorStateList.valueOf(accents[k]));
                line.addView(channel,new LinearLayout.LayoutParams(0,e.dp(44),1));
                e.listen(channel,p->{
                    color[id]=p-100;
                    e.stage.grade(graded(clip.look));refresh();
                });
            }
        }
        hue=new SeekBar(e);hue.setMax(359);hue.setContentDescription("Tone hue");
        hue.setProgressDrawable(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xffff0000,0xffffff00,0xff00ff00,0xff00ffff,0xff0000ff,0xffff00ff,0xffff0000}));
        panel.addView(hue,-1,e.dp(40));
        e.listen(hue,v->{
            if(selected<13)return;
            if(selected==13)dark=v;else light=v;
            if(color[selected]==0){color[selected]=35;bar.setProgress(35);}
            e.stage.grade(graded(clip.look));refresh();
        });
        LinearLayout actions=e.row(panel);
        e.button(actions,"Reset",false,()->{Arrays.fill(color,0);duration=500;dark=210;light=38;select(0);});
        if(motion)e.button(actions,"Replay",false,this::replay);
        else e.button(actions,"Compare",false,()->{
            boolean before=!value.isSelected();value.setSelected(before);
            e.stage.grade(before?clip.look:graded(clip.look));
            if(before)value.setText("Before");else refresh();
        });
        all=new CheckBox(e);all.setText("All clips");all.setTextColor(e.palette.text);
        all.setContentDescription("Apply to all main clips");actions.addView(all);
        dialog.setContentView(e.scroll(panel));
        Window w=dialog.getWindow();w.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);w.setDimAmount(0);
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(e.palette.base));
        dialog.setOnDismissListener(d->{
            stop();
            if(e.stage!=null && e.stage.clip!=null){
                e.stage.grade(e.stage.clip.look);
                e.showTime(e.strip.getProgress());
                if(e.stage.clip!=null)e.stage.entrance(e.stage.clip.look,e.strip.getProgress()-e.strip.start,e.stage.clip.length);
            }
        });
    }
    void show(){
        e.pause();dialog.getWindow().setWindowAnimations(0);dialog.show();UiMotion.enter(e,dialog.findViewById(android.R.id.content),180,32);
        int width=e.root.getWidth()-e.safe.left-e.safe.right;
        dialog.getWindow().setLayout(width>0?Math.min(width,e.dp(560)):-1,-2);
        select(selected);
        choices[selected].post(()->choices[selected].requestRectangleOnScreen(
            new android.graphics.Rect(0,0,choices[selected].getWidth(),choices[selected].getHeight()),true));
    }
    void select(int i){
        if(i==11||i==12)i=10;
        rgb.setVisibility(i==10?View.VISIBLE:View.GONE);
        bar.setVisibility(i==10?View.GONE:View.VISIBLE);
        if(i==10)for(int k=0;k<3;k++)channels[k].setProgress(color[k+10]+100);
        hue.setVisibility(i>=13?View.VISIBLE:View.GONE);
        selected=i;if(i>=13)hue.setProgress(i==13?dark:light);bar.setEnabled(!motion||i!=0);
        bar.setMax(motion?58:i==5||i>=13?100:200);
        bar.setProgress(motion?(duration-100)/50:color[i]+(i==5||i>=13?0:100));
        refresh();
        if(motion)replay();
        else{
            e.stage.entrance(clip.look,clip.length,clip.length);
            e.stage.grade(graded(clip.look));
        }
    }
    void refresh(){
        value.setSelected(false);
        String[] labels=motion?Look.entrances:Look.labels;
        for(int i=0;i<choices.length;i++){
            TextView b=choices[i];if(b==null)continue;boolean active=i==selected;
            boolean edited=!motion&&(color[i]!=0||(i==10&&(color[11]!=0||color[12]!=0)));
            b.setText((i==10?"RGB":labels[i])+(edited?" •":""));
            b.setSelected(active);b.setTextColor(active?e.palette.onFill:e.palette.text);
            GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(e.dp(18));
            bg.setColor(active?e.palette.fill:e.palette.card);b.setBackground(bg);
        }
        if(selected==10){
            value.setText("RGB");
            for(int k=0;k<3;k++){
                int n=color[k+10];
                amounts[k].setText(labels[k+10]+"  "+(n>0?"+":"")+n);
            }
            return;
        }
        bar.setContentDescription(motion?"Entrance duration":labels[selected]);
        value.setText(motion?(selected==0?"No animation":Math.min(clip.length,duration)+" ms"+(duration>clip.length?" · limited by clip":"")):
            labels[selected]+"   "+(color[selected]>0?"+":"")+color[selected]+(selected>=13?" · "+(selected==13?dark:light)+"°":""));
    }
    void stop(){if(animation!=null){animation.cancel();animation=null;}}
    void replay(){
        stop();if(e.stage==null||e.stage.clip!=clip)return;
        Look look=clip.look.motion(selected,duration);
        int end=Math.min(duration,clip.length);
        if(selected==0||!ValueAnimator.areAnimatorsEnabled()){e.stage.entrance(look,end,clip.length);return;}
        animation=ValueAnimator.ofInt(0,end);animation.setDuration(end);
        animation.setInterpolator(new android.view.animation.LinearInterpolator());
        animation.addUpdateListener(a->{if(e.stage!=null&&e.stage.clip==clip)e.stage.entrance(look,(int)a.getAnimatedValue(),clip.length);});
        animation.start();
    }
    void apply(){
        stop();
        if(e.draft==null || e.draft.timeline!=timeline){dialog.dismiss();return;}
        List<Timeline.Clip> list=new ArrayList<>(timeline.clips);
        for(int i=0;i<list.size();i++)if(i==index||all.isChecked()){
            Timeline.Clip c=list.get(i);
            list.set(i,c.styled(motion?c.look.motion(selected,duration):graded(c.look)));
        }
        dialog.dismiss();
        e.strip.timeline=e.history.current=e.draft.timeline=new Timeline(list);
        e.update();
    }
}
