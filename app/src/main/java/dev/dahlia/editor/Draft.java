package dev.dahlia.editor;

import android.content.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import org.json.*;
import java.util.*;

final class Draft {
    String id=UUID.randomUUID().toString(), name="Untitled", image="", title="", audio="", pip="",pip2="";
    int rows,beatView;
    boolean needsV3(){
        if(rows>0||mix.boost!=100)return true;
        for(Timeline.Clip c:timeline.clips)if(c.look.mirror!=0)return true;
        return false;
    }
    String sticker="";
    int resolution,bitrate,fps,sourceWidth,sourceHeight;
    final List<Sound> sounds=new ArrayList<>();
    final String[] extra=new String[Layer.COUNT-4];
    { Arrays.fill(extra,""); }
    String content(int slot){return slot==0?image:slot==1?title:extra[slot-4];}
    void content(int slot,String value){
        if(slot==0)image=value;else if(slot==1)title=value;else extra[slot-4]=value;
    }
    final TreeSet<Integer> markers=new TreeSet<>();
    final MusicMix mix=new MusicMix();
    int musicFilter,originalFilter;
    int width,height,original=100,music=55,cursor;
    long updated;
    Timeline timeline;
    int musicSpan;
    int span(Layer[] live){
        int length=Math.max(timeline.total,musicSpan);
        for(Sound s:sounds)length=Math.max(length,(int)Math.min(Integer.MAX_VALUE-1L,(long)s.at+s.ms));
        for(int i=0;i<layers.length;i++){
            Layer l=live!=null&&i<live.length?live[i]:null;
            // Image decoding can still be pending (or require relinking) during a rebuild.
            boolean stored=live==null || (Layer.picture(i)&&!content(i).isEmpty());
            int end=l!=null?l.end:stored&&layers[i]!=null?layers[i].optInt("end"):0;
            if(end!=Integer.MAX_VALUE)length=Math.max(length,end);
            else{
                int start=l!=null?l.start:layers[i].optInt("start");
                if(start>=timeline.total)length=Math.max(length,(int)Math.min(Integer.MAX_VALUE-1L,start+1000L));
            }
        }
        return length;
    }
    final JSONObject[] layers=new JSONObject[Layer.COUNT];

    static List<Timeline.Clip> probe(Context context,List<Uri> videos,Draft first) throws Exception {
        List<Timeline.Clip> clips=new ArrayList<>();
        for(Uri uri:videos){
            String type=context.getContentResolver().getType(uri);
            if(type!=null && type.startsWith("image/")){
                android.graphics.Bitmap sample=Photos.read(context,uri,1920);
                if(first!=null && clips.isEmpty()){
                    first.width=Math.max(2,sample.getWidth()/2*2);
                    first.height=Math.max(2,sample.getHeight()/2*2);
                }
                sample.recycle();
                clips.add(new Timeline.Clip(uri.toString(),0,EditorTools.still(context),type));
                continue;
            }
            try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
                r.setDataSource(context,uri);
                int length=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                int w=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                int h=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                String rot=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                if("90".equals(rot)||"270".equals(rot)){int swap=w; w=h; h=swap;}
                if(w<=0 || h<=0)throw new IllegalArgumentException();
                if(first!=null && clips.isEmpty()){
                    first.width=Math.max(2,w/2*2);first.height=Math.max(2,h/2*2);
                }
                clips.add(new Timeline.Clip(uri.toString(),0,length));
            }
        }
        return clips;
    }
    static Draft read(String id,String json) throws JSONException {
        JSONObject j=new JSONObject(json);
        Draft d=new Draft();
        d.rows=Math.max(0,Math.min(Rows.MAX,j.optInt("rows")));d.beatView=Math.max(0,Math.min(2,j.optInt("beatView")));
        d.id=id; d.name=j.getString("name"); d.updated=j.getLong("updated");
        d.width=j.getInt("width");d.height=j.getInt("height");
        if(d.width<=0 || d.height<=0)throw new JSONException("Invalid canvas dimensions");
        d.cursor=j.getInt("cursor");d.original=j.getInt("original");d.music=j.getInt("music");
        d.image=j.optString("image");d.title=j.optString("title");
        d.musicFilter=Tone.valid(j.optInt("musicFilter"));d.originalFilter=Tone.valid(j.optInt("originalFilter"));
        d.audio=j.optString("audio");d.musicSpan=j.optInt("musicSpan");d.pip=j.optString("pip");d.pip2=j.optString("pip2");
        List<Timeline.Clip> clips=new ArrayList<>();
        JSONArray a=j.getJSONArray("clips");
        for(int i=0;i<a.length();i++){
            JSONArray c=a.getJSONArray(i);
            clips.add(new Timeline.Clip(c.getString(0),c.getInt(1),c.getInt(2),c.optString(3,""),
                (float)c.optDouble(4,1),c.optInt(5),c.optBoolean(6),c.optBoolean(7),c.optInt(8),c.optInt(9),(float)c.optDouble(10,0),(float)c.optDouble(11,0),c.optBoolean(12),Look.read(c.optJSONArray(13))));
        }
        d.timeline=new Timeline(clips);
        for(int i=0;i<d.layers.length;i++){
            d.layers[i]=j.optJSONObject("layer"+i);
            // Reject damaged motion data here, before any asynchronous image callback.
            if(d.layers[i]!=null&&d.layers[i].has("cues")){
                if(!Layer.text(i))throw new JSONException("Invalid caption layer");
                Captions.validate(d.layers[i].getJSONArray("cues"));
            }
            if(d.layers[i]!=null&&d.layers[i].has("keys"))
                Keys.read(d.layers[i].getJSONArray("keys"));
        }
        d.sticker=j.optString("sticker");
        d.resolution=j.optInt("resolution",0);
        d.mix.read(j.optJSONObject("mix"));
        JSONArray m=j.optJSONArray("markers");
        if(m!=null)for(int i=0;i<m.length();i++)d.markers.add(m.getInt(i));
        d.bitrate=j.optInt("bitrate");d.fps=j.optInt("fps");
        d.sourceWidth=j.optInt("sourceWidth",d.width);d.sourceHeight=j.optInt("sourceHeight",d.height);
        for(int i=0;i<d.extra.length;i++)d.extra[i]=j.optString("extra"+i);
        JSONArray sounds=j.optJSONArray("sounds");
        if(sounds!=null && sounds.length()>4)throw new JSONException("Too many audio tracks");
        if(sounds!=null)for(int i=0;i<sounds.length();i++)d.sounds.add(new Sound(sounds.getJSONObject(i)));
        return d;
    }
    String encode() throws JSONException {
        JSONObject j=new JSONObject().put("rows",rows).put("beatView",beatView);
        j.put("name",name).put("updated",updated).put("width",width).put("height",height)
            .put("cursor",cursor).put("original",original).put("music",music)
            .put("musicFilter",musicFilter).put("originalFilter",originalFilter).put("image",image).put("title",title).put("musicSpan",musicSpan).put("audio",audio).put("pip",pip).put("pip2",pip2.isEmpty()?null:pip2);
        JSONArray a=new JSONArray();
        for(Timeline.Clip c:timeline.clips)a.put(new JSONArray().put(c.uri).put(c.from).put(c.to).put(c.mime).put(c.speed).put(c.rotation).put(c.mute).put(c.fill).put(c.fadeIn).put(c.fadeOut).put(c.shiftX).put(c.shiftY).put(c.followPitch).put(c.look.data()));
        j.put("clips",a);
        for(int i=0;i<layers.length;i++)j.put("layer"+i,layers[i]);
        j.put("mix",mix.data()).put("sticker",sticker).put("resolution",resolution).put("markers",new JSONArray(markers));
        for(int i=0;i<extra.length;i++)j.put("extra"+i,extra[i]);
        JSONArray tracks=new JSONArray();
        for(Sound s:sounds)tracks.put(s.json());
        j.put("sounds",tracks).put("bitrate",bitrate).put("fps",fps)
            .put("sourceWidth",sourceWidth==0?width:sourceWidth).put("sourceHeight",sourceHeight==0?height:sourceHeight);
        return j.toString();
    }
}
