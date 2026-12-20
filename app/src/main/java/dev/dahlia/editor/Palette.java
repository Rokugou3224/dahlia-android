package dev.dahlia.editor;

import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

final class Palette {
    int nearest(){
        int best=0,score=Integer.MAX_VALUE;
        for(int i=0;i<colors.length;i++){
            int r=Color.red(raw)-Color.red(colors[i]),g=Color.green(raw)-Color.green(colors[i]),b=Color.blue(raw)-Color.blue(colors[i]);
            int distance=r*r+g*g+b*b;
            if(distance<score){score=distance;best=i;}
        }
        return best;
    }
    String alias(){return "Icon"+names[nearest()]+(light?"Light":"Dark");}
    void syncIcon(Editor e){
        String target=alias();
        if(target.equals(e.lastIcon))return;
        android.content.pm.PackageManager pm=e.getPackageManager();
        String pkg=e.getPackageName();
        try{
            android.content.ComponentName chosen=new android.content.ComponentName(pkg,pkg+"."+target);
            pm.getActivityInfo(chosen,android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS);
            // Enable the replacement before retiring the previous launcher entry.
            for(int pass=0;pass<2;pass++)for(String name:names)for(String tone:new String[]{"Light","Dark"}){
                String id="Icon"+name+tone;
                boolean on=id.equals(target);
                if(on!=(pass==0))continue;
                android.content.ComponentName item=new android.content.ComponentName(pkg,pkg+"."+id);
                int state=pm.getComponentEnabledSetting(item);
                boolean enabled=state==1 || (state==0 && id.equals("IconRoseDark"));
                if(enabled!=on)pm.setComponentEnabledSetting(item,on?1:2,android.content.pm.PackageManager.DONT_KILL_APP);
            }
            e.lastIcon=target;
        }catch(android.content.pm.PackageManager.NameNotFoundException|RuntimeException ignored){
            android.util.Log.w("Dahlia","Launcher color unavailable");
        }
    }
    static final String[] modes={"System","Light","Dark","OLED","Auto Dark","Auto OLED"};
    static int resolve(int mode,int hour){
        if(mode!=4&&mode!=5)return mode;
        return hour>=7&&hour<19?1:mode-2;
    }
    static final String[] names={"Rose","Lavender","Mint","Sky","Peach","Moonlight"};
    static final int[] colors={Bloom.PINK,Bloom.LILAC,0xff92efc4,0xff92ccff,0xffffb087,0xffe0e2ed};
    final int mode,raw,base,card,text,muted,accent,fill,onFill,glow,marker;
    final boolean light;
    Palette(Editor e){
        this(e,e.prefs().getInt("mode",3),e.prefs().getInt("accent",Bloom.PINK),
            e.prefs().getInt("glow",e.enabled("Ambient glow")?65:0));
    }
    Palette(Editor e,int mode,int raw,int glow){
        this.mode=mode;this.raw=raw;this.glow=glow;
        mode=resolve(mode,java.time.LocalTime.now().getHour());
        light=mode==1||(mode==0&&(e.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)!=Configuration.UI_MODE_NIGHT_YES);
        base=light?0xfffcf9fc:mode==3?Color.BLACK:0xff17161c;
        text=light?0xff211b24:0xfff9f5fb;
        muted=light?0xff594e5d:0xffbeb7c5;
        card=light?0xffeee9f0:mode==3?0xff17151a:0xff26252d;
        int a=raw;
        for(int i=0;i<20&&contrast(a,card)<4.6;i++)a=mix(a,light?Color.BLACK:Color.WHITE,.12f);
        marker=a;accent=a;fill=raw;onFill=Color.luminance(raw)>.179f?Color.BLACK:Color.WHITE;
    }
    static float contrast(int a,int b){
        float x=Color.luminance(a)+.05f,y=Color.luminance(b)+.05f;
        return Math.max(x,y)/Math.min(x,y);
    }
    static int mix(int a,int b,float amount){
        return Color.rgb(Math.round(Color.red(a)*(1-amount)+Color.red(b)*amount),
            Math.round(Color.green(a)*(1-amount)+Color.green(b)*amount),
            Math.round(Color.blue(a)*(1-amount)+Color.blue(b)*amount));
    }
    GradientDrawable backdrop(Editor e){
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{mix(base,raw,glow*.0036f),mix(base,raw,glow*.001f),base});
        bg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        bg.setGradientCenter(.13f,0);bg.setGradientRadius(e.dp(320));return bg;
    }
}
