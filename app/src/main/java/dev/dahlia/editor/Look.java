package dev.dahlia.editor;

import android.graphics.*;
import org.json.JSONArray;

/** Color settings use slider units. Translation is normalized for Media3. */
final class Look {
    static final String[] labels={"Brightness","Contrast","Saturation","Temperature","Hue","Fade","Exposure","Tint","Blacks","Whites","Red","Green","Blue","Shadow tone","Light tone"};
    final int mirror;
    Look mirrored(int flags){return new Look(zoom,values,entrance,ms,shadowHue,lightHue,keys,blur,flags);}
    final Keys keys;
    final VideoBlur blur;
    Look withBlur(VideoBlur b){return new Look(zoom,values,entrance,ms,shadowHue,lightHue,keys,b,mirror);}
    final float zoom;
    final int shadowHue,lightHue;
    private final int[] values;
    static final String[] entrances={"None","Zoom out","Rise","Slide left","Slide right","Pop"};
    static final Look DEFAULT=new Look(1,new int[labels.length]);
    final int entrance,ms;
    Look(float z,int[] v){this(z,v,0,500,210,38);}
    private Look(float z,int[] v,int type,int duration,int shadows,int lights){
        this(z,v,type,duration,shadows,lights,Keys.EMPTY,VideoBlur.OFF,0);
    }
    Look withKeys(Keys k){return new Look(zoom,values,entrance,ms,shadowHue,lightHue,k,blur,mirror);}
    private Look(float z,int[] v,int type,int duration,int shadows,int lights,Keys keys,VideoBlur b,int flags){
        mirror=flags&3;
        blur=b;
        this.keys=keys;
        shadowHue=Math.max(0,Math.min(359,shadows));lightHue=Math.max(0,Math.min(359,lights));
        zoom=LayoutMath.clamp(z,1,6);
        values=java.util.Arrays.copyOf(v,labels.length);
        entrance=type>=0&&type<entrances.length?type:0;
        ms=Math.max(100,Math.min(3000,duration));
    }
    Look motion(int type,int duration){return new Look(zoom,values,type,duration,shadowHue,lightHue,keys,blur,mirror);}
    Look colors(int[] v){return new Look(zoom,v,entrance,ms,shadowHue,lightHue,keys,blur,mirror);}
    Look tones(int shadows,int lights){return new Look(zoom,values,entrance,ms,shadows,lights,keys,blur,mirror);}
    float remaining(long local,int length){
        if(entrance==0||length<=1)return 0;
        float t=1-LayoutMath.clamp(local/(float)Math.max(1,Math.min(ms,length-1)),0,1);
        return t*t*t;
    }
    float scale(float r){
        if(entrance==1)return zoom*(1+.48f*r);
        if(entrance==5)return zoom*(1+.23f*(float)Math.sin(Math.PI*Math.cbrt(r))-.85f*r);
        return zoom;
    }
    float x(float base,float r){return entrance==3?base+r*(1+zoom/2-base):entrance==4?base-r*(1+zoom/2+base):base;}
    float y(float base,float r){return entrance==2?base+r*(1+zoom/2-base):base;}

    int value(int i){return values[i];}
    Look zoom(float z){return new Look(z,values,entrance,ms,shadowHue,lightHue,keys,blur,mirror);}
    boolean graded(){for(int v:values)if(v!=0)return true;return false;}
    JSONArray data() throws org.json.JSONException{
        JSONArray a=new JSONArray().put(zoom);
        for(int v:values)a.put(v);
        if(mirror!=0||blur.enabled()||keys.active()||entrance!=0||values[13]!=0||values[14]!=0)a.put(entrance).put(ms).put(shadowHue).put(lightHue);
        if(mirror!=0||keys.active()||blur.enabled())a.put(keys.data());
        if(mirror!=0||blur.enabled())a.put(blur.data());
        if(mirror!=0)a.put(mirror);
        return a;
    }
    static Look read(JSONArray a){
        if(a==null)return DEFAULT;
        int[] v=new int[labels.length];
        for(int i=0;i<v.length;i++)v[i]=Math.max(i==5||i>=13?0:-100,Math.min(100,a.optInt(i+1)));
        return new Look((float)a.optDouble(0,1),v,a.optInt(labels.length+1),a.optInt(labels.length+2,500),a.optInt(labels.length+3,210),a.optInt(labels.length+4,38),Keys.read(a.optJSONArray(labels.length+5)),VideoBlur.read(a.optJSONArray(labels.length+6)),a.optInt(labels.length+7));
    }
    ColorMatrix matrix(){
        ColorMatrix m=new ColorMatrix();m.setSaturation(1+values[2]/100f);
        float c=1+values[1]/100f,f=values[5]/200f,t=values[3]*.6f;
        float gain=c*(1-f),bias=(1-gain)*127.5f+values[0]*1.28f;
        if(values[4]!=0){
            double angle=values[4]*Math.PI/100;
            float a=(float)Math.cos(angle),b=(1-a)/3,d=(float)(Math.sin(angle)/Math.sqrt(3));
            m.postConcat(new ColorMatrix(new float[]{a+b,b-d,b+d,0,0,b+d,a+b,b-d,0,0,b-d,b+d,a+b,0,0,0,0,0,1,0}));
        }
        m.postConcat(new ColorMatrix(new float[]{gain,0,0,0,bias+t,0,gain,0,0,bias,0,0,gain,0,bias-t,0,0,0,1,0}));
        float exposure=(float)Math.pow(2,values[6]/50f);
        float black=values[8]*.85f,white=values[9]*.85f;
        float level=exposure*(1+(white-black)/255f);
        float tint=values[7]*.4f;
        m.postConcat(new ColorMatrix(new float[]{
            level*(1+values[10]/100f),0,0,0,black+tint,
            0,level*(1+values[11]/100f),0,0,black-tint,
            0,0,level*(1+values[12]/100f),0,black+tint,
            0,0,0,1,0}));
        if(values[13]!=0||values[14]!=0){
            int dark=Color.HSVToColor(new float[]{shadowHue,1,1});
            int light=Color.HSVToColor(new float[]{lightHue,1,1});
            float[] split=new ColorMatrix().getArray();
            for(int channel=0;channel<3;channel++){
                int shift=16-channel*8;
                float lift=((dark>>shift)&255)*values[13]/400f;
                float drop=(255-((light>>shift)&255))*values[14]/400f;
                split[channel*6]=1-(lift+drop)/255f;split[channel*5+4]=lift;
            }
            m.postConcat(new ColorMatrix(split));
        }
        return m;
    }
    float[] rgb(){
        float[] v=matrix().getArray(),out=new float[16];
        for(int i=0;i<3;i++){
            for(int j=0;j<3;j++)out[4*j+i]=v[5*i+j];
            out[12+i]=v[5*i+4]/255f;
        }
        out[15]=1;return out;
    }
}
