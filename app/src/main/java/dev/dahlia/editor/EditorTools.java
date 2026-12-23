package dev.dahlia.editor;

import android.app.Dialog;
import android.view.View;
import android.widget.*;
import java.util.*;

final class EditorTools {
    static int still(android.content.Context c){
        return 1000*Math.max(1,Math.min(30,c.getSharedPreferences("preferences",0).getInt("stillSeconds",3)));
    }
    static void number(Editor e,String title,int value,int low,int high,Editor.Change change){
        LinearLayout page=e.column();Dialog d=e.panel(title,page);
        EditText input=new EditText(e);input.setTextColor(e.palette.text);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|(low<0?android.text.InputType.TYPE_NUMBER_FLAG_SIGNED:0));
        input.setText(String.valueOf(value));input.selectAll();input.setContentDescription(title);
        page.addView(input,-1,e.dp(56));
        e.button(page,"Apply",true,()->{
            try{
                int n=Integer.parseInt(input.getText().toString().trim());
                if(n>=low&&n<=high){d.dismiss();change.apply(n);return;}
            }catch(NumberFormatException ignored){}
            input.setError("Enter "+low+" to "+high);
        });
        d.show();
    }
    static void layout(PreferencesPage p,Runnable back){
        Editor e=p.e;p.page("Editor layout",back);
        p.note("Choose a workspace for the next project you open. Projects work in both layouts.");
        boolean studio=e.prefs().getBoolean("studio",false);
        LinearLayout row=e.row(p.content);
        for(String label:new String[]{"Classic","Studio"}){
            boolean choice=label.equals("Studio");
            e.button(row,label,choice==studio,()->{
                e.prefs().edit().putBoolean("studio",choice).apply();layout(p,back);
            });
        }
        p.note("Studio puts media, layers, audio and frame controls next to the preview in landscape and below it in portrait.");
        QuickEdits.check(e,p.content,"Show tool labels",e.enabled("toolLabels")).setOnCheckedChangeListener((v,on)->e.prefs().edit().putBoolean("toolLabels",on).apply());
        e.button(p.content,"New stills · "+still(e)/1000+" s",false,()->number(e,"Still duration in seconds",still(e)/1000,1,30,n->{
            e.prefs().edit().putInt("stillSeconds",n).apply();layout(p,back);
        }));
    }
    static void search(Studio s){
        Editor e=s.e;e.pause();
        LinearLayout page=e.column();Dialog d=e.panel("Find a tool",page);
        EditText query=new EditText(e);query.setHint("Search tools");query.setTextColor(e.palette.text);query.setHintTextColor(e.palette.muted);
        query.setSingleLine(true);page.addView(query,-1,e.dp(56));
        e.label(page,"Star your favorites to bring them to the top.",14,50);
        LinearLayout list=e.column();page.addView(list,-1,-2);
        Runnable refresh=new Runnable(){
            public void run(){
                list.removeAllViews();
                String match=query.getText().toString().toLowerCase(Locale.ROOT).trim();
                for(boolean star:new boolean[]{true,false})for(TextView tool:s.tools){
                    String name=tool.getText().toString(),key="favoriteTool:"+name;
                    if(!name.toLowerCase(Locale.ROOT).contains(match)||e.prefs().getBoolean(key,false)!=star)continue;
                    LinearLayout row=e.row(list);
                    e.button(row,name,false,()->{d.dismiss();tool.performClick();});
                    TextView pin=e.button(row,star?"★":"☆",star,()->{e.prefs().edit().putBoolean(key,!star).apply();run();});
                    pin.setContentDescription((star?"Unstar ":"Star ")+name);
                    pin.setLayoutParams(new LinearLayout.LayoutParams(e.dp(56),e.dp(56)));
                }
                if(list.getChildCount()==0)e.label(list,"No matching tools",15,48);
            }
        };
        query.addTextChangedListener(new android.text.TextWatcher(){
            public void afterTextChanged(android.text.Editable text){refresh.run();}
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void onTextChanged(CharSequence t,int a,int b,int c){}
        });
        refresh.run();d.show();
    }
}
