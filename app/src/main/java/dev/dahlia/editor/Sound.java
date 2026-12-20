package dev.dahlia.editor;

import android.net.Uri;
import org.json.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.transformer.*;
import java.util.*;

final class Sound {
    String uri;
    boolean extracted;
    boolean muted,knownLength=true;
    int sourceMs,filter;
    int at,offset,ms,volume=75,in,out;
    private ExoPlayer player;
    Sound(String source,int start,int from,int duration){
        uri=source;sourceMs=from+duration;at=start;offset=from;ms=duration;
    }
    Sound(JSONObject j)throws JSONException{
        this(j.getString("uri"),j.getInt("at"),j.getInt("offset"),j.getInt("ms"));
        if(uri.isEmpty() || at<0 || offset<0 || ms<=0 || (long)at+ms>=Integer.MAX_VALUE ||
            (long)offset+ms>Integer.MAX_VALUE)throw new JSONException("Invalid audio range");
        knownLength=j.optBoolean("knownLength",j.has("sourceMs"));sourceMs=Math.max(sourceMs,j.optInt("sourceMs"));filter=Tone.valid(j.optInt("filter"));
        extracted=j.optBoolean("extracted");muted=j.optBoolean("muted");volume=j.getInt("vol");in=j.optInt("in");out=j.optInt("out");
    }
    JSONObject json()throws JSONException{
        return new JSONObject().put("uri",uri).put("at",at).put("offset",offset).put("ms",ms)
            .put("knownLength",knownLength).put("sourceMs",sourceMs).put("filter",filter).put("extracted",extracted).put("muted",muted).put("vol",volume).put("in",in).put("out",out);
    }
    void drag(int start,int from,int length,int edge,int target,int total){
        if(edge<0){
            at=Math.max(Math.max(0,start-from),Math.min(start+length-1,target));
            offset=from+at-start;ms=length+start-at;
        }else if(edge>0){
            ms=Math.max(1,Math.min(Math.min(total-start,sourceMs-from),target-start));
        }else at=Math.max(0,Math.min(total-length,target));
    }
    int available(int total){return Math.max(0,Math.min(ms,total-at));}
    void fitFades(){
        if((long)in+out>ms){
            in=Math.round(ms*(in/(float)((long)in+out)));out=ms-in;
        }
    }
    static float level(int t,int duration,int in,int out){
        return Math.max(0,Math.min(1,Math.min(in==0?1:t/(float)in,out==0?1:(duration-t)/(float)out)));
    }
    void release(){if(player!=null){player.release();player=null;}}
    void pause(){if(player!=null)player.pause();}
    void prepare(Editor e,int local){
        if(player==null){
            player=Tone.player(e,filter);
            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO,true).build());
            player.setMediaItem(MediaItem.fromUri(Uri.parse(uri)));
            player.seekTo(offset+Math.max(0,local));
            player.prepare();
            player.addListener(new Player.Listener(){
                public void onPlayerError(PlaybackException ex){e.toast("Audio missing. Open Audio to remove or replace it.");}
            });
        }
    }
    void follow(Editor e,int t,boolean force){
        int local=t-at;
        if(muted || local< -800 || local>=ms){release();return;}
        if(!e.player.isPlaying()){pause();return;}
        prepare(e,local);
        if(local<0){pause();return;}
        float gain=volume*.01f*level(local,available(e.duration),in,out);
        if(player.getVolume()!=gain)player.setVolume(gain);
        long pos=offset+(long)local;
        AudioSync.follow(player,pos,0,force);
    }
    EditedMediaItemSequence sequence(int total){
        int len=Math.min(total-at,ms);
        MediaItem clip=new MediaItem.Builder().setUri(Uri.parse(uri)).setClippingConfiguration(
            new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(offset).setEndPositionMs(offset+(long)len).build()).build();
        EditedMediaItemSequence.Builder b=new EditedMediaItemSequence.Builder();
        if(at>0)b.addGap(at*1000L);
        return b.addItem(new EditedMediaItem.Builder(clip).setRemoveVideo(true)
            .setEffects(new Effects(Tone.chain(Render.audio(volume,1,len,in,out),filter),Collections.emptyList())).build()).build();
    }
}
