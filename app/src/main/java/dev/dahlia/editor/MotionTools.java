package dev.dahlia.editor;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.util.*;

final class MotionTools {
    static void grade(Editor e,int index,Timeline.Clip clip){
        LinearLayout page=e.column();
        Dialog box=e.panel("Adjust color",page);
        int[] values=new int[Look.labels.length];
        SeekBar[] bars=new SeekBar[values.length];
        TextView[] labels=new TextView[values.length];
        Runnable refresh=()->{
            for(int i=0;i<values.length;i++){
                values[i]=bars[i].getProgress()-(i==5?0:100);
                labels[i].setText(Look.labels[i]+"   "+values[i]);
            }
            e.stage.grade(new Look(clip.look.zoom,values));
        };
        for(int i=0;i<values.length;i++){
            labels[i]=e.label(page,Look.labels[i],14,26);
            SeekBar bar=bars[i]=new SeekBar(e);
            bar.setContentDescription(Look.labels[i]);bar.setMax(i==5?100:200);
            bar.setProgress(clip.look.value(i)+(i==5?0:100));
            e.listen(bar,v->refresh.run());page.addView(bar,-1,e.dp(42));
        }
        refresh.run();
        e.button(page,"Reset color",false,()->{
            for(int i=0;i<bars.length;i++)bars[i].setProgress(i==5?0:100);
            refresh.run();
        });
        CheckBox all=QuickEdits.check(e,page,"Apply to all main clips",false);
        box.setOnDismissListener(d->{if(e.stage!=null&&e.stage.clip!=null)e.stage.grade(e.stage.clip.look);});
        e.button(page,"Apply color",true,()->{
            List<Timeline.Clip> list=new ArrayList<>(e.draft.timeline.clips);
            for(int i=0;i<list.size();i++)if(i==index||all.isChecked()){
                Timeline.Clip c=list.get(i);list.set(i,c.styled(new Look(c.look.zoom,values)));
            }
            box.dismiss();
            e.strip.timeline=e.history.current=e.draft.timeline=new Timeline(list);e.update();
        });
        box.show();
    }
    static List<Timeline.Clip> ramp(Timeline.Clip c,float[] rates){
        int span=c.to-c.from;
        int n=Math.min(9,span/250);
        if(n<3)throw new IllegalArgumentException("Use a clip with at least 0.75 s of source video.");
        if(n%2==0)n--;
        List<Timeline.Clip> pieces=new ArrayList<>();
        for(int k=0;k<n;k++){
            float u=2f*k/(n-1);
            int j=Math.min(1,(int)u);
            float rate=Math.round(100*(rates[j]+(rates[j+1]-rates[j])*(u-j)))/100f;
            int start=c.from+(int)((long)span*k/n),end=c.from+(int)((long)span*(k+1)/n);
            Timeline.Clip piece=c.region(start,end);
            if((end-start)/rate<80)throw new IllegalArgumentException("Use a longer clip or slower curve.");
            pieces.add(piece.with(rate,c.rotation,c.mute,c.fill,piece.fadeIn,piece.fadeOut));
        }
        return pieces;
    }
    static void curve(Editor e,int index,Timeline.Clip c){
        LinearLayout page=e.column();Dialog box=e.panel("Speed curve",page);
        e.label(page,"Creates editable speed sections. Undo restores the original clip.",14,56);
        String[] names={"Start","Middle","End"};
        TextView[] titles=new TextView[3];SeekBar[] bars=new SeekBar[3];
        float[] rates=new float[3];
        TextView summary=e.label(page,"",14,48);
        List<Timeline.Clip> parts=new ArrayList<>();
        Runnable refresh=()->{
            for(int i=0;i<3;i++){
                rates[i]=ClipControls.rate(bars[i].getProgress());
                titles[i].setText(names[i]+"   "+rates[i]+"×");
            }
            parts.clear();
            try{
                parts.addAll(ramp(c,rates));Timeline t=new Timeline(parts);
                summary.setText(parts.size()+" sections   ·   "+e.time(t.total));
            }catch(IllegalArgumentException ex){parts.clear();summary.setText(ex.getMessage());}
        };
        for(int i=0;i<3;i++){
            titles[i]=e.label(page,names[i],15,30);
            SeekBar b=bars[i]=new SeekBar(e);b.setMax(98);b.setProgress(ClipControls.step(c.speed));b.setContentDescription(names[i]);
            page.addView(b,-1,e.dp(46));e.listen(b,v->refresh.run());
        }
        LinearLayout row=e.row(page);
        e.button(row,"Speed up",false,()->{bars[0].setProgress(18);bars[1].setProgress(38);bars[2].setProgress(58);refresh.run();});
        e.button(row,"Slow middle",false,()->{bars[0].setProgress(18);bars[1].setProgress(8);bars[2].setProgress(18);refresh.run();});
        refresh.run();
        e.button(page,"Apply curve",true,()->{
            if(parts.isEmpty()){e.toast(summary.getText().toString());return;}
            Timeline t=e.draft.timeline;
            List<Timeline.Clip> list=new ArrayList<>(t.clips);list.remove(index);list.addAll(index,parts);
            try{Timeline next=new Timeline(list);box.dismiss();e.change(next,t.offsets[index]);}
            catch(IllegalArgumentException ex){e.toast("Timeline too long");}
        });
        box.show();
    }
    static Timeline freeze(Timeline t,int pos,String path){
        int i=t.index(pos),src=t.sourceTime(pos);
        Timeline.Clip c=t.clips.get(i);
        List<Timeline.Clip> list=new ArrayList<>(t.clips);list.remove(i);
        if(src>c.from&&c.local(src-c.from)>=40)list.add(i++,c.region(c.from,src));
        else src=c.from;
        list.add(i++,new Timeline.Clip(path,0,2000,"image/png",1,c.rotation,false,c.fill,0,0,c.shiftX,c.shiftY,false,c.look));
        if(src<c.to)list.add(i,c.region(src,c.to));
        return new Timeline(list);
    }
    static Bitmap frame(Editor e,Timeline.Clip clip,int src,int max)throws Exception{
        try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
            r.setDataSource(e,Uri.parse(clip.uri));
            return r.getScaledFrameAtTime(src*1000L,MediaMetadataRetriever.OPTION_CLOSEST,max,max);
        }
    }
    static void freeze(Editor e){
        Timeline t=e.draft.timeline;int pos=e.strip.getProgress();
        Timeline.Clip clip=t.clips.get(t.index(pos));
        e.toast("Capturing frame…");
        e.io.execute(()->{
            try{
                Bitmap b=frame(e,clip,t.sourceTime(pos),2160);
                if(b==null)throw new IOException();
                File f=File.createTempFile("freeze-", ".png",e.getFilesDir());
                try(OutputStream out=new FileOutputStream(f)){
                    if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();
                }finally{b.recycle();}
                Timeline next=freeze(t,pos,Uri.fromFile(f).toString());
                e.main.post(()->{
                    if(!e.isDestroyed()&&e.draft!=null&&e.draft.timeline==t)e.change(next,pos);
                });
            }catch(Exception ex){e.main.post(()->e.toast("Could not capture this frame."));}
        });
    }
}
