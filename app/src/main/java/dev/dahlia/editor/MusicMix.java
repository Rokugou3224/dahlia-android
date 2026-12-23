package dev.dahlia.editor;

import android.app.Dialog;
import android.widget.*;
import androidx.media3.common.audio.*;
import androidx.media3.common.C;
import org.json.*;
import java.util.*;
import java.nio.ByteBuffer;

final class MusicMix {
    final TreeMap<Integer,Integer> volume=new TreeMap<>();
    final TreeSet<Integer> beats=new TreeSet<>(),manual=new TreeSet<>(),removed=new TreeSet<>();
    int divisions=1,boost=100;
    void erase(int t){
        manual.remove(t);beats.remove(t);
        if(removed.size()>=10000)removed.pollFirst();
        removed.add(t);
    }
    boolean suppressed(int t){
        Integer near=BeatEdit.nearest(removed,t);
        return near!=null&&Math.abs(near-t)<=15;
    }
    boolean downbeat(int t){
        if(bpm<=0)return false;
        double bar=240000/bpm;
        return Math.abs(Math.IEEEremainder(t-anchor,bar))<=1;
    }
    double bpm;
    int anchor;
    void clearBeats(){beats.clear();manual.clear();removed.clear();divisions=1;bpm=0;anchor=0;}
    final int[] bands=new int[3];
    int duck,sensitivity=50;
    boolean snap=true;
    boolean eq(){return boost!=100||bands[0]!=0||bands[1]!=0||bands[2]!=0;}
    JSONObject data()throws JSONException{
        JSONArray keys=new JSONArray();
        for(Map.Entry<Integer,Integer> p:volume.entrySet())keys.put(new JSONArray().put(p.getKey()).put(p.getValue()));
        return new JSONObject().put("boost",boost).put("divisions",divisions).put("removed",new JSONArray(removed)).put("manual",new JSONArray(manual)).put("bpm",bpm).put("anchor",anchor).put("snap",snap).put("sense",sensitivity).put("levels",keys).put("beats",new JSONArray(beats)).put("duck",duck).put("eq",new JSONArray(bands));
    }
    void read(JSONObject o)throws JSONException{
        if(o==null)return;
        boost=Math.max(100,Math.min(800,o.optInt("boost",100)));
        snap=o.optBoolean("snap",true);sensitivity=Layer.percent(o.optInt("sense",50));
        duck=Layer.percent(o.optInt("duck"));
        JSONArray a=o.getJSONArray("eq");
        for(int i=0;i<3;i++)bands[i]=Math.max(-12,Math.min(12,a.getInt(i)));
        a=o.getJSONArray("levels");
        if(a.length()>4096)throw new JSONException("Too many volume keys");
        for(int i=0;i<a.length();i++){
            JSONArray p=a.getJSONArray(i);
            volume.put(Math.max(0,p.getInt(0)),Layer.percent(p.getInt(1)));
        }
        a=o.getJSONArray("beats");
        if(a.length()>10000)throw new JSONException("Too many beats");
        for(int i=0;i<a.length();i++)if(a.getInt(i)>=0)beats.add(a.getInt(i));
        JSONArray marked=o.optJSONArray("manual");
        if(marked==null)manual.addAll(beats);
        else{
            if(marked.length()>10000)throw new JSONException("Too many manual markers");
            for(int i=0;i<marked.length();i++)if(beats.contains(marked.getInt(i)))manual.add(marked.getInt(i));
        }
        divisions=o.optInt("divisions",1);
        if(divisions!=2&&divisions!=4)divisions=1;
        JSONArray deleted=o.optJSONArray("removed");
        if(deleted!=null){
            if(deleted.length()>10000)throw new JSONException("Too many beat corrections");
            for(int i=0;i<deleted.length();i++)if(deleted.getInt(i)>=0)removed.add(deleted.getInt(i));
        }
        double tempo=o.optDouble("bpm",0);bpm=tempo>=30&&tempo<=300?tempo:0;
        anchor=Math.max(0,o.optInt("anchor"));
    }
    float level(int ms){
        if(volume.isEmpty())return 1;
        Map.Entry<Integer,Integer> a=volume.floorEntry(ms),b=volume.ceilingEntry(ms);
        if(a==null)return b.getValue()*.01f;
        if(b==null||a.getKey().equals(b.getKey()))return a.getValue()*.01f;
        return (a.getValue()+(b.getValue()-a.getValue())*((ms-a.getKey())/(float)(b.getKey()-a.getKey())))*.01f;
    }
    float gain(int ms,List<Sound> sounds){
        float active=0;
        if(duck!=0)for(Sound s:sounds)if(!s.muted&&s.volume>0){
            long gap=Math.max((long)s.at-ms,(long)ms-s.at-s.ms);
            active=Math.max(active,LayoutMath.clamp(1-gap/(gap==s.at-(long)ms?120f:300f),0,1));
        }
        return level(ms)*(1-active*duck*.01f);
    }
    // A fresh processor belongs to one export. Its clock continues when the music loops.
    static final class Processor extends BaseAudioProcessor {
        final MusicMix mix;
        final List<Sound> sounds;
        final float[] scale=new float[3];
        float[] bass,top;
        float lo,hi,gain=1;
        long frame;
        int channel;
        Processor(MusicMix m,List<Sound> s){
            mix=m;sounds=s;
            for(int i=0;i<3;i++)scale[i]=(float)Math.pow(10,m.bands[i]/20.);
        }
        protected AudioFormat onConfigure(AudioFormat f)throws AudioProcessor.UnhandledAudioFormatException{
            if(f.encoding!=C.ENCODING_PCM_16BIT)throw new AudioProcessor.UnhandledAudioFormatException(f);
            return f;
        }
        protected void onFlush(){
            int n=inputAudioFormat.channelCount,r=inputAudioFormat.sampleRate;
            if(n<1||r<1)return;
            bass=new float[n];top=new float[n];channel=0;
            lo=(float)(1-Math.exp(-2*Math.PI*220/r));hi=(float)(1-Math.exp(-2*Math.PI*3600/r));
        }
        public void queueInput(ByteBuffer in){
            ByteBuffer out=replaceOutputBuffer(in.remaining());
            while(in.remaining()>=2){
                if(sounds!=null&&channel==0&&frame%64==0)gain=mix.gain((int)(frame*1000/inputAudioFormat.sampleRate),sounds);
                int c=channel;float x=in.getShort();
                bass[c]+=lo*(x-bass[c]);top[c]+=hi*(x-top[c]);
                float y=bass[c]*scale[0]+(top[c]-bass[c])*scale[1]+(x-top[c])*scale[2];
                out.putShort((short)Math.max(-32768,Math.min(32767,Math.round(gain*y*(mix.boost*.01f)))));
                if(++channel==bass.length){frame++;channel=0;}
            }
            out.flip();
        }
    }
    void panel(Editor e){
        e.pause();
        LinearLayout page=e.column();Dialog box=e.panel("Music automation",page);
        int at=e.strip.getProgress();
        e.label(page,"Volume at "+e.time(at)+" · relative to Music",15,42);
        int[] value={Math.round(level(at)*100)};
        e.slider(page,"Level",value[0],0,v->value[0]=v);
        LinearLayout row=e.row(page);
        e.button(row,volume.containsKey(at)?"Update key":"Add key",true,()->{
            if(volume.size()>=4096&&!volume.containsKey(at)){e.toast("Volume key limit reached.");return;}
            volume.put(at,value[0]);box.dismiss();
        });
        e.button(row,"Remove key",false,()->{volume.remove(at);box.dismiss();});
        LinearLayout nav=e.row(page);
        for(int dir:new int[]{-1,1})e.button(nav,dir<0?"‹ Previous":"Next ›",false,()->{
            Integer t=dir<0?volume.lowerKey(at):volume.higherKey(at);
            if(t==null||t>e.duration){e.toast("No further key.");return;}
            box.dismiss();e.seek(t);panel(e);
        });
        e.label(page,volume.size()+" keys · levels interpolate between keys.",14,42);
        e.button(page,"Clear volume keys",false,()->{volume.clear();box.dismiss();});
        e.label(page,"Ducking lowers music under unmuted audio tracks, including voice recordings.",14,64);
        e.slider(page,"Ducking",duck,0,v->duck=v);
        box.setOnDismissListener(x->{if(e.draft!=null)e.update();});box.show();
    }
    void equalizer(Editor e){
        LinearLayout page=e.column();Dialog box=e.panel("Music equalizer",page);
        int[] next=bands.clone();
        for(int i=0;i<3;i++){
            int j=i;String name=new String[]{"Bass","Mid","Treble"}[i];
            TextView label=e.label(page,name+"   "+next[i]+" dB",16,36);
            SeekBar bar=new SeekBar(e);bar.setMax(24);bar.setProgress(next[i]+12);bar.setContentDescription(name);
            page.addView(bar,-1,e.dp(48));
            e.listen(bar,p->{next[j]=p-12;label.setText(name+"   "+next[j]+" dB");});
        }
        Runnable commit=()->{
            box.dismiss();System.arraycopy(next,0,bands,0,3);
            int at=e.strip.getProgress();e.loadMusic(e.song);e.seek(at);e.update();
        };
        e.button(page,"Reset to flat",false,()->{Arrays.fill(next,0);commit.run();});
        box.findViewById(android.R.id.button1).setOnClickListener(v->commit.run());box.show();
    }
}
