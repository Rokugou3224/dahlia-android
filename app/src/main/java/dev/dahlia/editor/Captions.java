package dev.dahlia.editor;

import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

final class Captions {
    static final int PICK=612;
    static final Pattern SRT=Pattern.compile("(?m)^(\\d{1,2}:\\d{2}:\\d{2}[,.]\\d{1,3})[ \\t]*-->[ \\t]*(\\d{1,2}:\\d{2}:\\d{2}[,.]\\d{1,3})[^\\n]*\\n([\\s\\S]*?)(?=\\n[ \\t]*\\n|\\z)");
    static final Pattern LRC=Pattern.compile("\\[(\\d{1,4}:\\d{2}(?:[.:]\\d{1,3})?)\\]");
    static int time(String s){
        String[] p=s.split("[:,.]");
        boolean hours=p.length==4;
        int j=hours?1:0;
        return (hours?Integer.parseInt(p[0])*3600000:0)+Integer.parseInt(p[j])*60000+Integer.parseInt(p[j+1])*1000+
            (p.length>j+2?Integer.parseInt((p[j+2]+"000").substring(0,3)):0);
    }
    static JSONArray parse(String raw,int duration)throws Exception{
        String s=raw.replace("\ufeff","").replace("\r","");
        TreeMap<Integer,JSONArray> events=new TreeMap<>();
        Matcher m=SRT.matcher(s);
        while(m.find()){
            int t=time(m.group(1));
            if(events.put(t,new JSONArray().put(t).put(time(m.group(2))).put(m.group(3).trim()))!=null)
                throw new IllegalArgumentException("Overlapping captions");
        }
        if(events.isEmpty())for(String line:s.split("\n")){
            Matcher tags=LRC.matcher(line);
            String text=tags.replaceAll("").trim();tags.reset();
            while(tags.find()){
                int t=time(tags.group(1));
                events.put(t,new JSONArray().put(t).put(-1).put(text));
            }
        }
        JSONArray out=new JSONArray();
        for(int t:events.keySet()){
            JSONArray cue=events.get(t);
            int next=events.higherKey(t)==null?Math.max(t+3000,duration):events.higherKey(t);
            if(cue.getInt(1)<0)cue.put(1,next);
            if(cue.getInt(1)<=t||events.higherKey(t)!=null&&cue.getInt(1)>next)throw new IllegalArgumentException("Check overlapping caption times");
            if(!cue.getString(2).isEmpty())out.put(cue);
        }
        validate(out);return out;
    }
    static void validate(JSONArray cues)throws JSONException{
        if(cues.length()==0||cues.length()>3000)throw new JSONException("Caption count");
        int end=0;
        for(int i=0;i<cues.length();i++){
            JSONArray a=cues.getJSONArray(i);
            if(a.getInt(0)<end||a.getInt(1)<=a.getInt(0)||a.getString(2).length()>1024||a.getString(2).split("\n").length>12)
                throw new JSONException("Caption timing or length");
            end=a.getInt(1);
        }
    }
    static int find(JSONArray cues,int ms){
        int a=0,b=cues.length();
        while(a<b){
            int mid=(a+b)>>>1;JSONArray c=cues.optJSONArray(mid);
            if(ms<c.optInt(0))b=mid;else if(ms>=c.optInt(1))a=mid+1;else return mid;
        }
        return -1;
    }
    static void add(Draft d,JSONArray cues)throws Exception{
        for(int i:Layer.TEXT_SLOTS)if(d.layers[i]==null&&d.content(i).isEmpty()){
            int first=cues.getJSONArray(0).getInt(0);
            Layer l=new Layer(1,1);l.x=.5f;l.y=.83f;l.size=.7f;l.backplate=true;
            l.start=first;l.end=cues.getJSONArray(cues.length()-1).getInt(1);
            l.row=Rows.allocate(d,null);l.label="Captions";
            for(int k=0;k<cues.length();k++){
                JSONArray c=cues.getJSONArray(k);c.put(0,c.getInt(0)-first);c.put(1,c.getInt(1)-first);
            }
            d.layers[i]=l.data().put("cues",cues);d.content(i,cues.getJSONArray(0).getString(2));return;
        }
        throw new IllegalArgumentException("Free a text slot first");
    }
    static void read(Editor e,Uri uri){
        if(e.draft==null||uri==null||!"content".equals(uri.getScheme()))return;
        Draft target=e.draft;int span=e.duration;
        e.io.execute(()->{
            try(InputStream in=e.getContentResolver().openInputStream(uri)){
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();Dah.copy(in,bytes,256*1024);
                JSONArray cues=parse(bytes.toString("UTF-8"),span);
                e.main.post(()->{if(e.draft==target)LayerPanel.apply(e,d->add(d,cues));});
            }catch(Exception bad){e.main.post(()->e.toast("Check UTF-8 SRT or LRC, up to 3,000 non-overlapping cues"));}
        });
    }
    static void show(Editor e){
        e.pause();LinearLayout p=e.column();Dialog box=e.panel("Captions",p);
        e.button(p,"Import SRT or LRC",true,()->{
            box.dismiss();e.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),PICK);
        });
        EditText input=new EditText(e);input.setHint("Caption at playhead");input.setTextColor(e.palette.text);p.addView(input);
        e.button(p,"Add 3-second caption",false,()->{
            String text=input.getText().toString().trim();if(text.isEmpty())return;
            box.dismiss();LayerPanel.apply(e,d->{
                JSONArray cues=new JSONArray().put(new JSONArray().put(d.cursor).put(d.cursor+3000).put(text));validate(cues);add(d,cues);
            });
        });
        for(int i:Layer.TEXT_SLOTS)if(e.stage.layers[i]!=null&&e.stage.layers[i].cues!=null){
            Layer l=e.stage.layers[i];
            e.button(p,l.label+" · "+l.cues.length()+" cues",false,()->{box.dismiss();new LayerPanel(e).tools(i);});
            int index=find(l.cues,e.strip.getProgress()-l.start);
            if(index>=0){
                EditText value=new EditText(e);value.setText(l.cues.optJSONArray(index).optString(2));value.setTextColor(e.palette.text);p.addView(value);
                e.button(p,"Update cue "+(index+1),false,()->{
                    String s=value.getText().toString().trim();if(s.isEmpty())return;
                    if(l.locked){e.toast("Unlock captions first");return;}
                    box.dismiss();LayerPanel.apply(e,d->{JSONArray cues=d.layers[i].getJSONArray("cues");cues.getJSONArray(index).put(2,s);validate(cues);if(index==0)d.content(i,s);});
                });
            }
            LinearLayout pair=e.row(p);
            for(int ms:new int[]{-100,100})e.button(pair,(ms>0?"+":"")+ms+" ms · all",false,()->{
                box.dismiss();LayerPanel.apply(e,d->{if(l.locked)throw new IllegalArgumentException("Unlock captions first");LayerPanel.shift(d.layers[i],ms);});
            });
        }
        box.show();
    }
    static void styles(Editor e,LinearLayout p,Dialog box,int i){
        for(int n=1;n<=3;n++){
            String key="textPreset"+n;
            LinearLayout pair=e.row(p);
            e.button(pair,"Save style "+n,false,()->{
                try{
                    JSONObject j=e.stage.layers[i].data(),style=new JSONObject();
                    for(String k:new String[]{"font","typeface","italic","ink","backplate","outline","shadow","stroke","edge","glow","tracking","leading","size"})style.put(k,j.opt(k));
                    e.prefs().edit().putString(key,style.toString()).apply();e.toast("Style saved");
                }catch(Exception ex){e.toast("Could not save style");}
            });
            e.button(pair,"Apply "+n,false,()->{
                String json=e.prefs().getString(key,null);if(json==null){e.toast("Save a style first");return;}
                box.dismiss();LayerPanel.apply(e,d->{
                    JSONObject from=new JSONObject(json),to=d.layers[i];to.remove("typeface");
                    for(Iterator<String> it=from.keys();it.hasNext();){String k=it.next();to.put(k,from.get(k));}
                });
            });
        }
    }
}
