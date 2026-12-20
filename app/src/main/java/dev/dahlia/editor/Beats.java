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
    void show(){
        e.pause();
        e.label(page,mix.beats.size()+" markers · "+e.time(at),15,38);
        CheckBox snap=new CheckBox(e);snap.setText("Snap to beats");snap.setTextColor(e.palette.text);
        snap.setChecked(mix.snap);page.addView(snap);
        snap.setOnCheckedChangeListener((v,on)->{mix.snap=on;e.persist();});
        if(e.song!=null){
            e.slider(page,"Detection sensitivity",mix.sensitivity,0,v->mix.sensitivity=v);
            e.label(page,"Choose a mode to replace the beat markers. Manual timeline bookmarks stay.",14,54);
            String[] names={"BPM grid","Transients","Bass","Snare range"};
            LinearLayout row=null;
            for(int i=0;i<4;i++){
                if(i%2==0)row=e.row(page);
                int mode=i;e.button(row,names[i],i==0,()->{box.dismiss();e.detectBeats(mode);});
            }
        }
        e.button(page,"Tap tempo or enter BPM",false,()->{box.dismiss();tempo();});
        LinearLayout edit=e.row(page);
        e.button(edit,"Add here",true,()->{
            if(mix.beats.size()>=10000){e.toast("Marker limit reached.");return;}
            mix.beats.add(at);done();
        });
        Integer a=mix.beats.floor(at),b=mix.beats.ceiling(at);
        Integer near=a==null?b:b==null||at-a<=b-at?a:b;
        if(near!=null){
            e.button(edit,"Delete nearest",false,()->{mix.beats.remove(near);done();});
            e.button(page,"Move "+e.time(near)+" to playhead",false,()->{
                mix.beats.remove(near);mix.beats.add(at);done();
            });
            LinearLayout nav=e.row(page);
            for(int sign:new int[]{-1,1})e.button(nav,sign<0?"‹ Previous":"Next ›",false,()->{
                Integer t=sign<0?mix.beats.lower(at):mix.beats.higher(at);
                if(t==null||t>e.duration){e.toast("No further beat.");return;}
                box.dismiss();e.seek(t);new Beats(e).show();
            });
            e.button(page,"Clear beat markers",false,()->{mix.beats.clear();done();});
        }
        if(e.detector!=null)e.button(page,"Cancel analysis",false,this::done);
        box.setOnDismissListener(x->{if(e.draft!=null)e.persist();});box.show();
    }
    void tempo(){
        LinearLayout p=e.column();Dialog d=e.panel("Tempo",p);
        e.label(p,"Tap in rhythm or enter 30–300 BPM. The grid aligns to the playhead and replaces existing beats.",14,80);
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
            stop();mix.beats.clear();mix.beats.addAll(Rhythm.grid(e.duration,bpm,at));d.dismiss();e.update();
        });
        d.show();
    }
}
