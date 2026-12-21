package dev.dahlia.editor;
import java.util.*;

final class Rhythm {
    final float[][] power;
    float bass,mid,low,lo,hi,slow;
    double bpm;
    int phase;
    Rhythm(int ms){power=new float[3][Math.min(360000,1+(ms-1)/10)];}
    void rate(int rate){
        lo=coeff(160,rate);hi=coeff(4600,rate);slow=coeff(1200,rate);
    }
    static float coeff(int hz,int rate){return (float)(1-Math.exp(-2*Math.PI*hz/rate));}
    void sample(float v,int i){
        if(i<0||i>=power[0].length)return;
        bass+=lo*(v-bass);mid+=hi*(v-mid);low+=slow*(v-low);
        power[0][i]+=v*v;power[1][i]+=bass*bass;power[2][i]+=(mid-low)*(mid-low);
    }
    float[] flux(int band){
        float[] p=power[band],f=new float[p.length];
        double prev=0,avg=.01;
        for(int i=0;i<p.length;i++){
            double x=Math.sqrt(p[i]);
            f[i]=(float)Math.min(4,Math.max(0,x-prev)/(avg+.015));
            prev=.75*x+.25*prev;avg=.94*avg+.06*x;
        }
        return f;
    }
    static TreeSet<Integer> grid(int duration,double bpm,int anchor){
        TreeSet<Integer> out=new TreeSet<>();
        if(!(bpm>=30&&bpm<=300))return out;
        double step=60000/bpm,first=anchor%step;
        for(int i=0;i<10000;i++){
            long t=Math.round(first+i*step);
            if(t>=duration)break;
            out.add((int)t);
        }
        return out;
    }
    TreeSet<Integer> detect(int mode,int sensitivity,int duration,int loop){
        float[] f=flux(Math.max(0,mode-1));
        if(mode==0){
            float[] b=flux(1),s=flux(2);
            for(int i=0;i<f.length;i++)f[i]=.4f*f[i]+b[i]+.45f*s[i];
        }
        int n=f.length;
        float[] on=new float[n];
        double floor=0;
        for(int i=0;i<n;i++){
            floor=.96*floor+.04*f[i];
            on[i]=(float)Math.max(0,f[i]-(.25+floor)*(1.85-.016*sensitivity));
        }
        TreeSet<Integer> hits=new TreeSet<>();
        int last=-100;
        for(int i=0;i<n;i++)if(on[i]>0&&(i==0||on[i]>=on[i-1])&&(i+1==n||on[i]>on[i+1])){
            if(i-last<19-sensitivity/8){
                if(on[last]>=on[i])continue;
                hits.remove(last*10);
            }
            hits.add(i*10);last=i;
            if(hits.size()==10000)break;
        }
        if(mode!=0){
            if(loop>0&&!hits.isEmpty()){
                Integer[] base=hits.toArray(new Integer[0]);
                for(long start=loop;start<duration;start+=loop)for(int t:base){
                    if(start+t>=duration||hits.size()>=10000)return hits;
                    hits.add((int)start+t);
                }
            }
            return hits;
        }
        if(hits.size()<4)return new TreeSet<>();
        // A uniform click track gives a more accurate period than quantized lag peaks.
        double interval=(hits.last()-hits.first())/(double)(hits.size()-1);
        int index=0;
        boolean uniform=true;
        for(int time:hits)if(Math.abs(time-hits.first()-index++*interval)>12){uniform=false;break;}
        if(uniform&&interval>=199&&interval<=2001){
            bpm=Math.max(30,Math.min(300,Math.round(600000/interval)/10.));
            phase=hits.first();return grid(duration,bpm,phase);
        }
        // Correlate up to two minutes, then refine against multiple periods.
        int size=Math.min(12000,n);
        double[] corr=new double[1602];
        for(int k=1;k<corr.length&&k<size/2;k++){
            for(int i=k;i<size;i++)corr[k]+=on[i]*on[i-k];
            corr[k]/=size-k;
        }
        double best=0;
        bpm=0;phase=0;
        for(int q=300;q<=3000;q++){
            double step=60000.0/q,score=0;
            for(int h=1;h<=8;h++){
                int k=(int)Math.round(step*h);
                score+=(corr[k]+.55*(corr[k-1]+corr[k+1]))/Math.sqrt(h);
            }
            if(score<=0)continue;
            // Reward a consistent phase over the entire sample. Normalize by
            // the square root of the pulse count to reduce half-time errors.
            double aligned=0;int anchor=0;
            for(int k=0;k<step;k++){
                double sum=0;
                for(double j=k;j<size;j+=step){
                    int i=(int)Math.round(j);
                    for(int d=-2;d<=2;d++)if(i+d>=0&&i+d<size)sum+=on[i+d]*(3-Math.abs(d));
                }
                if(sum>aligned){aligned=sum;anchor=k;}
            }
            score=Math.sqrt(score)*aligned*Math.sqrt(step);
            if(score>best){best=score;bpm=q/10.;phase=anchor*10;}
        }
        if(best==0)return new TreeSet<>();
        return grid(duration,bpm,phase);
    }
}
