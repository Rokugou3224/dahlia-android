package dev.dahlia.editor;

import android.app.Dialog;
import android.widget.*;
import java.util.*;

final class Beats {
    final Editor e;
    final MusicMix mix;
    final int at;
    final Dialog box;
    final LinearLayout page;
    Beats(Editor e){
        this.e=e;mix=e.draft.mix;at=e.strip.getProgress();page=e.column();box=e.panel("Beat markers",page);
    }
    void stop(){if(e.detector!=null){e.detector.stopped=true;e.detector=null;}}
    void done(){stop();box.dismiss();e.update();}
    void correct(double factor){
        double next=mix.bpm*factor;
        if(next<30||next>300){e.toast("Tempo must stay within 30–300 BPM.");return;}
        stop();box.dismiss();
        e.applyBeats(BeatEdit.pulses(e.duration,next,mix.anchor,mix.divisions),next,mix.anchor,false,mix.divisions);
    }
    void show(){
        e.pause();
        e.label(page,mix.beats.size()+" markers · "+e.time(at),15,38);
        CheckBox snap=new CheckBox(e);snap.setText("Snap to beats");snap.setTextColor(e.palette.text);
        snap.setChecked(mix.snap);page.addView(snap);
        String[] modes={"Minimal","Full","Hidden"};
        android.widget.TextView guides=e.button(page,"Beat guides · "+modes[e.draft.beatView],false,()->{});
        guides.setOnClickListener(v->{e.draft.beatView=(e.draft.beatView+1)%3;
            guides.setText("Beat guides · "+modes[e.draft.beatView]);e.strip.invalidate();e.persist();});
        snap.setOnCheckedChangeListener((v,on)->{mix.snap=on;e.persist();});
        if(mix.bpm>0){
            e.label(page,String.format(Locale.US,"Tempo · %.1f BPM",mix.bpm),15,38);
            LinearLayout adjust=e.row(page);
            e.button(adjust,"÷2 tempo",false,()->correct(.5));
            e.button(adjust,"×2 tempo",false,()->correct(2));
        }
        if(!mix.beats.isEmpty())e.button(page,"Beat cut · new project",false,()->{box.dismiss();BeatEdit.show(e);});
        if(mix.bpm>0){
            e.label(page,"Grid subdivisions · bold lines mark groups of four beats from the anchor.",14,64);
            LinearLayout grid=e.row(page);
            for(int n:new int[]{1,2,4})e.button(grid,n==1?"Beat":"1/"+n,mix.divisions==n,()->{
                box.dismiss();e.applyBeats(BeatEdit.pulses(e.duration,mix.bpm,mix.anchor,n),mix.bpm,mix.anchor,false,n);
            });
            e.button(page,"Set downbeat at playhead",false,()->{
                box.dismiss();e.applyBeats(BeatEdit.pulses(e.duration,mix.bpm,at,mix.divisions),mix.bpm,at,false,mix.divisions);
            });
        }
        if(e.song==null)e.label(page,"Add loop music in Audio to unlock detection and sensitivity.",14,60);
        if(e.song!=null){
            e.slider(page,"Detection sensitivity",mix.sensitivity,0,v->{stop();mix.sensitivity=v;});
            e.label(page,"Higher sensitivity finds quieter hits. BPM grid estimates a steady tempo. Transients follow sharp attacks, Bass follows low hits and Snare range follows higher hits.",14,108);
            CheckBox replace=new CheckBox(e);replace.setText("Reset manual edits and deleted beats");replace.setTextColor(e.palette.text);page.addView(replace);
            String[] names={"BPM grid","Transients","Bass","Snare range"};
            LinearLayout row=null;
            for(int i=0;i<4;i++){
                if(i%2==0)row=e.row(page);
                int mode=i;e.button(row,names[i],i==0,()->{box.dismiss();e.detectBeats(mode,replace.isChecked());});
            }
            if(at>0&&e.duration-at>=3000)e.button(page,"Analyze from here · up to 30 s",false,()->{
                box.dismiss();e.detectRange(at,Math.min(30000,e.duration-at),replace.isChecked());
            });
        }
        e.button(page,"Tap tempo or enter BPM",false,()->{box.dismiss();tempo();});
        LinearLayout edit=e.row(page);
        e.button(edit,"Add here",true,()->{
            if(mix.beats.size()>=10000){e.toast("Marker limit reached.");return;}
            mix.removed.remove(at);mix.beats.add(at);mix.manual.add(at);done();
        });
        Integer a=mix.beats.floor(at),b=mix.beats.ceiling(at);
        Integer near=a==null?b:b==null||at-a<=b-at?a:b;
        if(near!=null){
            e.button(edit,"Delete nearest",false,()->{mix.erase(near);done();});
            e.button(page,"Move "+e.time(near)+" to playhead",false,()->{
                mix.erase(near);mix.removed.remove(at);mix.beats.add(at);mix.manual.add(at);done();
            });
            LinearLayout nav=e.row(page);
            for(int sign:new int[]{-1,1})e.button(nav,sign<0?"‹ Previous":"Next ›",false,()->{
                Integer t=sign<0?mix.beats.lower(at):mix.beats.higher(at);
                if(t==null||t>e.duration){e.toast("No further beat.");return;}
                box.dismiss();e.seek(t);new Beats(e).show();
            });
            e.button(page,"Clear beat markers",false,()->{mix.clearBeats();done();});
        }
        if(e.detector!=null)e.button(page,"Cancel analysis",false,this::done);
        box.setOnDismissListener(x->{if(e.draft!=null)e.persist();});box.show();
    }
    void tempo(){
        LinearLayout p=e.column();Dialog d=e.panel("Tempo",p);
        e.label(p,"Tap in rhythm or enter 30–300 BPM. The grid aligns to the playhead and keeps manual markers.",14,80);
        EditText field=new EditText(e);field.setTextColor(e.palette.text);
        field.setInputType(8194);field.setText("120");field.setSelectAllOnFocus(true);p.addView(field);
        ArrayList<Long> taps=new ArrayList<>();
        e.button(p,"Tap beat",true,()->{
            long now=android.os.SystemClock.elapsedRealtime();
            if(!taps.isEmpty()&&now-taps.get(taps.size()-1)>2100)taps.clear();
            taps.add(now);if(taps.size()>9)taps.remove(0);
            if(taps.size()>1)field.setText(String.format(Locale.US,"%.1f",60000.*(taps.size()-1)/Math.max(1,now-taps.get(0))));
            else e.toast("Keep tapping");
        });
        e.button(p,"Apply grid",false,()->{
            double bpm=0;
            try{bpm=Double.parseDouble(field.getText().toString().replace(',','.'));}catch(Exception ignored){}
            if(!(bpm>=30&&bpm<=300)){e.toast("Enter 30–300 BPM.");return;}
            stop();d.dismiss();e.applyBeats(Rhythm.grid(e.duration,bpm,at),bpm,at,false);
        });
        d.show();
    }
}
