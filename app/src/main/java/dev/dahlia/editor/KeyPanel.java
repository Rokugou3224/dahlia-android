package dev.dahlia.editor;

import android.app.Dialog;
import android.content.Intent;
import java.io.*;
import org.json.*;
import android.widget.*;
import java.util.TreeMap;

final class KeyPanel {
    final Editor e;
    final Layer layer;
    final int index,start,length;
    final Timeline.Clip clip;
    final Stage stage;
    final TreeMap<Long,Keys.Pose> points;
    final Dialog dialog;
    final LinearLayout page;
    final SeekBar clock,control;
    final TextView stamp,toggle,easing,value;
    final TextView[] tabs=new TextView[5];
    static final String[] names={"X","Y","Scale","Turn","Alpha"};
    static final String[] labels={"Horizontal offset","Vertical offset","Scale","Rotation","Opacity"};
    static final int[] low={-100,-100,10,-720,0},high={100,100,300,720,100};
    long tick; int property; boolean legacy;
    Easing curve;
    Keys originalTrack;
    boolean dirty,save;
    KeyPanel(Editor editor,int i,Layer target){
        e=editor;stage=e.stage;layer=target;index=i;
        Timeline t=e.draft.timeline;
        clip=target==null?t.clips.get(i):null;
        start=clip!=null?t.offsets[i]:layer.start;
        length=clip!=null?clip.length:Math.max(1,Math.min(e.duration,layer.end)-start);
        Keys keys=clip!=null?clip.look.keys:layer.keys;
        originalTrack=keys;points=new TreeMap<>(keys.points);curve=keys.curve;
        tick=matching(Keys.tick(e.strip.getProgress()-start,length));
        page=e.column();dialog=e.panel("Keyframes",page);
        stamp=e.label(page,"",14,30);
        clock=bar("Keyframe time");clock.setMax(Math.max(1,length-1));
        CheckBox snap=new CheckBox(e);snap.setText("Snap to nearby keys");snap.setChecked(true);
        snap.setTextColor(stamp.getTextColors());
        e.listen(clock,pos->{int at=BeatEdit.snap(e.draft.mix,start+pos,30);long time=Keys.tick(at-start,length);jump(snap.isChecked()?nearest(time):time);});
        LinearLayout steps=e.row(page);
        for(int sign:new int[]{-1,1})e.button(steps,sign<0?"− 1 frame":"+ 1 frame",false,()->{
            int ms=Math.max(start,Math.min(start+length-1,QuickEdits.step(e.strip.getProgress(),e.gridFps(),sign,e.duration)));
            tick=matching(Keys.tick(ms-start,length));clock.setProgress(ms-start);e.seek(ms);refresh();
        });
        page.addView(snap);
        LinearLayout nav=e.row(page);
        e.button(nav,"‹ Prev",false,()->{Long k=points.lowerKey(tick);jump(k==null?0:k);});
        toggle=e.button(nav,"Add",true,()->{
            if(points.containsKey(tick))points.remove(tick);
            else points.put(tick,track().get(tick));
            dirty=true;refresh();
        });
        e.button(nav,"Next ›",false,()->{Long k=points.higherKey(tick);jump(k==null?Keys.END:k);});
        LinearLayout row=e.row(page);
        for(int j=0;j<tabs.length;j++){
            int n=j;
            tabs[j]=e.button(row,names[j],false,()->{property=n;refresh();});
            tabs[j].setTextSize(13);
            tabs[j].setContentDescription(labels[j]);
        }
        value=e.label(page,"",15,32);
        value.setOnClickListener(v->EditorTools.number(e,labels[property],controlValue(),low[property],high[property],n->change(n-low[property])));
        control=bar("Value");
        e.listen(control,this::change);
        LinearLayout motion=e.row(page);
        easing=e.button(motion,"Graph",false,this::graph);
        e.button(motion,"Presets",false,this::presets);
        LinearLayout actions=e.row(page);
        e.button(actions,"Reverse",false,()->load(track().reversed()));
        e.button(actions,"Copy",false,this::copy);
        e.button(actions,"Paste",false,this::paste);
        LinearLayout repeats=e.row(page);
        e.button(repeats,"Loop ×2",false,()->repeat(false));
        e.button(repeats,"Ping-pong",false,()->repeat(true));
        LinearLayout files=e.row(page);
        e.button(files,"Save .ptl",false,()->{legacy=false;pick(390);});
        e.button(page,"Export .ptl for Dahlia 17.0",false,()->{
            try{Legacy loss=new Legacy();loss.convert(track().data());
                loss.confirm(e,()->{legacy=true;pick(390);});}
            catch(Exception ex){e.toast("Cannot convert preset.");}
        });
        e.button(files,"Open .ptl",false,()->pick(391));
        e.label(page,"Set a starting point, move through time, then adjust a value to add another point. Done saves. Back cancels.",13,64);
        dialog.findViewById(android.R.id.button1).setOnClickListener(v->{save=true;dialog.dismiss();});
        dialog.setOnDismissListener(d->finish());
    }
    SeekBar bar(String name){
        SeekBar v=new SeekBar(e);v.setContentDescription(name);
        v.setProgressTintList(android.content.res.ColorStateList.valueOf(e.palette.accent));
        page.addView(v,-1,e.dp(42));return v;
    }
    Keys track(){Keys result=new Keys(points,curve);if(originalTrack.curve==curve)result.inherit(originalTrack);return result;}
    void open(){
        if(start>=e.duration){e.toast("Layer is outside the project.");return;}
        e.pause();jump(tick);dialog.show();
    }
    void jump(long t){
        tick=t;clock.setProgress(Keys.ms(t,length));
        e.seek(start+Keys.ms(t,length));
        refresh();
    }
    int controlValue(){return control.getProgress()+low[property];}
    void change(int progress){
        Keys.Pose p=track().get(tick);
        float[] a={p.x,p.y,p.scale,p.angle,p.alpha};
        a[property]=(progress+low[property])/(property==3?1f:100f);
        points.put(tick,new Keys.Pose(a[0],a[1],a[2],a[3],a[4]));
        dirty=true;refresh();
    }
    void refresh(){
        Keys k=track();Keys.Pose p=k.get(tick);
        if(layer==null)stage.trial=k;else layer.trial=k;
        e.showTime(e.strip.getProgress());stage.refresh();
        boolean here=points.containsKey(tick);
        stamp.setText(e.time(e.strip.getProgress())+"   "+(here?"◆":"◇")+"   "+points.size()+" keyframes");
        toggle.setText(here?"Delete":"Add");
        easing.setText("Graph · "+curve.name());
        for(int i=0;i<5;i++)tabs[i].setAlpha(property==i?1f:.58f);
        float[] a={p.x,p.y,p.scale,p.angle,p.alpha};
        int n=Math.round(a[property]*(property==3?1:100));
        value.setText(labels[property]+"   "+n+(property==3?"°":"%"));
        control.setContentDescription(labels[property]);
        control.setMax(high[property]-low[property]);control.setProgress(n-low[property]);
    }
    void graph(){
        LinearLayout content=e.column();
        Dialog d=e.panel("Easing curve",content);
        Easing.Graph graph=new Easing.Graph(e,curve);
        content.addView(graph,-1,e.dp(190));
        e.label(content,"Time runs left to right. Height shows progress between keys. Drag either handle.",14,54);
        LinearLayout row=e.row(content);
        int i=0;
        for(Easing preset:new Easing[]{Easing.LINEAR,Easing.SMOOTH,Easing.IN,Easing.OUT}){
            if(i++==2)row=e.row(content);
            e.button(row,preset.name(),false,()->graph.set(preset));
        }
        d.findViewById(android.R.id.button1).setOnClickListener(v->{
            curve=graph.curve;dirty=true;refresh();d.dismiss();
        });
        d.show();
    }
    void load(Keys k){
        originalTrack=k;points.clear();points.putAll(k.points);curve=k.curve;dirty=true;refresh();
    }
    void copy(){
        if(points.isEmpty()){e.toast("Add a keyframe first.");return;}
        e.copiedMotion=track();e.toast("Animation copied in Dahlia.");
    }
    void paste(){
        if(e.copiedMotion==null){e.toast("Copy an animation first.");return;}
        load(e.copiedMotion);
    }
    void presets(){
        LinearLayout content=e.column();
        Dialog d=e.panel("Motion presets",content);
        e.label(content,"Choose a preset to replace this animation. Back in Keyframes discards unsaved edits.",14,56);
        String[] names={"Zoom in","Zoom out","Slide in","Rise","Fade in","Fade out","Spin","Pulse","Bounce","Soft shake","Hard shake","Impact shake"};
        for(int i=0;i<names.length;i+=2){
            LinearLayout row=e.row(content);
            for(int j=i;j<i+2;j++){
                int preset=j;
                e.button(row,names[j],false,()->{load(Keys.preset(preset));d.dismiss();jump(0);});
            }
        }
        d.show();
    }
    long matching(long t){
        long near=nearest(t);
        return Keys.ms(near,length)==Keys.ms(t,length)?near:t;
    }
    long nearest(long t){
        Long a=points.floorKey(t),b=points.ceilingKey(t);
        long n=a==null?t:a;
        if(b!=null&&(a==null||b-t<t-a))n=b;
        return Math.abs(n-t)<=Math.min(Keys.END/100,Keys.tick(80,length))?n:t;
    }
    void repeat(boolean ping){
        if(points.size()>2046){e.toast("Too many keys to repeat. Split the animation first.");return;}
        if(points.size()<2){e.toast("Add two keys first.");return;}
        try{load(track().twice(ping));jump(0);}
        catch(IllegalArgumentException ex){e.toast("Keys too close together to repeat.");}
    }
    void pick(int code){
        if(code==390&&points.isEmpty()){e.toast("Add a keyframe first.");return;}
        Intent intent=new Intent(code==390?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(code==390?"application/octet-stream":"*/*");
        if(code==390)intent.putExtra(Intent.EXTRA_TITLE,"Motion.ptl");
        e.petalTarget=this;
        try{e.startActivityForResult(intent,code);}
        catch(RuntimeException ex){e.petalTarget=null;e.toast("File picker unavailable.");}
    }
    static Keys parse(String json)throws Exception{
        JSONObject obj=new JSONObject(json);
        if(!"Dahlia Petal".equals(obj.getString("format"))||(obj.getDouble("version")!=1&&obj.getDouble("version")!=2))throw new IOException();
        JSONArray data=obj.getJSONArray("keys");
        int first=obj.getInt("version")==2?2:1;
        if((first==2)!=Keys.TAG.equals(data.opt(1))||data.length()<=first||(data.getJSONArray(0).length()!=4&&(first!=2||data.getJSONArray(0).length()!=5)))throw new IOException();
        for(int j=0;j<4;j++){
            double f=data.getJSONArray(0).getDouble(j);
            if(!(f>=0&&f<=1))throw new IOException();
        }
        for(int i=first;i<data.length();i++){
            JSONArray p=data.getJSONArray(i);
            if(p.length()!=6||p.getDouble(0)!=p.getLong(0))throw new IOException();
        }
        Keys keys=Keys.read(data);
        if(keys.points.size()!=data.length()-first)throw new IOException();
        return keys;
    }
    static String encode(Keys keys)throws Exception{
        return encode(keys,false);
    }
    static String encode(Keys keys,boolean old)throws Exception{
        JSONArray data=keys.data();
        if(old)data=(JSONArray)new Legacy().convert(data);
        return new JSONObject().put("format","Dahlia Petal").put("version",old?1:2).put("keys",data).toString();
    }
    void document(int code,android.net.Uri uri){
        Keys current=track();boolean old=legacy;
        new Thread(()->{
            try{
                if(code==390){
                    byte[] bytes=encode(current,old).getBytes("UTF-8");
                    if(bytes.length>262144)throw new IOException();
                    try(OutputStream out=e.getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new IOException();
                        out.write(bytes);
                    }
                    e.runOnUiThread(()->e.toast("Saved animation."));
                }else{
                    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                    try(InputStream in=e.getContentResolver().openInputStream(uri)){
                        byte[] buf=new byte[4096];int n;
                        while((n=in.read(buf))!=-1){
                            if(bytes.size()+n>262144)throw new IOException();
                            bytes.write(buf,0,n);
                        }
                    }
                    Keys k=parse(bytes.toString("UTF-8"));
                    e.runOnUiThread(()->{
                        if(dialog.isShowing()&&stage==e.stage&&current.points.equals(points)&&current.curve==curve){load(k);jump(0);}
                        else e.toast("Edits changed. Reopen the preset.");
                    });
                }
            }catch(Exception|StackOverflowError ex){e.runOnUiThread(()->e.toast("Could not read or save this .ptl file."));}
        }).start();
    }
    void finish(){
        if(e.petalTarget==this)e.petalTarget=null;
        stage.trial=null;
        if(layer!=null)layer.trial=null;
        if(e.stage!=stage||e.draft==null||e.player==null)return;
        if(clip!=null)stage.clip=null;
        if(save&&dirty){
            if(clip!=null&&index<e.draft.timeline.clips.size()&&e.draft.timeline.clips.get(index)==clip){
                e.replace(index,clip.styled(clip.look.withKeys(track())));return;
            }
            if(layer!=null&&stage.layers[index]==layer)layer.keys=track();
        }
        e.update();
    }
}
