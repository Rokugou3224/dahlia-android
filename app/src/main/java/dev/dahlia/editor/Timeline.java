package dev.dahlia.editor;

import java.util.*;

/** All times in milliseconds. Ranges are closed at the start, open at the end. */
final class Timeline {
    static final class Clip {
        final String uri;
        final int from,to,length;
        final String mime;
        final float speed,shiftX,shiftY;
        final int rotation,fadeIn,fadeOut;
        final boolean mute,fill;
        Clip with(float rate,int angle,boolean silent,boolean crop,int in,int out){
            return new Clip(uri,from,to,mime,rate,angle,silent,crop,in,out,shiftX,shiftY,followPitch,look);
        }
        long keyTime(int source){
            if(source<=from)return 0;
            if(source>=to)return Keys.END;
            return Keys.tick(local(source-from),length);
        }
        Clip region(int a,int b){
            return new Clip(uri,a,b,mime,speed,rotation,mute,fill,a==from?fadeIn:0,b==to?fadeOut:0,shiftX,shiftY,followPitch,(a==from?look:look.motion(0,500)).withKeys(look.keys.slice(keyTime(a),keyTime(b))));
        }
        int source(int local){return (int)Math.min(to,(long)from+Math.round(local*speed));}
        int local(int source){return Math.min(length,Math.round(source/speed));}
        float opacity(int t){return look.keys.at(t,length).alpha*Sound.level(t,length,fadeIn,fadeOut);}

        boolean photo(){return mime.startsWith("image/");}
        Clip(String uri,int from,int to){this(uri,from,to,"");}
        Clip(String uri,int from,int to,String mime){
            this(uri,from,to,mime,1,0,false,false,0,0);
        }
        Clip(String uri,int from,int to,String mime,float speed,int rotation,boolean mute,boolean fill,int fadeIn,int fadeOut){
            this(uri,from,to,mime,speed,rotation,mute,fill,fadeIn,fadeOut,0,0);
        }
        Clip positioned(float x,float y){
            return new Clip(uri,from,to,mime,speed,rotation,mute,fill,fadeIn,fadeOut,x,y,followPitch,look);
        }
        Clip(String uri,int from,int to,String mime,float speed,int rotation,boolean mute,boolean fill,int fadeIn,int fadeOut,float x,float y){
            this(uri,from,to,mime,speed,rotation,mute,fill,fadeIn,fadeOut,x,y,false);
        }
        final boolean followPitch;
        float pitch(){return followPitch?speed:1f;}
        Clip(String uri,int from,int to,String mime,float speed,int rotation,boolean mute,boolean fill,int fadeIn,int fadeOut,float x,float y,boolean followPitch){
            this(uri,from,to,mime,speed,rotation,mute,fill,fadeIn,fadeOut,x,y,followPitch,Look.DEFAULT);
        }
        final Look look;
        boolean fast(){return speed>8;}
        Clip styled(Look style){
            return new Clip(uri,from,to,mime,speed,rotation,mute,fill,fadeIn,fadeOut,shiftX,shiftY,followPitch,style);
        }
        Clip(String uri,int from,int to,String mime,float speed,int rotation,boolean mute,boolean fill,int fadeIn,int fadeOut,float x,float y,boolean followPitch,Look look){
            this.look=look;
            this.followPitch=followPitch;
            shiftX=LayoutMath.clamp(x,-.9f,.9f);shiftY=LayoutMath.clamp(y,-.9f,.9f);
            this.mime=mime;this.speed=speed;this.rotation=rotation;this.mute=mute;this.fill=fill;
            if(!Float.isFinite(speed)||speed<=0)throw new IllegalArgumentException("Invalid clip speed");
            if(uri.isEmpty() || from<0 || to<=from) throw new IllegalArgumentException("Empty clip");
            this.uri=uri; this.from=from; this.to=to; this.length=Math.max(1,Math.round((to-from)/speed));
            this.fadeIn=Math.max(0,Math.min(length,fadeIn));
            this.fadeOut=Math.max(0,Math.min(length,fadeOut));
        }
    }
    final List<Clip> clips;
    final int[] offsets;
    final int total;
    Timeline(List<Clip> clips){
        if(clips.isEmpty())throw new IllegalArgumentException("Keep at least one clip");
        this.clips=Collections.unmodifiableList(new ArrayList<>(clips));
        offsets=new int[clips.size()+1];
        long sum=0;
        for(int i=0;i<clips.size();i++){
            sum+=clips.get(i).length;
            if(sum>Integer.MAX_VALUE)throw new IllegalArgumentException("Timeline too long");
            offsets[i+1]=(int)sum;
        }
        total=(int)sum;
    }
    int index(int time){
        int i=Arrays.binarySearch(offsets,Math.max(0,Math.min(total-1,time)));
        return i<0?-i-2:i;
    }
    int sourceTime(int time){
        int i=index(time);
        Clip c=clips.get(i);return Math.min(c.to-1,c.source(Math.max(0,Math.min(total-1,time))-offsets[i]));
    }
    Timeline append(List<Clip> tail){
        List<Clip> list=new ArrayList<>(clips);
        list.addAll(tail);
        return new Timeline(list);
    }
    Timeline delete(int i){
        List<Clip> list=new ArrayList<>(clips);
        list.remove(i);
        return new Timeline(list);
    }
    Timeline duplicate(int i){
        List<Clip> list=new ArrayList<>(clips);
        // Preview detects cuts by clip identity, including Auto blur's frame history.
        Clip source=list.get(i);
        list.add(i+1,source.styled(source.look));
        return new Timeline(list);
    }
    Timeline move(int i,int j){
        List<Clip> list=new ArrayList<>(clips);
        list.add(j,list.remove(i));
        return new Timeline(list);
    }
    Timeline split(int time){
        int i=index(time);
        Clip c=clips.get(i);
        int at=c.source(time-offsets[i]);
        if(at<=c.from || at>=c.to)throw new IllegalArgumentException("Scrub inside a clip to split");
        List<Clip> list=new ArrayList<>(clips);
        Clip left=c.region(c.from,at),right=c.region(at,c.to);
        long k=Keys.tick(time-offsets[i],c.length);
        list.set(i,left.styled(left.look.withKeys(c.look.keys.slice(0,k))));
        list.add(i+1,right.styled(right.look.withKeys(c.look.keys.slice(k,Keys.END))));
        return new Timeline(list);
    }
    Timeline trim(int time,boolean keepRight){
        int i=index(keepRight?time:time-1);
        Clip c=clips.get(i);
        int at=c.source(time-offsets[i]);
        if(at<=c.from || at>=c.to)throw new IllegalArgumentException("Choose a point inside the clip");
        List<Clip> list=new ArrayList<>(clips);
        // Trimming keeps the same clip. Splitting assigns effects to separate pieces.
        list.set(i,new Clip(c.uri,keepRight?at:c.from,keepRight?c.to:at,c.mime,c.speed,c.rotation,
            c.mute,c.fill,c.fadeIn,c.fadeOut,c.shiftX,c.shiftY,c.followPitch,c.look.withKeys(c.look.keys.slice(keepRight?c.keyTime(at):0,keepRight?Keys.END:c.keyTime(at)))));
        return new Timeline(list);
    }

    static final class History {
        final Deque<Timeline> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
        Timeline current;
        History(Timeline current){this.current=current;}
        void change(Timeline next){
            undo.push(current);
            if(undo.size()>50)undo.removeLast();
            redo.clear();
            current=next;
        }
        void step(boolean forward){
            Deque<Timeline> src=forward?redo:undo;
            if(src.isEmpty())return;
            (forward?undo:redo).push(current);
            current=src.pop();
        }
    }
}
