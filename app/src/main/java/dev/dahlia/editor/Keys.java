package dev.dahlia.editor;

import java.util.*;
import org.json.*;

final class Keys {
    static final class Pose {
        final float x,y,scale,angle,alpha;
        Pose(float x,float y,float s,float r,float a){
            this.x=x;this.y=y;scale=s;angle=r;alpha=a;
        }
        Pose mix(Pose b,float f){
            return new Pose(x+(b.x-x)*f,y+(b.y-y)*f,scale+(b.scale-scale)*f,
                angle+(b.angle-angle)*f,alpha+(b.alpha-alpha)*f);
        }
    }
    static final Pose ID=new Pose(0,0,1,0,1);
    static final Keys EMPTY=new Keys(new TreeMap<>(),false);
    final NavigableMap<Long,Pose> points;
    final Easing curve;
    // A clipped segment follows the corresponding interval of the original easing.
    static final class Window {
        final long end;
        final double lo,hi;
        Window(long end,double lo,double hi){this.end=end;this.lo=lo;this.hi=hi;}
    }
    final Map<Long,Window> windows=new HashMap<>();
    void inherit(Keys source){
        for(Map.Entry<Long,Window> e:source.windows.entrySet())
            if(points.containsKey(e.getKey())&&Long.valueOf(e.getValue().end).equals(points.higherKey(e.getKey())))
                windows.put(e.getKey(),e.getValue());
    }
    static final long UNIT=1_000_000_000L, END=1000*UNIT;
    static final String TAG="Dahlia-ticks-v2";
    static TreeMap<Long,Pose> expand(TreeMap<Integer,Pose> p){
        TreeMap<Long,Pose> result=new TreeMap<>();
        for(Map.Entry<Integer,Pose> e:p.entrySet())result.put(UNIT*e.getKey(),e.getValue());
        return result;
    }
    Keys(TreeMap<Integer,Pose> p,boolean smooth){
        this(expand(p),smooth?Easing.SMOOTH:Easing.LINEAR);
    }
    Keys(TreeMap<Long,Pose> p,Easing curve){
        points=Collections.unmodifiableNavigableMap(new TreeMap<>(p));this.curve=curve;
    }
    boolean active(){return !points.isEmpty();}
    static long tick(long t,int length){
        return Math.round(END*Math.max(0d,Math.min(1d,t/(double)Math.max(1,length-1))));
    }
    static int ms(long t,int length){return (int)Math.round(t/(double)END*Math.max(0,length-1));}
    Pose get(int legacy){return get(legacy*UNIT);}
    Pose at(long t,int length){return active()?get(tick(t,length)):ID;}
    Pose get(long t){
        if(!active())return ID;
        Map.Entry<Long,Pose> a=points.floorEntry(t),b=points.ceilingEntry(t);
        if(a==null)return b.getValue();
        if(b==null||a.getKey().equals(b.getKey()))return a.getValue();
        float f=(t-a.getKey())/(float)(b.getKey()-a.getKey());
        Window w=windows.get(a.getKey());
        if(w==null)return a.getValue().mix(b.getValue(),curve.map(f));
        float lo=curve.map((float)w.lo),hi=curve.map((float)w.hi);
        float y=curve.map((float)(w.lo+(w.hi-w.lo)*f));
        return a.getValue().mix(b.getValue(),hi==lo?f:Math.min(1,Math.max(0,(y-lo)/(hi-lo))));
    }
    Keys reversed(){
        TreeMap<Long,Pose> out=new TreeMap<>();
        for(Map.Entry<Long,Pose> entry:points.entrySet())out.put(END-entry.getKey(),entry.getValue());
        Keys result=new Keys(out,curve.reverse());
        windows.forEach((start,w)->result.windows.put(END-w.end,new Window(END-start,1-w.hi,1-w.lo)));
        return result;
    }
    static Keys preset(int i){
        TreeMap<Integer,Pose> p=new TreeMap<>();
        Pose zoom=new Pose(0,0,1.4f,0,1),clear=new Pose(0,0,1,0,0);
        p.put(0,ID);p.put(1000,ID);
        switch(i){
            case 0:p.put(1000,zoom);break;
            case 1:p.put(0,zoom);break;
            case 2:p.put(0,new Pose(-.5f,0,1,0,0));p.put(300,ID);break;
            case 3:p.put(0,new Pose(0,.3f,1,0,0));p.put(300,ID);break;
            case 4:p.put(0,clear);p.put(300,ID);break;
            case 5:p.put(700,ID);p.put(1000,clear);break;
            case 6:p.put(1000,new Pose(0,0,1,360,1));break;
            case 7:p.put(500,zoom);break;
            case 8:
                p.put(0,new Pose(0,-.5f,1,0,1));
                p.put(350,ID);p.put(490,new Pose(0,-.18f,1,0,1));
                p.put(630,ID);p.put(750,new Pose(0,-.06f,1,0,1));p.put(870,ID);break;
            case 9:case 10:case 11:
                Random random=new Random(170);
                float strength=(i-8)*.015f;
                for(int t=40;t<1000;t+=40){
                    float f=strength*(i==11?1-t/1000f:1);
                    p.put(t,new Pose((2*random.nextFloat()-1)*f,(2*random.nextFloat()-1)*f,
                        1+3*f,(2*random.nextFloat()-1)*40*f,1));
                }
                break;
        }
        return new Keys(expand(p),i==6?Easing.LINEAR:Easing.SMOOTH);
    }
    Keys twice(boolean ping){
        TreeMap<Long,Pose> src=new TreeMap<>(points),out=new TreeMap<>();
        src.put(0L,get(0L));src.put(END,get(END));
        for(long t:src.keySet()){
            out.put(Math.round(t*(ping?.5:.5-1d/END)),src.get(t));
            out.put(ping?END-Math.round(t*.5):END/2+Math.round(t*.5),src.get(t));
        }
        if(out.size()!=2*src.size()-(ping?1:0))throw new IllegalArgumentException();
        return new Keys(out,curve);
    }
    Keys slice(long a,long b){
        if(!active()||(a==0&&b==END))return this;
        TreeMap<Long,Pose> part=new TreeMap<>();
        part.put(0L,get(a));
        if(b>a){
            for(Map.Entry<Long,Pose> entry:points.subMap(a,false,b,false).entrySet())
                part.put(Math.round((double)END*(entry.getKey()-a)/(b-a)),entry.getValue());
            part.put(END,get(b));
        }
        Keys result=new Keys(part,curve);
        if(b<=a||curve.x==curve.y&&curve.u==curve.v)return result;
        for(long start:points.keySet()){
            Long end=points.higherKey(start);
            if(end==null||end<=a||start>=b)continue;
            long left=Math.max(start,a),right=Math.min(end,b);
            Window w=windows.get(start);
            if(w==null&&start==left&&end==right)continue;
            double lo=w==null?0:w.lo,hi=w==null?1:w.hi;
            double scale=(hi-lo)/(end-start);
            long l=Math.round((double)END*(left-a)/(b-a)),r=Math.round((double)END*(right-a)/(b-a));
            result.windows.put(l,new Window(r,lo+(left-start)*scale,lo+(right-start)*scale));
        }
        return result;
    }
    JSONArray data()throws JSONException{
        if(!active())return null;
        JSONArray easing=curve.data();
        if(!windows.isEmpty()){
            JSONArray ranges=new JSONArray();
            for(long start:new TreeSet<>(windows.keySet())){
                Window w=windows.get(start);
                ranges.put(new JSONArray().put(start).put(w.end).put(w.lo).put(w.hi));
            }
            easing.put(ranges);
        }
        JSONArray a=new JSONArray().put(easing).put(TAG);
        for(Map.Entry<Long,Pose> item:points.entrySet()){
            Pose p=item.getValue();
            a.put(new JSONArray().put(item.getKey()).put(p.x).put(p.y).put(p.scale).put(p.angle).put(p.alpha));
        }
        return a;
    }
    static Keys read(JSONArray a){
        if(a==null)return EMPTY;
        TreeMap<Long,Pose> p=new TreeMap<>();
        boolean precise=TAG.equals(a.opt(1));
        for(int i=precise?2:1;i<a.length();i++){
            JSONArray v=a.optJSONArray(i);
            if(v==null||v.length()!=6)throw new IllegalArgumentException("Invalid key");
            long t=v.optLong(0,-1);
            if(t<0||t>(precise?END:1000)||v.optDouble(0)!=t)throw new IllegalArgumentException("Invalid key time");
            if(!precise)t*=UNIT;
            if(p.containsKey(t))throw new IllegalArgumentException("Duplicate key");
            float x=(float)v.optDouble(1),y=(float)v.optDouble(2),s=(float)v.optDouble(3),
                r=(float)v.optDouble(4),o=(float)v.optDouble(5);
            if(t>=0&&t<=END&&Math.abs(x)<=1&&Math.abs(y)<=1&&s>=.1f&&s<=3&&Math.abs(r)<=720&&o>=0&&o<=1)
                p.put(t,new Pose(x,y,s,r,o));
            else throw new IllegalArgumentException("Invalid pose");
        }
        Keys result=new Keys(p,Easing.read(a.optJSONArray(0)));
        JSONArray easing=a.optJSONArray(0);
        if(precise&&easing!=null&&easing.length()>4){
            JSONArray ranges=easing.optJSONArray(4);
            if(ranges==null||ranges.length()>p.size())throw new IllegalArgumentException("Invalid easing ranges");
            for(int i=0;i<ranges.length();i++){
                JSONArray row=ranges.optJSONArray(i);
                if(row==null||row.length()!=4)throw new IllegalArgumentException("Invalid easing segment");
                long start=row.optLong(0,-1),end=row.optLong(1,-1);
                double lo=row.optDouble(2),hi=row.optDouble(3);
                if(!p.containsKey(start)||!Long.valueOf(end).equals(p.higherKey(start))||!(lo>=0&&lo<hi&&hi<=1))
                    throw new IllegalArgumentException("Invalid easing bounds");
                result.windows.put(start,new Window(end,lo,hi));
            }
        }
        return result;
    }
}
