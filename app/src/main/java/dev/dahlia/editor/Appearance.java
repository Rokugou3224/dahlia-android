package dev.dahlia.editor;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.content.res.ColorStateList;
import java.util.Locale;

final class Appearance {
    final PreferencesPage page;
    final Editor e;
    int mode,color,glow;
    final SeekBar[] bars=new SeekBar[4];
    final TextView[] modes=new TextView[Palette.modes.length],swatches=new TextView[6];
    TextView code,preview,glowLabel;
    LinearLayout sample;
    Appearance(PreferencesPage page){
        this.page=page;e=page.e;mode=e.palette.mode;color=e.palette.raw;glow=e.palette.glow;
    }
    static void systemBars(Window w,boolean light){
        int flags=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        View v=w.getDecorView();int old=v.getSystemUiVisibility();
        v.setSystemUiVisibility(light?old|flags:old&~flags);
        w.setStatusBarColor(Color.TRANSPARENT);w.setNavigationBarColor(Color.TRANSPARENT);
    }
    static String hex(int color){return String.format(Locale.US,"#%06X",color&0xffffff);}
    void show(){
        page.page("Appearance",page::main);
        page.link("Animations",UiMotion.modes[UiMotion.mode(e)]+"   ·   Opening and loading",()->UiMotion.settings(page,this::show));
        page.link("Editor layout",e.prefs().getBoolean("studio",false)?"Studio":"Classic",()->EditorTools.layout(page,this::show));
        sample=e.column();page.content.addView(sample,-1,e.dp(110));
        sample.setPadding(e.dp(18),0,e.dp(18),0);
        preview=page.label(sample,"Dahlia",30,e.palette.text,900);
        code=page.label(sample,"",14,e.palette.accent,800);
        page.section("Theme");
        for(int i=0;i<Palette.modes.length/2;i++){
            LinearLayout row=e.row(page.content);
            for(int k:new int[]{2*i,2*i+1})modes[k]=e.button(row,Palette.modes[k],false,()->{mode=k;refresh();});
        }
        page.note("Auto uses Light from 7 AM to 7 PM local time, then Dark or OLED overnight.");
        page.section("Accent");
        for(int i=0;i<2;i++){
            LinearLayout row=e.row(page.content);
            for(int k:new int[]{3*i,3*i+1,3*i+2}){
                TextView t=e.button(row,Palette.names[k],false,()->{color=Palette.colors[k];sync();});
                t.setTextSize(13);swatches[k]=t;
            }
        }
        page.section("Custom color");
        for(int i=0;i<4;i++){
            int index=i;
            LinearLayout row=e.row(page.content);
            TextView name=page.label(row,new String[]{"Red","Green","Blue","Glow"}[i],14,e.palette.text,650);
            name.setLayoutParams(new LinearLayout.LayoutParams(e.dp(74),-2));
            if(i==3)glowLabel=name;
            SeekBar slider=new SeekBar(e);bars[i]=slider;slider.setMax(i==3?100:255);
            slider.setContentDescription(name.getText());row.addView(slider,new LinearLayout.LayoutParams(0,e.dp(46),1));
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar s,int value,boolean user){
                    if(!user)return;
                    if(index==3)glow=value;
                    else color=Color.rgb(bars[0].getProgress(),bars[1].getProgress(),bars[2].getProgress());
                    refresh();
                }
                public void onStartTrackingTouch(SeekBar s){}
                public void onStopTrackingTouch(SeekBar s){}
            });
        }
        page.note("Text contrast adjusts automatically. Set OLED glow to 0% for pure black.");
        page.note("The theme applies now. The launcher icon updates when you leave Dahlia from the project library. Custom colors use the nearest preset. Android themed icons may override it.");
        LinearLayout row=e.row(page.content);
        e.button(row,"Reset",false,()->{mode=3;color=Bloom.PINK;glow=65;sync();});
        e.button(row,"Apply",true,this::apply);
        sync();
    }
    void apply(){
        e.prefs().edit().putInt("mode",mode).putInt("accent",color).putInt("glow",glow).apply();
        e.theme();
        if(e.draft==null)e.home();
        page.main();
    }
    void sync(){
        bars[0].setProgress(Color.red(color));bars[1].setProgress(Color.green(color));
        bars[2].setProgress(Color.blue(color));bars[3].setProgress(glow);refresh();
    }
    void refresh(){
        Palette p=new Palette(e,mode,color,glow);
        android.graphics.drawable.GradientDrawable bg=p.backdrop(e);bg.setCornerRadius(e.dp(20));
        bg.setStroke(e.dp(1),p.card);sample.setBackground(bg);
        preview.setTextColor(p.accent);code.setTextColor(p.text);
        code.setText(Palette.modes[mode]+"     "+hex(color));glowLabel.setText("Glow "+glow+"%");
        for(int i=0;i<modes.length;i++){
            modes[i].setText((mode==i?"✓  ":"")+Palette.modes[i]);
            modes[i].setBackground(page.box(mode==i?p.fill:e.palette.card,15));
            modes[i].setTextColor(mode==i?p.onFill:e.palette.text);
        }
        for(int i=0;i<4;i++){
            int tint=i==3?e.palette.accent:new int[]{0xffec767c,0xff54b28b,0xff729df4}[i];
            bars[i].setThumbTintList(ColorStateList.valueOf(tint));bars[i].setProgressTintList(ColorStateList.valueOf(tint));
        }
        for(int i=0;i<6;i++){
            swatches[i].setBackground(page.box(Palette.colors[i],17));swatches[i].setTextColor(Color.BLACK);
            swatches[i].setText((color==Palette.colors[i]?"✓ ":"")+Palette.names[i]);
        }
    }
}
