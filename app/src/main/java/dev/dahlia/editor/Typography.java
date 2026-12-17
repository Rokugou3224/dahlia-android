package dev.dahlia.editor;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;

/** A working copy keeps the original layer untouched until Done. */
final class Typography extends LinearLayout {
    final Editor e;
    final Layer style=new Layer(1,1);
    final LinearLayout controls,tabs;
    final ScrollView scroll;
    final Runnable redraw;
    int selected,fontPage;
    static final int[] COLORS={Color.WHITE,Color.BLACK,0xffeeee55,0xffff77ad,0xff60e5ec,0xffaa90ff,
        0xffff7066,0xffffaa52,0xffbbf775,0xff49dca2,0xff6da6ff,0xffc7c7cc};
    Typography(Editor editor,Runnable redraw){
        super(editor);
        e=editor;this.redraw=redraw;
        Layer original=e.stage.layers[e.textSlot];
        if(original!=null){
            try{style.restore(original.data());}catch(org.json.JSONException ex){throw new IllegalStateException(ex);}
        }else{
            style.x=.5f;style.y=.78f;style.size=.72f;
            if(e.textSlot>1)style.start=Math.max(0,Math.min(e.duration-1,e.strip.getProgress()));
        }
        setOrientation(VERTICAL);
        tabs=strip(this);
        scroll=new ScrollView(e);
        controls=e.column();scroll.addView(controls);
        addView(scroll,new LayoutParams(-1,0,1));
        for(String tab:new String[]{"Styles","Fonts","Layout","Effects","Fades"}){
            int i=tabs.getChildCount();
            chip(tabs,tab,false,()->{
                e.getSystemService(android.view.inputmethod.InputMethodManager.class)
                    .hideSoftInputFromWindow(getWindowToken(),0);
                selected=i;showTools();scroll.scrollTo(0,0);
            });
        }
        showTools();
    }
    LinearLayout strip(LinearLayout parent){
        HorizontalScrollView sc=new HorizontalScrollView(e);sc.setHorizontalScrollBarEnabled(false);
        LinearLayout line=new LinearLayout(e);
        sc.addView(line);parent.addView(sc,-1,e.dp(52));return line;
    }
    void tint(TextView v,boolean active,int fill){
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(e.dp(13));bg.setColor(fill);
        if(active)bg.setStroke(e.dp(2),e.palette.accent);
        v.setBackground(bg);
    }
    TextView chip(LinearLayout line,String name,boolean active,Runnable action){
        TextView v=new TextView(e);v.setGravity(Gravity.CENTER);v.setText(name);
        v.setTextColor(Color.WHITE);v.setTextSize(14);v.setPadding(e.dp(12),0,e.dp(12),0);
        v.setMinWidth(e.dp(46));tint(v,active,0xff242329);
        v.setOnClickListener(x->action.run());
        LayoutParams lp=new LayoutParams(-2,e.dp(46));lp.setMargins(e.dp(3),e.dp(3),e.dp(3),0);
        line.addView(v,lp);return v;
    }
    interface Change{void set(int value);}
    void slider(String name,int value,int min,int max,String unit,Change change){
        TextView label=new TextView(e);label.setTextColor(e.palette.text);
        label.setPadding(e.dp(10),e.dp(6),0,0);controls.addView(label);
        SeekBar bar=new SeekBar(e);bar.setMin(min);bar.setMax(max);bar.setProgress(value);
        bar.setContentDescription(name);
        bar.setProgressTintList(ColorStateList.valueOf(e.palette.accent));
        bar.setThumbTintList(ColorStateList.valueOf(e.palette.accent));
        boolean time=unit.equals("s");
        Change display=n->label.setText(name+"    "+(time?String.format(java.util.Locale.US,"%.2f",n*.05):String.valueOf(n))+unit);
        display.set(bar.getProgress());
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int n,boolean user){
                if(user){change.set(n);display.set(n);redraw.run();}
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        controls.addView(bar,-1,e.dp(44));
    }
    void palette(boolean edge){
        LinearLayout row=strip(controls);
        for(int color:COLORS){
            TextView v=chip(row,"",false,()->{
                if(edge){style.edge=color;style.outline=true;}else style.ink=color;
                for(int i=0;i<COLORS.length;i++)tint((TextView)row.getChildAt(i),color==COLORS[i],COLORS[i]);
                redraw.run();
            });
            tint(v,(edge?style.edge:style.ink)==color,color);
            v.setContentDescription(String.format("%s #%06X",edge?"Outline":"Text",color&0xffffff));
        }
    }
    void toggle(LinearLayout row,String name,boolean on,Runnable action){
        chip(row,name,on,()->{action.run();redraw.run();showTools();});
    }
    void choose(String id){
        style.custom=id;style.font=0;selected=1;
        fontPage=Math.max(0,new java.util.ArrayList<>(e.fonts.entries().keySet()).indexOf(id)/6);redraw.run();showTools();
    }
    void showTools(){
        for(int i=0;i<tabs.getChildCount();i++){
            TextView tab=(TextView)tabs.getChildAt(i);
            tab.setSelected(i==selected);tab.setTextColor(i==selected?e.palette.accent:e.palette.muted);
            tint(tab,i==selected,e.palette.card);
        }
        controls.removeAllViews();
        LinearLayout row=strip(controls);
        if(selected==0){
            String[] names={"Clean","Caption","Petal","Neon","Film"};
            int[] inks={Color.WHITE,Color.WHITE,Bloom.PINK,0xff60e5ec,0xffffdf85};
            int[] faces={0,4,8,7,1};
            for(int i=0;i<names.length;i++){
                int k=i;
                TextView sample=chip(row,names[k],false,()->{
                    style.custom="";style.font=faces[k];style.ink=inks[k];style.italic=k==4;
                    style.outline=k==1;style.edge=Color.BLACK;style.stroke=10;
                    style.shadow=k==2||k==4;style.glow=k==3;style.backplate=k==1;
                    redraw.run();showTools();
                });
                sample.setTypeface(Layer.face(faces[k],k==4));sample.setTextColor(inks[k]);
                if(k==3)sample.setShadowLayer(10,0,0,inks[k]);
            }
            palette(false);
            slider("Size",Math.round(style.size*100),5,100,"%",v->style.size=v/100f);
            slider("Opacity",Math.round(style.alpha*100),1,100,"%",v->style.alpha=v/100f);
        }else if(selected==1){
            chip(row,"＋ Import",false,()->e.fonts.pick(this,null));
            toggle(row,"Italic",style.italic,()->style.italic=!style.italic);
            java.util.Map<String,String> fonts=e.fonts.entries();
            if(fontPage*6>=fonts.size())fontPage=0;
            if(fontPage>0)chip(row,"Previous",false,()->{fontPage--;showTools();});
            int index=0;
            for(java.util.Map.Entry<String,String> entry:fonts.entrySet()){
                if(index++<fontPage*6)continue;
                if(index>fontPage*6+6)break;
                String id=entry.getKey();
                String label=entry.getValue();
                if(java.util.Collections.frequency(fonts.values(),label)>1)label+=" · "+id.substring(0,6);
                TextView sample=chip(row,label,style.custom.equals(id),()->choose(id));
                sample.setTypeface(e.fonts.get(id));
                sample.setContentDescription(entry.getValue()+" "+id.substring(0,6));
            }
            if(fonts.size()>(fontPage+1)*6)chip(row,"Next",false,()->{fontPage++;showTools();});
            LinearLayout built=strip(controls);
            String[] names={"Sans","Serif","Mono","Script","Condensed","Rounded","Light","Black","Nunito",
                "Thin","Medium","Serif Mono","Casual","Nunito Regular"};
            for(int i:new int[]{8,13,0,1,2,3,4,5,6,7,9,10,11,12}){
                TextView sample=chip(built,names[i],style.custom.isEmpty()&&style.font==i,()->{
                    style.custom="";style.font=i;redraw.run();showTools();
                });
                sample.setTypeface(Layer.face(i,style.italic));
            }
        }else if(selected==2){
            controls.removeViewAt(0);
            slider("Letter spacing",style.tracking,-5,40,"%",v->style.tracking=v);
            slider("Line spacing",style.leading,0,100,"%",v->style.leading=v);
            slider("Size",Math.round(style.size*100),5,100,"%",v->style.size=v/100f);
        }else if(selected==3){
            toggle(row,"Outline",style.outline,()->style.outline=!style.outline);
            toggle(row,"Glow",style.glow,()->{style.glow=!style.glow;if(style.glow)style.shadow=false;});
            toggle(row,"Shadow",style.shadow,()->{style.shadow=!style.shadow;if(style.shadow)style.glow=false;});
            toggle(row,"Background",style.backplate,()->style.backplate=!style.backplate);
            if(style.outline){
                palette(true);
                slider("Outline width",style.stroke,1,20,"%",v->style.stroke=v);
            }
        }else{
            int limit=Math.max(1,Math.min(100,(Math.min(style.end,e.duration)-style.start)/50));
            chip(row,"Reset fades",false,()->{style.fadeIn=style.fadeOut=0;redraw.run();showTools();});
            slider("Fade in",style.fadeIn/50,0,limit,"s",v->style.fadeIn=v*50);
            slider("Fade out",style.fadeOut/50,0,limit,"s",v->style.fadeOut=v*50);
            e.label(controls,"Overlapping fades shorten together to fit the title.",13,54);
        }
    }
}
