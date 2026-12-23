package dev.dahlia.editor;

import android.app.Dialog;
import android.widget.*;
import java.util.*;

final class BeatEdit {
    static Integer nearest(NavigableSet<Integer> marks,int at){
        Integer a=marks.floor(at),b=marks.ceiling(at);
        if(a==null)return b;
        if(b==null)return a;
        return at-a<=b-at?a:b;
    }
    static int snap(MusicMix mix,int ms,int radius){
        Integer t=nearest(mix.beats,ms);
        return mix.snap&&t!=null&&Math.abs(ms-t)<=radius?t:ms;
    }
    static TreeSet<Integer> pulses(int end,double bpm,int anchor,int divisions){
        TreeSet<Integer> out=new TreeSet<>();
        if(bpm<30||bpm>300||divisions<1)return out;
        double step=60000/(bpm*divisions),first=anchor%step;
        for(int n=0;n<10000;n++){
            long t=Math.round(first+n*step);
            if(t>=end)break;
            out.add((int)t);
        }
        return out;
    }
    // Cut a detached copy in source order. Never extend a short source or create empty clips.
    static Timeline rough(Timeline original,NavigableSet<Integer> marks,int every){
        if(every<1||marks.isEmpty())throw new IllegalArgumentException("Add beats first.");
        List<Timeline.Clip> clips=new ArrayList<>();
        int playhead=0;
        for(Timeline.Clip c:original.clips){
            Integer hit=marks.higher(playhead+Math.min(99,Integer.MAX_VALUE-playhead));
            for(int i=1;i<every&&hit!=null;i++)hit=marks.higher(hit);
            Timeline.Clip next=c;
            if(hit!=null&&hit-playhead<c.length){
                int end=c.source(hit-playhead);
                if(end>c.from&&end<c.to)next=c.region(c.from,end);
            }
            clips.add(next);playhead+=next.length;
        }
        if(playhead==original.total)throw new IllegalArgumentException("No clips reach a selected beat. Try a faster cut.");
        return new Timeline(clips);
    }
    static void show(Editor e){
        e.pause();e.persist();
        if(e.draft.timeline.clips.size()<2){e.toast("Add at least two main clips first.");return;}
        LinearLayout page=e.column();Dialog box=e.panel("Beat cut",page);
        e.label(page,"Trim each main clip to the next chosen marker in a new project. Short clips keep their length. Audio and layers keep their original timing.",15,108);
        for(int n:new int[]{1,2,4,8})e.button(page,n==1?"Every marker":"Every "+n+" markers",false,()->{
            try{
                Draft copy=Draft.read(UUID.randomUUID().toString(),e.draft.encode());
                copy.timeline=rough(copy.timeline,copy.mix.beats,n);
                copy.name=copy.name.substring(0,Math.min(240,copy.name.length()))+" · Beat cut";copy.cursor=0;copy.updated=System.currentTimeMillis();
                e.drafts().save(copy.id,copy.encode(),true,ok->{
                    if(e.isDestroyed())return;
                    if(ok){box.dismiss();e.toast("Beat cut saved in Projects. Your original is still open.");}
                    else e.toast("Could not save the copy. Check free storage.");
                });
            }catch(IllegalArgumentException ex){e.toast(ex.getMessage());}
            catch(Exception ex){e.toast("Could not create the edit.");}
        });
        box.show();
    }
}
