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
        new Adjust(e,index,false).show();
    }
    static List<Timeline.Clip> ramp(Timeline.Clip c,float[] rates){
        int span=c.to-c.from;
        int n=Math.min(9,span/250);
        if(n<3)throw new IllegalArgumentException("Use a clip with at least 0.75 s of source video.");
        if(n%2==0)n--;
        List<Timeline.Clip> pieces=new ArrayList<>();
        for(int k=0;k<n;k++){
            float u=(rates.length-1f)*k/(n-1);
            int j=Math.min(rates.length-2,(int)u);
            float rate=Math.round(100*(rates[j]+(rates[j+1]-rates[j])*(u-j)))/100f;
            int start=c.from+(int)((long)span*k/n),end=c.from+(int)((long)span*(k+1)/n);
            Timeline.Clip piece=c.region(start,end);
            if((end-start)/rate<80)throw new IllegalArgumentException("Use a longer clip or slower curve.");
            pieces.add(piece.with(rate,c.rotation,c.mute,c.fill,k==0?c.fadeIn:0,k==n-1?c.fadeOut:0));
        }
        return pieces;
    }
    static void curve(Editor e,int index,Timeline.Clip c){
        LinearLayout page=e.column();Dialog box=e.panel("Speed curve",page);
        e.label(page,"Creates editable speed sections. Undo restores the original clip.",14,56);
        String[] names=c.to-c.from>=1250?new String[]{"Start","25%","Middle","75%","End"}:new String[]{"Start","Middle","End"};
        TextView[] titles=new TextView[names.length];SeekBar[] bars=new SeekBar[names.length];
        float[] rates=new float[names.length];
        android.view.View graph=new android.view.View(e){
            final android.graphics.Paint pen=new android.graphics.Paint(1);
            @Override protected void onDraw(android.graphics.Canvas canvas){
                int gap=e.dp(12),w=getWidth()-gap*2,h=getHeight()-gap*2;
                pen.setStrokeWidth(e.dp(2));pen.setColor(e.palette.muted);
                float normal=gap+h*(1-18/98f);
                canvas.drawLine(gap,normal,w+gap,normal,pen);
                float x=0,y=0;
                for(int i=0;i<rates.length;i++){
                    float nextX=gap+w*i/(rates.length-1f);
                    float nextY=gap+h*(1-ClipControls.step(rates[i])/98f);
                    pen.setColor(e.palette.accent);
                    if(i>0)canvas.drawLine(x,y,nextX,nextY,pen);
                    canvas.drawCircle(nextX,nextY,e.dp(5),pen);
                    x=nextX;y=nextY;
                }
            }
        };
        graph.setBackgroundColor(e.palette.card);page.addView(graph,-1,e.dp(98));
        TextView summary=e.label(page,"",14,48);
        List<Timeline.Clip> parts=new ArrayList<>();
        Runnable refresh=()->{
            for(int i=0;i<rates.length;i++){
                rates[i]=ClipControls.rate(bars[i].getProgress());
                titles[i].setText(names[i]+"   "+rates[i]+"×");
            }
            graph.invalidate();parts.clear();
            try{
                parts.addAll(ramp(c,rates));Timeline t=new Timeline(parts);
                summary.setText(parts.size()+" sections   ·   "+e.time(t.total));
            }catch(IllegalArgumentException ex){parts.clear();summary.setText(ex.getMessage());}
        };
        for(int i=0;i<rates.length;i++){
            titles[i]=e.label(page,names[i],15,30);
            SeekBar b=bars[i]=new SeekBar(e);b.setMax(98);b.setProgress(ClipControls.step(c.speed));b.setContentDescription(names[i]);
            page.addView(b,-1,e.dp(46));e.listen(b,v->refresh.run());
        }
        String[] presets={"Speed up","Slow middle","Pulse","Reset"};
        int[][] steps={{18,28,38,48,58},{18,13,8,13,18},{18,58,18,58,18},{18,18,18,18,18}};
        for(int k=0;k<4;k+=2){
            LinearLayout row=e.row(page);
            for(int j=k;j<k+2;j++){
                int preset=j;
                e.button(row,presets[j],false,()->{
                    for(int i=0;i<bars.length;i++)
                        bars[i].setProgress(bars.length==3&&preset==2?(i==1?58:18):steps[preset][i*4/(bars.length-1)]);
                    refresh.run();
                });
            }
        }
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
        boolean opening=src==c.from;
        long boundary=c.keyTime(src);
        Look settled=c.look.motion(0,500).withKeys(c.look.keys.slice(boundary,Keys.END));
        Look frozen=(opening?c.look:settled).withKeys(c.look.keys.slice(boundary,boundary));
        list.add(i++,new Timeline.Clip(path,0,2000,"image/png",1,c.rotation,false,c.fill,
            opening?c.fadeIn:0,0,c.shiftX,c.shiftY,false,frozen));
        if(src<c.to)list.add(i,new Timeline.Clip(c.uri,src,c.to,c.mime,c.speed,c.rotation,c.mute,
            c.fill,0,c.fadeOut,c.shiftX,c.shiftY,c.followPitch,settled));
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
            File pending=null;
            try{
                Bitmap b=frame(e,clip,t.sourceTime(pos),2160);
                if(b==null)throw new IOException();
                try{
                    pending=File.createTempFile("freeze-", ".png",e.getFilesDir());
                    try(OutputStream out=new FileOutputStream(pending)){
                        if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();
                    }
                }finally{b.recycle();}
                File file=pending;
                Timeline next=freeze(t,pos,Uri.fromFile(file).toString());
                if(e.main.post(()->{
                    if(!e.isDestroyed()&&e.draft!=null&&e.draft.timeline==t)e.change(next,pos);
                    else file.delete();
                }))pending=null;
            }catch(Exception ex){
                e.main.post(()->{if(!e.isDestroyed()&&e.draft!=null&&e.draft.timeline==t)e.toast("Could not capture this frame.");});
            }finally{if(pending!=null)pending.delete();}
        });
    }
}
