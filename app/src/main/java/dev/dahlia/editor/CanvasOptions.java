package dev.dahlia.editor;

import android.widget.*;
import android.text.*;
import android.graphics.*;
import android.view.*;
import java.util.*;

final class CanvasOptions {
    final Editor e;
    final PreferencesPage page;
    EditText width,height;
    TextView info,apply,save;
    LinearLayout saved;
    int[] size;
    String ratio;
    CanvasOptions(Editor editor){e=editor;page=new PreferencesPage(e);}
    static String simplify(int w,int h){
        int a=w,b=h;
        while(b!=0){int t=a%b;a=b;b=t;}
        return w/a+":"+h/a;
    }
    static int[] fit(int w,int h,int span){
        if(w<=0||h<=0||Math.max(w,h)>4L*Math.min(w,h))return null;
        double scale=span/(2.0*Math.max(w,h));
        return new int[]{2*(int)Math.round(w*scale),2*(int)Math.round(h*scale)};
    }
    void show(){
        page.page("Project canvas",page.d::dismiss);
        LinearLayout root=page.content;
        FrameLayout preview=new FrameLayout(e);
        preview.setBackground(page.box(e.palette.card,18));
        root.addView(preview,-1,e.dp(146));
        info=new TextView(e);info.setGravity(Gravity.CENTER);info.setTextColor(e.palette.onFill);
        info.setBackground(page.box(e.palette.fill,7));preview.addView(info);
        TextView detail=e.label(root,"",15,40);
        LinearLayout row=e.row(root);
        width=input(row,"Width");e.button(row,"Swap",false,()->set(height.getText()+":"+width.getText()));
        height=input(row,"Height");
        LinearLayout actions=e.row(root);
        save=e.button(actions,"Save preset",false,this::remember);
        apply=e.button(actions,"Apply",true,()->commit(size[0],size[1]));
        TextWatcher watch=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){
                int w=number(width),h=number(height);
                size=fit(w,h,Math.max(e.draft.sourceWidth,e.draft.sourceHeight));
                boolean valid=size!=null;
                for(TextView v:new TextView[]{apply,save}){v.setEnabled(valid);v.setAlpha(valid?1:.4f);}
                info.setVisibility(valid?View.VISIBLE:View.INVISIBLE);
                if(!valid){detail.setText("Enter a ratio between 1:4 and 4:1");return;}
                ratio=simplify(w,h);
                detail.setText(ratio+"     ·     "+size[0]+" × "+size[1]+" px");
                float scale=Math.min(210f/w,126f/h);
                info.setLayoutParams(new FrameLayout.LayoutParams(e.dp(Math.round(w*scale)),e.dp(Math.round(h*scale)),Gravity.CENTER));
            }
        };
        width.addTextChangedListener(watch);height.addTextChangedListener(watch);
        set(simplify(e.draft.width,e.draft.height));
        page.note("Enter proportions, such as 21 and 9. The longest side follows the original media.");
        e.button(root,"Original",false,()->commit(e.draft.sourceWidth,e.draft.sourceHeight));
        for(String group:new String[]{"16:9 9:16 1:1","4:5 4:3 3:4"}){
            LinearLayout line=e.row(root);
            for(String r:group.split(" "))e.button(line,r,false,()->set(r));
        }
        saved=e.column();root.addView(saved,-1,-2);drawSaved();
    }
    EditText input(LinearLayout row,String hint){
        EditText v=new EditText(e);v.setInputType(InputType.TYPE_CLASS_NUMBER);
        v.setMaxLines(1);v.setHorizontallyScrolling(false);v.setTextSize(17);v.setHint(hint);v.setContentDescription(hint);v.setGravity(Gravity.CENTER);
        v.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        v.setTextColor(e.palette.text);v.setHintTextColor(e.palette.muted);
        row.addView(v,new LinearLayout.LayoutParams(0,e.dp(52),1));return v;
    }
    int number(EditText v){try{return Integer.parseInt(v.getText().toString());}catch(Exception ex){return 0;}}
    void set(String r){String[] a=r.split(":",-1);width.setText(a[0]);height.setText(a[1]);}
    TreeSet<String> presets(){return new TreeSet<>(e.prefs().getStringSet("ratios",Collections.emptySet()));}
    void remember(){TreeSet<String> all=presets();all.add(ratio);store(all);e.toast("Saved "+ratio);}
    void store(Set<String> all){e.prefs().edit().putStringSet("ratios",all).apply();drawSaved();}
    void drawSaved(){
        saved.removeAllViews();
        for(String r:presets()){
            LinearLayout row=e.row(saved);e.button(row,r,false,()->set(r));
            e.button(row,"Remove",false,()->{TreeSet<String> all=presets();all.remove(r);store(all);});
        }
    }
    void commit(int w,int h){
        e.draft.width=w;e.draft.height=h;e.draft.resolution=0;
        e.studio.qualityLabel();e.stage.setAspect(w/(float)h);e.update();page.d.dismiss();
    }
}
