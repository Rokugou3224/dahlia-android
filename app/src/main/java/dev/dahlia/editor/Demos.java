package dev.dahlia.editor;

import android.net.Uri;
import android.widget.LinearLayout;
import android.app.Dialog;
import java.io.*;
import java.util.*;

final class Demos {
    static final String[] names={"Getting Started","Motion Lab","Beat Studio","Layer Playground","Green Screen","Motion Blur","Legacy Loop","Ten Minutes"};
    static final String[] tips={"Split a clip and edit a title","Adjust easing across a cut","Snap cuts to a 165 BPM soundtrack","Move a title between two videos","Edit a keyed moving square","Compare off, automatic and directional blur","Explore older repeating overlays","Practice long timeline navigation"};
    static void show(Editor e){
        LinearLayout page=e.column();Dialog sheet=e.panel("Offline demos",page);
        e.label(page,"Each demo opens a fresh editable copy. Your previous edits stay in Projects.",14,60);
        for(int i=0;i<names.length;i++){
            int id=i;
            e.button(page,names[i]+"\n"+tips[i],false,()->{
                sheet.dismiss();Home home=e.library;
                e.io.execute(()->{
                    try{
                        Draft d=create(id,asset(e,"demo_count",".mp4"),id==2?asset(e,"demo_pulse",".m4a"):"",id==4?asset(e,"demo_key",".mp4"):"");
                        d.updated=System.currentTimeMillis();e.drafts().importDraft(d);
                        e.main.post(()->{if(!e.isDestroyed()&&home==e.library&&e.draft==null)e.open(d);});
                    }catch(Exception ex){e.main.post(()->e.toast("Can't create demo. Check free storage."));}
                });
            });
        }
        sheet.show();
    }
    static synchronized String asset(Editor e,String name,String suffix)throws Exception{
        File f=new File(e.getDir("demo1",0),name+suffix);
        if(!f.exists()){
            File tmp=new File(f+".part");
            try(InputStream in=e.getResources().openRawResource(e.getResources().getIdentifier(name,"raw",e.getPackageName()));
                OutputStream out=new FileOutputStream(tmp)){
                Dah.copy(in,out,8<<20);
            }
            if(!tmp.renameTo(f))throw new IOException();
        }
        return Uri.fromFile(f).toString();
    }
    static Draft create(int id,String video,String audio,String key)throws Exception{
        Draft d=new Draft();d.name=names[id];d.width=d.sourceWidth=640;d.height=d.sourceHeight=360;d.fps=60;
        Timeline.Clip c=new Timeline.Clip(video,0,6000,"video/mp4");
        d.timeline=new Timeline(Collections.singletonList(c));
        if(id==0||id==3){
            d.title=id==0?"Hello, Dahlia":"Drag me";
            Layer title=Layer.title(d.title);title.row=id==0?1:2;title.start=500;title.end=4500;title.y=.5f;
            d.layers[1]=title.data();d.timeline=d.timeline.split(3000);d.cursor=2500;
        }
        if(id==1)d.timeline=new Timeline(Collections.singletonList(c.styled(c.look.withKeys(Keys.preset(7))))).split(1500);
        if(id==2){
            d.timeline=new Timeline(Collections.nCopies(4,c));d.audio=audio;d.music=70;d.musicSpan=24000;
            d.mix.bpm=165;d.mix.snap=true;d.mix.beats.addAll(BeatEdit.pulses(24000,165,0,1));
        }
        if(id==3||id==4||id==6){
            d.cursor=2500;d.pip=id==4?key:video;
            Layer v=new Layer(640,360);v.place(500,6000);v.x=.32f;v.y=.5f;v.row=1;
            if(id==4){v.fx.key=1;v.size=.85f;v.x=.5f;}
            if(id==6){v.videoMs=0;v.end=8500;}
            d.layers[2]=v.data();
            if(id==3){
                Layer other=new Layer(640,360);other.place(2000,6000);other.x=.68f;other.y=.5f;other.row=3;
                d.layers[Layer.SECOND]=other.data();d.pip2=video;
            }
        }
        if(id==5){
            List<Timeline.Clip> list=new ArrayList<>();
            for(int mode=0;mode<=2;mode++)list.add(c.styled(c.look.withBlur(new VideoBlur(mode,85,0))));
            d.timeline=new Timeline(list);
        }
        if(id==7)d.timeline=new Timeline(Collections.nCopies(100,c));
        Rows.migrate(d);return d;
    }
}
