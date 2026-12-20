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
    final NavigableMap<Integer,Pose> points;
    final Easing curve;
    Keys(TreeMap<Integer,Pose> p,boolean smooth){
        this(p,smooth?Easing.SMOOTH:Easing.LINEAR);
    }
    Keys(TreeMap<Integer,Pose> p,Easing curve){
        points=Collections.unmodifiableNavigableMap(new TreeMap<>(p));this.curve=curve;
    }
    boolean active(){return !points.isEmpty();}
    static int tick(long t,int length){return Math.round(1000*LayoutMath.clamp(t/(float)Math.max(1,length-1),0,1));}
    Pose at(long t,int length){return active()?get(tick(t,length)):ID;}
    Pose get(int t){
        if(!active())return ID;
        Map.Entry<Integer,Pose> a=points.floorEntry(t),b=points.ceilingEntry(t);
        if(a==null)return b.getValue();
        if(b==null||a.getKey().equals(b.getKey()))return a.getValue();
        float f=(t-a.getKey())/(float)(b.getKey()-a.getKey());
        return a.getValue().mix(b.getValue(),curve.map(f));
    }
    Keys reversed(){
        TreeMap<Integer,Pose> out=new TreeMap<>();
        for(Map.Entry<Integer,Pose> entry:points.entrySet())out.put(1000-entry.getKey(),entry.getValue());
        return new Keys(out,curve.reverse());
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
        return new Keys(p,i==6?Easing.LINEAR:Easing.SMOOTH);
    }
    Keys twice(boolean ping){
        TreeMap<Integer,Pose> src=new TreeMap<>(points),out=new TreeMap<>();
        src.put(0,get(0));src.put(1000,get(1000));
        for(int t:src.keySet()){
            out.put(Math.round(t*(ping?.5f:.499f)),src.get(t));
            out.put(ping?1000-Math.round(t*.5f):500+Math.round(t*.5f),src.get(t));
        }
        if(out.size()!=2*src.size()-(ping?1:0))throw new IllegalArgumentException();
        return new Keys(out,curve);
    }
    Keys slice(int a,int b){
        if(!active()||(a==0&&b==1000))return this;
        TreeMap<Integer,Pose> part=new TreeMap<>();
        part.put(0,get(a));
        if(b>a){
            for(Map.Entry<Integer,Pose> entry:points.subMap(a,false,b,false).entrySet())
                part.put(Math.round(1000f*(entry.getKey()-a)/(b-a)),entry.getValue());
            part.put(1000,get(b));
        }
        return new Keys(part,curve);
    }
    JSONArray data()throws JSONException{
        if(!active())return null;
        JSONArray a=new JSONArray().put(curve.data());
        for(Map.Entry<Integer,Pose> item:points.entrySet()){
            Pose p=item.getValue();
            a.put(new JSONArray().put(item.getKey()).put(p.x).put(p.y).put(p.scale).put(p.angle).put(p.alpha));
        }
        return a;
    }
    static Keys read(JSONArray a){
        if(a==null)return EMPTY;
        TreeMap<Integer,Pose> p=new TreeMap<>();
        for(int i=1;i<a.length()&&i<=1001;i++){
            JSONArray v=a.optJSONArray(i);
            if(v==null)continue;
            int t=v.optInt(0,-1);
            float x=(float)v.optDouble(1),y=(float)v.optDouble(2),s=(float)v.optDouble(3),
                r=(float)v.optDouble(4),o=(float)v.optDouble(5);
            if(t>=0&&t<=1000&&Math.abs(x)<=1&&Math.abs(y)<=1&&s>=.1f&&s<=3&&Math.abs(r)<=720&&o>=0&&o<=1)
                p.put(t,new Pose(x,y,s,r,o));
        }
        return new Keys(p,Easing.read(a.optJSONArray(0)));
    }
}
