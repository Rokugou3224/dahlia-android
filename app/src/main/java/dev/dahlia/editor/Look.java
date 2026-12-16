package dev.dahlia.editor;

import android.graphics.*;
import org.json.JSONArray;

/** Color settings use slider units. Translation is normalized for Media3. */
final class Look {
    static final String[] labels={"Brightness","Contrast","Saturation","Temperature","Hue","Fade"};
    static final Look DEFAULT=new Look(1,new int[labels.length]);
    final float zoom;
    private final int[] values;
    Look(float z,int[] v){zoom=LayoutMath.clamp(z,1,6);values=v.clone();}
    int value(int i){return values[i];}
    Look zoom(float z){return new Look(z,values);}
    boolean graded(){for(int v:values)if(v!=0)return true;return false;}
    JSONArray data() throws org.json.JSONException{
        JSONArray a=new JSONArray().put(zoom);
        for(int v:values)a.put(v);
        return a;
    }
    static Look read(JSONArray a){
        if(a==null)return DEFAULT;
        int[] v=new int[labels.length];
        for(int i=0;i<v.length;i++)v[i]=Math.max(i==5?0:-100,Math.min(100,a.optInt(i+1)));
        return new Look((float)a.optDouble(0,1),v);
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
