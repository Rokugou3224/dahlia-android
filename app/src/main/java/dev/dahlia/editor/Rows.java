package dev.dahlia.editor;

import java.util.*;
import org.json.*;

// Row one is immediately above the main clip. Empty positions belong to the project.
final class Rows {
    static final int MAX=128;
    static int legacy(int i){return i==2?0:i==Layer.SECOND?1:i+2;}
    static int rank(Layer[] a,int i){return a[i].row>0?a[i].row*100+legacy(i):legacy(i);}
    static List<Integer> order(Layer[] a){
        List<Integer> result=new ArrayList<>();
        for(int i=0;i<a.length;i++)if(a[i]!=null&&i!=StackTools.ADJ)result.add(i);
        result.sort(Comparator.comparingInt(i->rank(a,i)));
        return result;
    }
    static void migrate(Draft d)throws JSONException{
        Set<String> ids=new HashSet<>();
        List<Integer> slots=new ArrayList<>();
        for(int i=0;i<d.layers.length;i++)if(d.layers[i]!=null){
            JSONObject j=d.layers[i];
            String uid=j.optString("uid","");
            if(uid.isEmpty()||!ids.add(uid))j.put("uid",UUID.randomUUID().toString());
            int r=j.optInt("row");
            if(r<1||r>MAX)slots.add(i);
            else d.rows=Math.max(d.rows,r);
        }
        slots.sort(Comparator.comparingInt(Rows::legacy));
        for(int i:slots)d.layers[i].put("row",allocate(d,null));
    }
    static int allocate(Draft d,Layer[] a){
        if(d.rows<MAX)return ++d.rows;
        for(int r=MAX;r>0;r--){
            boolean empty=true;
            for(JSONObject j:d.layers)if(j!=null&&j.optInt("row")==r)empty=false;
            if(a!=null)for(Layer l:a)if(l!=null&&l.row==r)empty=false;
            if(empty)return r;
        }
        throw new IllegalStateException();
    }
    static boolean fits(Layer[] a,Layer l,int r){
        for(Layer b:a)if(b!=null&&l!=b&&b.row==r&&b.start<l.end&&l.start<b.end)return false;
        return true;
    }
    static int reorder(int r,int from,int to){
        if(r==from)return to;
        if(from<to&&r>from&&r<=to)return r-1;
        if(to<from&&r>=to&&r<from)return r+1;
        return r;
    }
    static void follow(Editor e,Timeline next){
        Timeline old=e.draft.timeline;
        Layer[] ls=e.stage.layers;
        for(Layer l:ls)if(l!=null&&l.link>=0&&l.link<old.clips.size()){
            Timeline.Clip clip=old.clips.get(l.link);
            int dest=-1;
            for(int i=0;i<next.clips.size();i++)if(next.clips.get(i)==clip){dest=i;if(i==l.link)break;}
            if(dest<0)for(int i=0;i<next.clips.size();i++){
                Timeline.Clip c=next.clips.get(i);
                if(c.uri.equals(clip.uri)&&c.from<clip.to&&clip.from<c.to){dest=i;break;}
            }
            int delta=dest<0?0:next.offsets[dest]-old.offsets[l.link];
            l.link=dest;
            if(delta==0||l.locked)continue;
            int start=l.start,end=l.end;
            if((long)start+delta<0||(long)Math.min(end,e.duration)+delta>=Integer.MAX_VALUE){
                l.link=-1;e.toast("Layer unlinked at project boundary");continue;
            }
            l.start+=delta;if(end!=Integer.MAX_VALUE)l.end+=delta;
            if(!fits(ls,l,l.row)){l.start=start;l.end=end;l.link=-1;e.toast("Layer unlinked to avoid overlap");}
        }
    }
}
