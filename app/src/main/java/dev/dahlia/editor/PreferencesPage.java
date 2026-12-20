package dev.dahlia.editor;

import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;

final class PreferencesPage {
    final Editor e;
    final Dialog d;
    final LinearLayout frame,content,bar;
    final ScrollView scroll;
    boolean sending;
    Runnable back;
    PreferencesPage(Editor editor){
        e=editor;
        d=new Dialog(e,android.R.style.Theme_Material_NoActionBar){
            @Override public void onBackPressed(){if(!sending && back!=null)back.run();}
        };
        frame=e.column();frame.setGravity(Gravity.TOP);
        bar=e.row(frame);
        content=e.column();content.setGravity(Gravity.TOP);
        scroll=e.scroll(content);
        frame.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        d.setContentView(frame);
        Window w=d.getWindow();
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if(android.os.Build.VERSION.SDK_INT>=30)w.setDecorFitsSystemWindows(false);
        frame.setOnApplyWindowInsetsListener((v,i)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                int side=Math.max(0,(v.getWidth()-e.dp(600))/2);
                v.setPadding(in.left+side,in.top,in.right+side,in.bottom);
            }
            return i;
        });
    }
    void page(String name,Runnable onBack){
        back=onBack;bar.removeAllViews();content.removeAllViews();scroll.scrollTo(0,0);
        frame.setBackground(e.palette.backdrop(e));
        Appearance.systemBars(d.getWindow(),e.palette.light);
        bar.setPadding(e.dp(10),e.dp(6),e.dp(16),e.dp(6));
        TextView prev=label(bar,"‹",34,e.palette.accent,700);
        prev.setGravity(Gravity.CENTER);prev.setContentDescription("Back");
        prev.setLayoutParams(new LinearLayout.LayoutParams(e.dp(48),e.dp(52)));
        prev.setOnClickListener(v->{if(!sending)back.run();});
        label(bar,name,24,e.palette.text,850).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        content.setPadding(e.dp(19),e.dp(8),e.dp(19),e.dp(32));
        if(!d.isShowing())d.show();
        UiMotion.enter(e,content,200,8);
    }
    TextView label(LinearLayout parent,String name,int size,int color,int weight){
        TextView v=new TextView(e);v.setText(name);v.setTextSize(size);v.setTextColor(color);
        v.setTypeface(Typeface.create(Layer.nunito==null?Typeface.DEFAULT:Layer.nunito,weight,false));
        v.setPadding(0,e.dp(3),0,e.dp(3));parent.addView(v,-1,-2);return v;
    }
    void space(int n){content.addView(new Space(e),1,e.dp(n));}
    void section(String s){space(12);label(content,s,14,e.palette.accent,800);space(4);}
    void note(String s){label(content,s,15,e.palette.muted,500);}
    GradientDrawable box(int color,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(e.dp(radius));bg.setColor(color);return bg;
    }
    void link(String title,String detail,Runnable click){
        LinearLayout line=e.row(content);line.setPadding(e.dp(16),e.dp(11),e.dp(16),e.dp(11));
        line.setBackground(box(e.palette.card,18));
        LinearLayout words=e.column();line.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        label(words,title,17,e.palette.text,800);
        label(words,detail,13,e.palette.muted,500);
        label(line,"›",25,e.palette.accent,700).setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        line.setOnClickListener(v->click.run());space(9);
    }
    String version(){
        try{return e.getPackageManager().getPackageInfo(e.getPackageName(),0).versionName;}
        catch(Exception ignored){return "Development";}
    }
    void main(){
        page("Settings",d::dismiss);
        section("Your workspace");
        link("Appearance",Palette.modes[e.palette.mode]+"   ·   "+Appearance.hex(e.palette.raw),()->new Appearance(this).show());
        link("Imported fonts","Add and manage TTF and OTF files",()->e.fonts.manage(this));
        link("Editing preferences","Gestures, snapping, playback and haptics",e::editorSettings);
        link("Storage","Projects, recordings and temporary files",()->Workspace.storage(e));
        link("Diagnostics","Run Dahlia Bloom and compare performance",()->new Benchmark(this).show());
        section("Help shape Dahlia");
        link("Community & support","Discord, email and GitHub",this::community);
        link("Suggest a feature","Tell Roku what you’d like to make",()->new Feedback(this,false).show());
        link("Report a bug","Describe a problem or unexpected result",()->new Feedback(this,true).show());
        section("Project");
        link("About Dahlia","By Roku   ·   "+version(),this::about);
    }
    void external(String url){
        try{
            String action=url.startsWith("mailto:")?android.content.Intent.ACTION_SENDTO:android.content.Intent.ACTION_VIEW;
            e.startActivity(new android.content.Intent(action,android.net.Uri.parse(url)));
        }catch(android.content.ActivityNotFoundException|SecurityException ex){
            e.toast("No app could open this link. Hold the address to copy it.");
        }
    }
    void contact(String title,String url){
        link(title,"Open in another app",()->external(url));
        label(content,url.replace("mailto:",""),14,e.palette.muted,500).setTextIsSelectable(true);
        space(10);
    }
    void community(){
        page("Community & support",this::main);
        section("Meet other editors");
        contact("Join Dahlia Editing","https://discord.gg/NftwBjjD4T");
        section("Get help");
        contact("Email Roku","mailto:DahliaByRoku@gmail.com");
        section("Contribute to Dahlia");
        note("Report an issue with steps to reproduce it, or fork the Android project and open a pull request. Include what changed and how you tested it.");
        contact("Android source on GitHub","https://github.com/Rokugou3224/dahlia-android");
    }
    void about(){
        page("About Dahlia",this::main);
        content.addView(new Bloom(e,true),e.dp(78),e.dp(78));
        label(content,"Dahlia by Roku",27,e.palette.text,900);
        note("Android   ·   "+version());
        section("Why Dahlia?");
        note("I wanted to finish an edit without hitting a paywall halfway through. Dahlia is a free video editor for quick cuts, music edits and longer stories.");
        section("How it’s built");
        note("Roku directs and tests Dahlia with community feedback. OpenAI Codex writes much of the code, helps design the interface and diagnoses bugs.");
        section("Your projects");
        note("Editing works offline. Projects stay on this device. Feedback goes to the developer’s Greenhouse inbox only when you tap Send. Videos, photos and audio are never attached.");
        section("Credits");
        note("AndroidX Media3   ·   Nunito under the SIL Open Font License");
        e.button(content,"Nunito license",false,()->{
            page("Nunito license",this::about);
            try(java.util.Scanner s=new java.util.Scanner(e.getResources().openRawResource(R.raw.nunito_license),"UTF-8")){
                note(s.useDelimiter("\\A").next());
            }catch(Exception ex){note("SIL Open Font License 1.1");}
        });
        section("Contact");
        label(content,"DahliaByRoku@gmail.com",16,e.palette.text,700).setTextIsSelectable(true);
    }
}
