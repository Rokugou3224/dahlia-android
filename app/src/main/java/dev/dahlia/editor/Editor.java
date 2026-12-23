package dev.dahlia.editor;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.*;
import androidx.media3.transformer.*;
import java.io.File;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static android.view.ViewGroup.LayoutParams.*;

public class Editor extends Activity {
    void videoBlur(int index){
        Timeline.Clip clip=draft.timeline.clips.get(index);
        VideoBlur old=clip.look.blur;
        int[] values={old.mode,old.enabled()?old.strength:75,old.angle};
        LinearLayout content=column();
        Dialog dialog=panel("Motion blur",content);
        label(content,"WORK IN PROGRESS · Motion blur can cause severe preview lag.",16,72).setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout modes=row(content);
        TextView note=label(content,"",14,56);
        slider(content,"Strength",values[1],0,v->values[1]=v);
        LinearLayout direction=column();content.addView(direction);
        TextView degrees=label(direction,"Angle   "+old.angle+"°",15,32);
        SeekBar angle=new SeekBar(this);angle.setMax(180);angle.setProgress(old.angle);
        angle.setContentDescription("Blur direction in degrees");direction.addView(angle,MATCH_PARENT,dp(48));
        listen(angle,v->{values[2]=v;degrees.setText("Angle   "+v+"°");});
        if(clip.fast())label(content,"Above 8× speed, blur appears in the exported video only.",14,48);
        String[] names={"Off","Auto","Directional"};
        for(String name:names)button(modes,name,false,()->{});
        Runnable refresh=()->{
            for(int i=0;i<3;i++)((TextView)modes.getChildAt(i)).setText((i==values[0]?"✓ ":"")+names[i]);
            direction.setVisibility(values[0]==2?View.VISIBLE:View.GONE);
            note.setText(values[0]==1?"Press Done and play the clip. Try 100% for fast motion. Auto needs consecutive frames.":
                values[0]==2?"Blur the entire frame along an angle. 0° is horizontal and 90° is vertical.":
                "Choose Auto or Directional to enable blur on this clip.");
        };
        for(int i=0;i<3;i++){
            int m=i;modes.getChildAt(m).setOnClickListener(v->{values[0]=m;refresh.run();});
        }
        refresh.run();
        dialog.findViewById(android.R.id.button1).setOnClickListener(v->{
            dialog.dismiss();
            if(draft==null||index>=draft.timeline.clips.size()||draft.timeline.clips.get(index)!=clip)return;
            VideoBlur next=values[0]==0||values[1]==0?VideoBlur.OFF:new VideoBlur(values[0],values[1],values[2]);
            if(old.mode!=next.mode||old.strength!=next.strength||old.angle!=next.angle)
                replace(index,clip.styled(clip.look.withBlur(next)));
        });
        dialog.show();
    }
    void layerMotion(Layer l){
        LinearLayout content=column();
        Dialog dialog=panel("Blur and mask",content);
        label(content,"WORK IN PROGRESS · Motion blur can cause severe preview lag.",16,72).setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        label(content,"Blur follows keyframed position, rotation and scale. 100% samples the previous 40 ms.",14,44);
        slider(content,"Motion blur",l.blur,0,v->{l.blur=v;stage.refresh();});
        label(content,"Mask size changes from start to end across the layer. Match both values for a fixed mask.",14,48);
        LinearLayout row=row(content);
        for(int i=0;i<Layer.MASKS.length;i++){
            if(i==3)row=row(content);
            int mode=i;
            button(row,Layer.MASKS[i],i==l.mask,()->{
                l.mask=mode;dialog.dismiss();layerMotion(l);
            });
        }
        if(l.mask!=0){
            QuickEdits.check(this,content,"Invert mask",l.inverse).setOnCheckedChangeListener((v,on)->{l.inverse=on;stage.refresh();});
            slider(content,"Feather",l.feather,0,v->{l.feather=v;stage.refresh();});
            slider(content,"Opening size",l.opening,0,v->{l.opening=v;stage.refresh();});
            slider(content,"Closing size",l.closing,0,v->{l.closing=v;stage.refresh();});
            button(content,"Reverse mask",false,()->{
                int value=l.opening;l.opening=l.closing;l.closing=value;
                dialog.dismiss();layerMotion(l);
            });
        }
        button(content,"Reset blur and mask",false,()->{
            l.blur=l.mask=l.opening=0;l.closing=100;dialog.dismiss();
        });
        dialog.setOnDismissListener(x->{if(stage!=null)update();});
        dialog.show();
    }
    String dahId;
    boolean dahPortable,dahBusy,dahLegacy;
    void exportDah(Draft project){
        LinearLayout page=column();
        Dialog sheet=panel("Export .dah project",page);
        CheckBox old=new CheckBox(this);old.setText("Export for Dahlia 17.0");page.addView(old);
        label(page,"Portable includes full source files, even trimmed sections, and custom fonts. Share only material you have permission to distribute.",15,64);
        button(page,"Portable · include media",true,()->{sheet.dismiss();chooseDah(project,true,old.isChecked());});
        label(page,"Linked saves edits only. Requires this installation, the original media and any custom fonts.",15,60);
        button(page,"Linked · edits only",false,()->{sheet.dismiss();chooseDah(project,false,old.isChecked());});
        sheet.show();
    }
    void chooseDah(Draft d,boolean portable,boolean old){
        if(old&&d.needsV3()){toast("These edits need Dahlia 17.2. Turn off 17.0 compatibility.");return;}
        dahLegacy=old;
        if(!old){pickDah(d,portable);return;}
        try{
            Legacy loss=new Legacy();loss.convert(new org.json.JSONObject(d.encode()));
            loss.confirm(this,()->pickDah(d,portable));
        }catch(Exception ex){toast("Could not convert project.");}
    }
    void pickDah(Draft d,boolean portable){
        if(dahBusy){toast("A project transfer is in progress.");return;}
        dahId=d==null?null:d.id;dahPortable=portable;
        Intent pick=new Intent(d==null?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(d==null?"*/*":"application/octet-stream");
        if(d!=null)pick.putExtra(Intent.EXTRA_TITLE,d.name.replaceAll("[^a-zA-Z0-9 _.-]","_")+".dah");
        try{startActivityForResult(pick,d==null?Dah.OPEN:Dah.SAVE);}
        catch(ActivityNotFoundException ex){toast("Install a document picker first.");}
    }
    void transferDah(boolean save,Uri uri){
        if(uri==null || !"content".equals(uri.getScheme()) || dahBusy)return;
        String id=dahId;
        boolean portable=dahPortable,old=dahLegacy;
        if(save && id==null){toast("Select the project again.");return;}
        dahBusy=true;
        toast(save?"Saving project…":"Importing project…");
        io.execute(()->{
            String message;
            try{
                if(save){
                    Draft source=Draft.read(id,drafts().getString(id,""));
                    try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        Dah.write(this,source,portable,out,old);
                    }
                    message="Saved .dah project";
                }else{
                    try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                        Draft imported=Dah.read(this,in);
                        Dah.check(drafts().importDraft(imported));
                    }
                    message="Imported as a new project";
                }
            }catch(java.io.FileNotFoundException ex){message="Missing file or link. Try a portable copy from the original device.";}
            catch(Exception | StackOverflowError ex){message=save?"Export failed. Check media access and storage.":"Cannot import. Check the .dah file and free space.";}
            String status=message;
            main.post(()->{
                dahBusy=false;
                if(isDestroyed())return;
                if(!save && library!=null)library.refreshProjects();
                toast(status);
            });
        });
    }
    static final int VIDEO=1, IMAGE=2, MUSIC=3,ADD=4,PIP=5;
    final FontLibrary fonts=new FontLibrary(this);
    final Handler main=new Handler(Looper.getMainLooper());
    final ExecutorService io=Executors.newFixedThreadPool(2);
    LinearLayout root;
    Studio studio;
    Insets safe=Insets.NONE;
    TextView clock,play,save,undo,redo;
    Stage stage;
    Filmstrip strip;
    Uri song;
    Draft draft;
    Timeline.History history;
    Wave wave;
    boolean autoOpening;
    boolean restoring,imagePending,previewStopped;
    ExoPlayer pip,upper;
    static final int UPPER=45;
    ExoPlayer player,music;
    int duration,originalVolume,musicVolume;
    String title="";
    boolean seeking;
    Transformer transformer;
    File temp;
    Dialog busy;
    TextView jobStatus,cancelExport;
    ProgressBar jobProgress;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}

    @Override public void onCreate(Bundle state){
        long created=Diagnostics.now();
        super.onCreate(state);
        if(state!=null){dahLegacy=state.getBoolean("dahLegacy");dahId=state.getString("dahId");dahPortable=state.getBoolean("dahPortable");}
        try{Layer.nunito=getResources().getFont(R.font.nunito);}catch(android.content.res.Resources.NotFoundException ignored){}
        root=new LinearLayout(this){
            private final Paint edge=new Paint();
            @Override protected void onDraw(Canvas c){
                super.onDraw(c);
                if(studio==null||stage==null||studio.getParent()!=this||stage.getParent()!=studio)return;
                // Continue the preview matte across a cutout without moving the video under it.
                int top=studio.getTop()+stage.getTop(),bottom=top+stage.getHeight();
                if(stage.getLeft()==0)c.drawRect(0,top,studio.getLeft(),bottom,edge);
                if(stage.getRight()==studio.getWidth())c.drawRect(studio.getRight(),top,getWidth(),bottom,edge);
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setWillNotDraw(false);
        theme();
        if(Build.VERSION.SDK_INT>=30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        root.setOnApplyWindowInsetsListener((v,w)->{
            Insets i=contentInsets(w,draft!=null);
            safe=i;
            if(studio!=null && studio.composer!=null && Build.VERSION.SDK_INT>=30)
                safe=Insets.max(i,w.getInsets(WindowInsets.Type.ime()));
            applyInsets();
            return w;
        });
        setContentView(root);
        Diagnostics.start(root,created);
        io.execute(()->ExportRecovery.cleanupInterrupted(getApplicationContext()));
        home();
        String pending=state!=null?state.getString("draft"):enabled("Resume after interruption")?prefs().getString("active",null):null;
        launchPending=pending==null && state==null && enabled("Opening animation") && UiMotion.active(this)!=0;
        if(launchPending && Build.VERSION.SDK_INT>=31){
            getSplashScreen().setOnExitAnimationListener(splash->{
                splash.remove();
                splashGone=true;
                root.postOnAnimation(this::startIntro);
            });
        }
        if(pending!=null){
            String id=pending;
            prefs().edit().remove("active").apply();
            autoOpening=true;
            try{
                open(Draft.read(id,drafts().getString(id,"")));
                if(state==null&&draft!=null){
                    Draft resumed=draft;
                    main.post(()->{
                        if(draft==resumed&&!isDestroyed()&&!isFinishing())
                            new AlertDialog.Builder(this).setTitle("Editing session restored")
                                .setMessage("Continue from your last save or recover an earlier edit as a copy.")
                                .setPositiveButton("Continue",null).setNeutralButton("Recovery", (dialog,w)->saveOptions()).show();
                    });
                }
            }catch(Exception e){home();}
            finally{autoOpening=false;}
            main.postDelayed(()->{if(draft!=null && id.equals(draft.id) && !isDestroyed())prefs().edit().putString("active",id).apply();},5000);
        }
    }

    LinearLayout column(){
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        return v;
    }
    LinearLayout row(LinearLayout parent){
        LinearLayout v=new LinearLayout(this);
        v.setGravity(Gravity.CENTER);
        parent.addView(v,MATCH_PARENT,WRAP_CONTENT);
        return v;
    }
    TextView label(LinearLayout parent,String text,int size,int height){
        TextView v=new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(palette.text);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(height));
        v.setPadding(dp(3),dp(4),dp(3),dp(4));
        boolean across=parent.getOrientation()==LinearLayout.HORIZONTAL;
        parent.addView(v,new LinearLayout.LayoutParams(across?0:MATCH_PARENT,WRAP_CONTENT,across?1:0));
        return v;
    }
    TextView button(LinearLayout parent,String text,boolean bright,Runnable action){
        TextView v=label(parent,text,15,50);
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(bright?palette.fill:palette.card);
        bg.setStroke(1,0x44ffffff);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55888888),bg,null));
        v.setTextColor(bright?palette.onFill:palette.text);
        ((LinearLayout.LayoutParams)v.getLayoutParams()).setMargins(dp(4),dp(5),dp(4),dp(5));
        v.setOnClickListener(x->action.run());
        return v;
    }
    ScrollView scroll(LinearLayout content){
        ScrollView s=new ScrollView(this);
        s.addView(content,MATCH_PARENT,WRAP_CONTENT);
        return s;
    }
    ProjectStore drafts(){return ProjectStore.get(this);}
    TextView saveState;
    Draft leaving;
    void reportSave(String id,boolean ok){
        if(isDestroyed()||isFinishing())return;
        if(draft!=null&&draft.id.equals(id)&&saveState!=null){
            TextView state=saveState;
            state.setText(ok?"Saved":"Save failed");
            state.setTextColor(ok?Color.WHITE:0xffff8f8f);
            if(ok)state.postDelayed(()->{if("Saved".contentEquals(state.getText()))state.setText("");},1600);
        }else if(!ok&&library!=null)library.refreshProjects();
        if(leaving!=null && leaving==draft && id.equals(draft.id)){
            leaving=null;
            if(!ok){saveOptions();return;}
            prefs().edit().remove("active").apply();
            home();
        }
    }
    void saveOptions(){
        if(draft==null)return;
        Draft target=draft;
        LinearLayout page=column();Dialog box=panel("Draft recovery",page);
        if(drafts().dirty(target.id))label(page,"Save failed. Free some space and retry before closing Dahlia.",15,72);
        button(page,"Retry save",true,()->{box.dismiss();persist();});
        button(page,"Save as copy",false,()->{box.dismiss();duplicate(target);});
        historyButtons(page,box,target);
        box.show();
    }
    void historyButtons(LinearLayout page,Dialog box,Draft target){
        int index=0;
        for(String json:drafts().history(target.id)){
            try{
                Draft previous=Draft.read(target.id,json);
                String title="Recover edit "+(++index)+" · "+java.text.DateFormat.getDateTimeInstance().format(new Date(previous.updated));
                button(page,title,false,()->{box.dismiss();previous.name=target.name+" recovered";duplicate(previous);});
            }catch(Exception ignored){}
        }
    }
    Home library;
    static Insets contentInsets(WindowInsets w,boolean editing){
        if(Build.VERSION.SDK_INT>=30){
            if(!editing)return w.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            Insets fixed=w.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()|
                WindowInsets.Type.captionBar()|WindowInsets.Type.displayCutout());
            return Insets.max(fixed,w.getInsets(WindowInsets.Type.navigationBars()));
        }
        Insets visible=w.getSystemWindowInsets();
        Insets i=editing?visible:Insets.max(w.getStableInsets(),visible);
        DisplayCutout cut=w.getDisplayCutout();
        if(cut==null)return i;
        return Insets.max(i,Insets.of(cut.getSafeInsetLeft(),cut.getSafeInsetTop(),
            cut.getSafeInsetRight(),cut.getSafeInsetBottom()));
    }
    void applyInsets(){
        int gap=draft==null?dp(16):0;
        root.setPadding(safe.left+gap,safe.top+(draft==null?dp(14):0),safe.right+gap,safe.bottom+(draft==null?dp(18):0));
    }
    long exportStarted;
    @Override public void onRestart(){long t=Diagnostics.now();super.onRestart();Diagnostics.draw(root,"Return to app",t);}
    void home(){
        leaving=null;
        long homeStart=Diagnostics.now();
        closePlayers();
        draft=null;history=null;journal=null;title="";missing.clear();relink=-1;navigation();applyInsets();
        root.removeAllViews();
        root.setBackground(palette.backdrop(this));
        library=new Home(this);
        root.addView(library,MATCH_PARENT,MATCH_PARENT);
        Diagnostics.draw(library,"Home layout to draw",homeStart);
    }
    void navigation(){
        boolean hide=draft!=null;
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController controller=getWindow().getInsetsController();
            if(controller!=null){
                if(hide){
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.hide(WindowInsets.Type.navigationBars());
                }else{
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_BARS_BY_SWIPE);
                    controller.show(WindowInsets.Type.navigationBars());
                }
            }
        }else{
            View decor=getWindow().getDecorView();
            int flags=View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            int old=decor.getSystemUiVisibility();
            decor.setSystemUiVisibility(hide?old|flags:old&~flags);
        }
        root.requestApplyInsets();
    }
    boolean launchPending,splashGone;
    void startIntro(){
        if(!launchPending||!hasWindowFocus()||isFinishing()||isDestroyed())return;
        launchPending=false;
        if(draft==null)UiMotion.play(this,findViewById(android.R.id.content));
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN)launchPending=false;
        return super.dispatchTouchEvent(event);
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(focus&&root!=null){
            navigation();
            // Warm activity launches can have no system splash to remove.
            if(launchPending)root.postOnAnimationDelayed(this::startIntro,
                Build.VERSION.SDK_INT>=31&&!splashGone?300:0);
        }
    }
    final BroadcastReceiver clockChange=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){refreshSchedule();}
    };
    void refreshSchedule(){
        if(palette.mode<4)return;
        if(palette.light==(Palette.resolve(palette.mode,java.time.LocalTime.now().getHour())==1))return;
        theme();
        if(library!=null)home();
    }
    @Override protected void onStart(){
        super.onStart();
        IntentFilter filter=new IntentFilter(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(clockChange,filter);
        refreshSchedule();
    }
    private boolean awaitingPicker;
    @Override public void startActivityForResult(Intent intent,int request,Bundle options){
        super.startActivityForResult(intent,request,options);
        if(request>=0)awaitingPicker=true;
    }
    @Override protected void onStop(){
        unregisterReceiver(clockChange);
        super.onStop();
        // Some launchers finish the task when its active alias is disabled.
        // Only swap after the library is hidden and no external result is pending.
        if(!isChangingConfigurations() && !awaitingPicker && draft==null && busy==null && !dahBusy && palette!=null)
            palette.syncIcon(this);
    }
    @Override protected void onResume(){
        super.onResume();
        awaitingPicker=false;
        if(library!=null){library.refreshExports();library.refreshPending();}
    }
    org.json.JSONObject copiedFx;boolean copiedVideo;
    Journal journal;
    int textSlot=1;

    final Set<Integer> loading=new HashSet<>();
    final Set<String> missing=new HashSet<>();
    int relink=-1;
    static final int EXTRA_AUDIO=6,EXTRACT=7,RELINK=8;
    SharedPreferences prefs(){return getSharedPreferences("preferences",MODE_PRIVATE);}
    boolean enabled(String key){return prefs().getBoolean(key,true);}
    void pulse(){
        if(enabled("Haptics"))root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }
    Palette palette;
    String lastIcon;
    void theme(){
        palette=new Palette(this);
        if(draft==null)root.setBackground(palette.backdrop(this));
        else root.setBackgroundColor(palette.base);
        Appearance.systemBars(getWindow(),palette.light);
        if(studio!=null)studio.recolor();
    }
    void settings(){pause();new PreferencesPage(this).main();}
    void editorSettings(){
        pause();
        LinearLayout page=column();
        Dialog box=panel("Editing preferences",page);
        for(String key:new String[]{"Bloom adaptive preview","Alignment guides","Timeline momentum","Opening animation","Snap to cuts and markers","Haptics","Music waveform","Resume after interruption"}){
            Switch s=new Switch(this);s.setText(key);s.setTextSize(16);s.setTextColor(palette.text);
            s.setMinHeight(dp(54));s.setChecked(enabled(key));
            s.setOnCheckedChangeListener((v,b)->{
                prefs().edit().putBoolean(key,b).apply();
                if(key.equals("Alignment guides") && stage!=null)stage.guides=b;
                if(key.equals("Music waveform") && song!=null)waveform();
            });
            page.addView(s,-1,-2);
        }
        int cap=Workspace.cap(this);
        label(page,"Bloom preview · "+(cap==0?"Native":cap+"p")+" · based on your latest guide. Changes apply on project open. Export is unchanged.",14,76);
        QuickEdits.check(this,page,"Preview gestures",prefs().getBoolean("gestures",false))
            .setOnCheckedChangeListener((v,b)->{prefs().edit().putBoolean("gestures",b).apply();if(studio!=null)studio.gestures();});
        label(page,"On empty preview space, double-tap and drag sideways to scrub or down to extract audio. Triple-tap to split the main track.",13,60);
        box.show();
    }
    void duplicate(Draft d){
        try{
            Draft copy=Draft.read(UUID.randomUUID().toString(),d.encode());
            copy.name=d.name+" copy";copy.updated=System.currentTimeMillis();
            drafts().save(copy.id,copy.encode(),true,ok->{
                if(isDestroyed())return;
                toast(ok?"Copy saved":"Copy could not be saved. Check storage.");
                if(library!=null)library.refreshProjects();
            });if(library!=null)library.refreshProjects();
        }catch(Exception ex){toast("Unable to copy project.");}
    }
    void restoreCopy(Draft d){
        String json=drafts().backup(d.id);
        if(json==null)return;
        try{
            Draft previous=Draft.read(d.id,json);
            previous.name=d.name+" recovered";duplicate(previous);
        }catch(Exception ex){toast("The backup is unreadable.");}
    }
    void historyState(){
        if(journal==null || undo==null)return;
        undo.setEnabled(!journal.past.isEmpty());redo.setEnabled(!journal.future.isEmpty());
        undo.setAlpha(undo.isEnabled()?1:.35f);redo.setAlpha(redo.isEnabled()?1:.35f);
    }
    KeyPanel petalTarget;
    Keys copiedMotion;
    void settingsForClip(int index,Timeline.Clip c){
        if(strip.getProgress()>=draft.timeline.total&&duration>draft.timeline.total)seek(draft.timeline.offsets[index]);
        pause();
        LinearLayout page=column();
        Dialog box=panel("Clip "+(index+1)+"   ·   "+time(c.length),page);
        LinearLayout tools=row(page);
        ClipControls controls=new ClipControls(this,index,c,box,page);
        TextView keys=button(page,"Keyframes",false,()->{if(controls.commit())new KeyPanel(this,index,null).open();});
        page.removeView(keys);page.addView(keys,1);
        if(!c.photo()){
            TextView blurButton=button(page,"Motion blur · "+new String[]{"Off","Auto","Directional"}[c.look.blur.mode],false,()->{
                if(controls.commit())videoBlur(index);
            });
            page.removeView(blurButton);page.addView(blurButton,1);
        }
        button(tools,"Color",false,()->{if(controls.commit())MotionTools.grade(this,index,draft.timeline.clips.get(index));});
        if(!c.photo()){
            button(tools,"Curve",false,()->{if(controls.commit())MotionTools.curve(this,index,draft.timeline.clips.get(index));});
            button(tools,"Freeze",false,()->{if(controls.commit())MotionTools.freeze(this);});
        }
        int from=page.getChildCount();
        label(page,"Pause to drag or pinch the main image. Center resets zoom.",13,38);
        button(page,"Center main image",false,()->{if(controls.commit())positionClip(draft.timeline.clips.get(index),0,0,1);});
        if(!c.photo())button(page,"Main track filter · "+Tone.names[draft.originalFilter],false,()->{if(controls.commit())filterMenu(-2);});
        button(page,"Replace source file",false,()->{if(controls.commit()){relink=index;pick(RELINK);}});
        if(studio!=null&&studio.alternate){
            TextView toggle=button(page,"More clip tools",false,()->{});
            page.removeView(toggle);page.addView(toggle,from);
            for(int k=from+1;k<page.getChildCount();k++)page.getChildAt(k).setVisibility(View.GONE);
            toggle.setOnClickListener(v->{
                boolean show=page.getChildAt(from+1).getVisibility()!=View.VISIBLE;
                for(int k=from+1;k<page.getChildCount();k++)page.getChildAt(k).setVisibility(show?View.VISIBLE:View.GONE);
                toggle.setText(show?"Fewer clip tools":"More clip tools");
            });
        }
        box.show();
    }
    void positionClip(Timeline.Clip clip,float x,float y){positionClip(clip,x,y,clip.look.zoom);}
    void positionClip(Timeline.Clip clip,float x,float y,float zoom){
        Timeline t=draft.timeline;
        int i=t.index(strip.getProgress());
        if(t.clips.get(i)!=clip)return;
        ArrayList<Timeline.Clip> clips=new ArrayList<>(t.clips);
        clips.set(i,clip.positioned(x,y).styled(clip.look.zoom(zoom)));
        strip.timeline=draft.timeline=history.current=new Timeline(clips);
        update();
    }
    void listen(SeekBar bar,Change callback){
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int p,boolean user){if(user)callback.apply(p);}
        });
    }
    void replace(int i,Timeline.Clip c){
        Timeline t=draft.timeline;
        ArrayList<Timeline.Clip> clips=new ArrayList<>(t.clips);clips.set(i,c);
        Timeline.Clip old=t.clips.get(i);
        int point=Math.max(0,strip.getProgress()-t.offsets[i]);
        if(old.speed!=c.speed)point=c.local(old.source(point)-old.from);
        point=Math.min(c.length-1,point);
        change(new Timeline(clips),t.offsets[i]+point);
    }
    void frameMenu(){
        pause();
        new CanvasOptions(this).show();
    }
    Voice voice;
    Wave detector;
    MediaShelf shelf;
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==Voice.REQUEST){
            if(voice!=null&&voice.target==draft&&results.length>0&&results[0]==0)voice.start();
            else toast("Microphone access is needed for voice recording.");
            return;
        }
        if(code==MediaShelf.ACCESS && shelf!=null)shelf.load();
    }
    void extractCurrent(){
        pause();
        Timeline t=draft.timeline;
        int i=t.index(strip.getProgress());
        Timeline.Clip clip=t.clips.get(i);
        if(clip.photo() || clip.speed!=1){toast("Choose a normal-speed video clip.");return;}
        if(draft.sounds.size()>=4){toast("Remove a track first. Four tracks are in use.");return;}
        Draft target=draft;
        io.execute(()->{
            try(android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever()){
                r.setDataSource(this,Uri.parse(clip.uri));
                if(!"yes".equals(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)))throw new IllegalArgumentException();
                int ms=Integer.parseInt(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
                main.post(()->{
                    if(isDestroyed() || draft!=target || draft.timeline!=t || draft.sounds.size()>=4)return;
                    Sound s=new Sound(clip.uri,t.offsets[i],clip.from,clip.length);
                    s.extracted=!clip.mute;s.sourceMs=ms;s.in=clip.fadeIn;s.out=clip.fadeOut;s.filter=draft.originalFilter;s.volume=originalVolume;
                    draft.sounds.add(s);
                    ArrayList<Timeline.Clip> list=new ArrayList<>(t.clips);
                    list.set(i,clip.with(1,clip.rotation,true,clip.fill,clip.fadeIn,clip.fadeOut));
                    change(new Timeline(list),strip.getProgress());toast("Audio extracted. Original clip muted.");
                });
            }catch(Exception ex){main.post(()->toast("No readable audio in this clip."));}
        });
    }
    void soundImport(Uri uri){
        Draft target=draft;
        int at=strip.getProgress();
        io.execute(()->{
            try(android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever()){
                r.setDataSource(this,uri);
                if(!"yes".equals(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)))
                    throw new IllegalArgumentException();
                int ms=Integer.parseInt(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
                main.post(()->{
                    if(target!=draft || isDestroyed())return;
                    if(ms<=0 || draft.sounds.size()>=4)return;
                    Sound added=new Sound(uri.toString(),at,0,Math.min(ms,Integer.MAX_VALUE-1-at));
                    added.sourceMs=ms;draft.sounds.add(added);update();
                    toast("Audio added at "+time(at));
                });
            }catch(Exception err){main.post(()->toast("No readable audio track found."));}
        });
    }
    void filterMenu(int index){
        LinearLayout page=column();Dialog d=panel(index==-2?"Main track audio filter":"Audio filter",page);
        int current=index==-2?draft.originalFilter:index==-1?draft.musicFilter:draft.sounds.get(index).filter;
        for(int i=0;i<Tone.names.length;i++){
            int choice=i;
            button(page,Tone.names[i],current==i,()->{
                d.dismiss();
                if(current==choice)return;
                if(index>=0){
                    Sound s=draft.sounds.get(index);s.release();s.filter=choice;update();return;
                }
                if(index==-1)draft.musicFilter=choice;else draft.originalFilter=choice;
                persist();
                Draft project=draft;closePlayers();open(project,journal);
            });
        }
        d.show();
    }
    void restoreOriginal(int index){
        Timeline t=draft.timeline;
        Timeline.Clip c=t.clips.get(index);
        if(originalVolume==0)originalVolume=100;
        if(c.mute){
            ArrayList<Timeline.Clip> clips=new ArrayList<>(t.clips);
            clips.set(index,c.with(c.speed,c.rotation,false,c.fill,c.fadeIn,c.fadeOut));
            change(new Timeline(clips),strip.getProgress());
        }
        else update();
    }
    void removeTrack(Sound s){
        draft.sounds.remove(s);s.release();
        if(!s.extracted || originalVolume==0)return;
        Timeline t=draft.timeline;
        ArrayList<Timeline.Clip> clips=new ArrayList<>(t.clips);
        boolean restored=false;
        for(int i=0;i<clips.size();i++){
            Timeline.Clip c=clips.get(i);
            if(!c.mute || !matchesExtraction(s,c,t.offsets[i]))continue;
            boolean retained=false;
            for(Sound other:draft.sounds){
                if(other.extracted && matchesExtraction(other,c,t.offsets[i])){retained=true;break;}
            }
            if(retained)continue;
            clips.set(i,c.with(c.speed,c.rotation,false,c.fill,c.fadeIn,c.fadeOut));
            restored=true;
        }
        if(restored){
            change(new Timeline(clips),strip.getProgress());
            toast("Original clip audio restored.");
        }
    }
    // Both the source position and the project interval must match after splitting.
    static boolean matchesExtraction(Sound s,Timeline.Clip c,int start){
        return c.speed==1 && c.uri.equals(s.uri) && s.offset-c.from==s.at-start
            && s.at<(long)start+c.length && start<(long)s.at+s.ms;
    }
    void soundPanel(int i){
        pause();
        Sound s=draft.sounds.get(i);int at=strip.getProgress(),cut=at-s.at;
        if(!s.muted)s.prepare(this,0);
        LinearLayout page=column();Dialog d=panel("Audio "+(i+1),page);
        label(page,time(s.at)+"    —    "+time(s.at+s.ms),15,36);
        button(page,s.muted?"Unmute track":"Mute track",s.muted,()->{s.muted=!s.muted;d.dismiss();});
        button(page,"Filter   ·   "+Tone.names[s.filter],false,()->{d.dismiss();filterMenu(i);});
        label(page,"Drag the middle to move. Drag either edge to trim or extend.",13,42);
        slider(page,"Volume",s.volume,0,v->s.volume=v);
        if(cut>0 && cut<s.ms){
            LinearLayout pair=row(page);
            button(pair,"Trim start",false,()->{s.offset+=cut;s.at=at;s.ms-=cut;d.dismiss();});
            button(pair,"Trim end",false,()->{s.ms=cut;d.dismiss();});
            if(draft.sounds.size()<4)button(page,"Split at playhead",true,()->{
                Sound right=new Sound(s.uri,at,s.offset+cut,s.ms-cut);
                right.extracted=s.extracted;right.knownLength=s.knownLength;right.sourceMs=s.sourceMs;right.filter=s.filter;right.muted=s.muted;right.volume=s.volume;right.out=s.out;s.ms=cut;s.out=0;right.fitFades();
                draft.sounds.add(i+1,right);d.dismiss();
            });
        }else label(page,"Scrub inside this track to split or trim it.",13,36);
        int playable=s.available(duration);
        if(playable>0){
            label(page,"Drag inside each fade control to set its length.",13,34);
            LinearLayout fades=row(page);
            FadeControl[] controls=new FadeControl[2];
            for(int k=0;k<2;k++){
                int index=k;
                controls[k]=new FadeControl(this,fades,k==0,playable,k==0?s.in:s.out,ms->{
                    if(index==0)s.in=ms;else s.out=ms;
                    if(s.in+s.out>playable)controls[1-index].setProgress((playable-ms)/50);
                    strip.invalidate();
                });
            }
            CheckBox isolated=QuickEdits.check(this,page,"Hear this track alone",true);
            LinearLayout preview=row(page);
            for(boolean intro:new boolean[]{true,false})button(preview,intro?"▶  Hear in":"▶  Hear out",false,()->{
                if(s.muted || s.volume==0){toast("Unmute the track and raise the volume first.");return;}
                int end=s.at+playable;
                int from=intro?s.at:Math.max(s.at,end-s.out-1000);
                int until=intro?Math.min(end,s.at+s.in+1000):end;
                d.dismiss();solo=isolated.isChecked()?s:null;seek(from);
                auditionEnd=until;auditionReturn=at;toggle();
            });
            LinearLayout presets=row(page);
            button(presets,"Reset fades",false,()->{controls[0].setProgress(0);controls[1].setProgress(0);s.in=s.out=0;strip.invalidate();});
            button(presets,"Match fades",false,()->{
                int both=Math.min(playable/100,Math.max(controls[0].getProgress(),controls[1].getProgress()));
                controls[0].setProgress(both);controls[1].setProgress(both);
            });
        }
        if(playable>0){
            LinearLayout ends=row(page);
            button(ends,"Go to start",false,()->{seek(s.at);d.dismiss();});
            button(ends,"Go to end",false,()->{seek(s.at+playable-1);d.dismiss();});
        }
        if(draft.sounds.size()<4)button(page,"Duplicate at playhead",false,()->{

            try{
                Sound copy=new Sound(s.json());copy.extracted=false;copy.at=at;copy.ms=Math.min(copy.ms,Integer.MAX_VALUE-1-at);
                copy.fitFades();draft.sounds.add(copy);d.dismiss();
            }catch(org.json.JSONException ex){toast("Could not duplicate audio.");}
        });
        button(page,"Move start to playhead",false,()->{s.at=Math.min(at,Integer.MAX_VALUE-1-s.ms);d.dismiss();});
        button(page,"Remove track",false,()->{removeTrack(s);d.dismiss();});
        d.setOnDismissListener(dialog->{s.fitFades();if(auditionEnd<0)s.release();if(stage!=null)update();});d.show();
    }
    void textMenu(){
        pause();
        if(stage.layers[1]==null){editLayer(1);return;}
        LinearLayout page=column();Dialog d=panel("Text clips · "+Layer.TEXT_SLOTS.length+" max",page);
        int free=-1;
        for(int i:Layer.TEXT_SLOTS){
            if(stage.layers[i]==null){if(free<0)free=i;continue;}
            button(page,draft.content(i),false,()->{d.dismiss();editLayer(i);});
        }
        int slot=free;
        if(slot>=0)button(page,"＋   Title at playhead",true,()->{d.dismiss();editLayer(slot);});
        d.show();
    }

    void manage(Draft d){
        LinearLayout page=column();Dialog box=panel(d.name,page);
        button(page,"Folder and favorite",false,()->{box.dismiss();Workspace.organize(this,d);});
        button(page,"Duplicate project",true,()->{box.dismiss();duplicate(d);});
        button(page,"Export .dah project",false,()->{box.dismiss();exportDah(d);});
        historyButtons(page,box,d);
        if(drafts().dirty(d.id))button(page,"Save failed · retry",true,()->{
            box.dismiss();drafts().save(d.id,drafts().getString(d.id,""),true,ok->{if(library!=null)library.refreshProjects();});
        });
        button(page,"Rename or delete",false,()->{box.dismiss();rename(d);});box.show();
    }
    void audit(Draft target){
        for(Sound s:target.sounds)if(!s.knownLength){
            io.execute(()->{
                try(android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever()){
                    r.setDataSource(this,Uri.parse(s.uri));
                    int ms=Integer.parseInt(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
                    main.post(()->{if(draft==target && ms>0){s.sourceMs=Math.max(ms,s.offset+s.ms);s.knownLength=true;}});
                }catch(Exception ignored){}
            });
        }
        Set<String> uris=new LinkedHashSet<>();
        for(Timeline.Clip c:target.timeline.clips)uris.add(c.uri);
        missing.clear();
        io.execute(()->{
            Set<String> lost=new HashSet<>();
            for(String uri:uris){
                if(isDestroyed())return;
                try(android.content.res.AssetFileDescriptor f=getContentResolver().openAssetFileDescriptor(Uri.parse(uri),"r")){
                    if(f==null)lost.add(uri);
                }catch(Exception ignored){lost.add(uri);}
            }
            main.post(()->{
                if(draft!=target || stage==null || isDestroyed())return;
                missing.clear();missing.addAll(lost);
                if(!missing.isEmpty()){
                    strip.invalidate();toast("Missing footage. Open Edit and select Replace missing clip.");
                }
            });
        });
    }
    void missingButtons(LinearLayout page,Dialog d){
        Set<String> listed=new HashSet<>();
        if(!missing.isEmpty())label(page,"Replacing a missing source reconnects all its main-track cuts.",14,42);
        for(int k=0;k<draft.timeline.clips.size();k++){
            int index=k;
            if(!listed.add(draft.timeline.clips.get(k).uri))continue;
            if(missing.contains(draft.timeline.clips.get(k).uri))
                button(page,"Replace missing clip "+(k+1),true,()->{relink=index;d.dismiss();pick(RELINK);});
        }
    }
    void rename(Draft d){
        LinearLayout page=column();Dialog box=panel("Manage project",page);
        EditText name=new EditText(this);name.setSingleLine();
        name.setText(d.name);name.setTextColor(palette.text);name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(48)});
        page.addView(name,-1,dp(58));
        button(page,"Save name",true,()->{
            String value=name.getText().toString().trim();
            if(value.isEmpty())return;
            d.name=value;
            try{drafts().save(d.id,d.encode(),true,ok->reportSave(d.id,ok));library.refreshProjects();box.dismiss();}
            catch(Exception ex){toast("Could not rename.");}
        });
        button(page,"Delete draft",false,()->{
            box.dismiss();
            LinearLayout confirm=column();Dialog check=panel("Delete this draft?",confirm);
            label(confirm,"Only the draft and its recovery copies will be deleted. Your media and exports stay on this device.",15,70);
            button(confirm,"Delete this draft",false,()->{

                prefs().edit().remove("star:"+d.id).remove("folder:"+d.id).apply();
                drafts().delete(d.id,ok->{if(!ok&&!isDestroyed()){toast("Deletion failed.");if(library!=null)library.refreshProjects();}});library.refreshProjects();check.dismiss();
            });
            check.show();
        });
        box.show();
    }
    boolean resizing;
    boolean historyRestore;
    void persist(){
        if(draft==null || stage==null || restoring || isDestroyed())return;
        draft.updated=System.currentTimeMillis();
        draft.cursor=strip.getProgress();
        draft.music=musicVolume;draft.original=originalVolume;
        draft.audio=song==null?"":song.toString();
        draft.title=title;
        try{
            for(int i=0;i<stage.layers.length;i++){
                Layer l=stage.layers[i];
                if(loading.contains(i) || (l==null && Layer.picture(i) && !draft.content(i).isEmpty()))continue;
                if(l!=null&&l.row==0)l.row=Rows.allocate(draft,stage.layers);
                draft.layers[i]=l==null?null:l.data();
            }
            if(draft.span(null)!=duration&&player!=null&&!seeking&&!resizing){
                resizing=true;try{rebuild(draft.cursor);}finally{resizing=false;}return;
            }
            String encoded=draft.encode();
            boolean changed=journal.record(encoded)||historyRestore;
            if(changed&&journal.past.isEmpty()&&drafts().getString(draft.id,null)!=null){
                changed=!ProjectStore.sameEdit(encoded,drafts().getString(draft.id,""));
            }
            historyState();
            String id=draft.id;
            if(saveState!=null&&!drafts().dirty(id))saveState.setText("Saving…");
            drafts().save(id,encoded,changed,ok->reportSave(id,ok));
        }catch(Exception e){drafts().encodingFailed(draft.id);reportSave(draft.id,false);toast("Draft could not be saved.");}
    }
    void pick(int type){
        pause();
        boolean mixed=type==VIDEO || type==ADD || type==RELINK;
        String mime=mixed?"*/*":(type==IMAGE || type==24 || type==26)?"image/*":(type==MUSIC || type==EXTRA_AUDIO)?"audio/*":"video/*";
        boolean multiple=type==VIDEO || type==ADD;
        shelf=new MediaShelf(this,type,mime,multiple);shelf.show();
    }
    void files(int type,String mime,boolean multiple){
        boolean mixed=mime.equals("*/*");
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(mime).putExtra(Intent.EXTRA_MIME_TYPES,mixed?new String[]{"video/*","image/*"}:new String[]{mime}).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,multiple)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),type);
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==Captions.PICK){if(result==RESULT_OK&&data!=null)Captions.read(this,data.getData());return;}
        if(code==390||code==391){
            KeyPanel target=petalTarget;petalTarget=null;
            if(target!=null&&target.dialog.isShowing()&&result==RESULT_OK&&data!=null&&data.getData()!=null)
                target.document(code,data.getData());
            return;
        }
        if(code==Dah.OPEN || code==Dah.SAVE){if(result==RESULT_OK && data!=null)transferDah(code==Dah.SAVE,data.getData());return;}
        if(code==FontLibrary.PICK){
            fonts.result(result==RESULT_OK && data!=null?data.getData():null);return;
        }
        if(result!=RESULT_OK || data==null)return;
        importMedia(code,data);
    }
    void importMedia(int code,Intent data){
        ArrayList<Uri> uris=new ArrayList<>();
        ClipData clips=data.getClipData();
        if(clips!=null){
            for(int i=0;i<clips.getItemCount();i++)uris.add(clips.getItemAt(i).getUri());
        }else if(data.getData()!=null)uris.add(data.getData());
        uris.removeAll(Collections.singleton(null));
        if(uris.isEmpty()){toast("No readable media selected.");return;}
        for(Uri uri:uris){
            if("media".equals(uri.getAuthority())&&uri.getPath()!=null&&!uri.getPath().startsWith("/picker"))continue;
            try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
            catch(Exception e){toast("This file may need to be selected again after restart.");}
        }
        if(code!=VIDEO && player==null)return;
        Uri uri=uris.get(0);
        if(code==EXTRACT || code==EXTRA_AUDIO){soundImport(uri);return;}
        if(code==IMAGE || code==24 || code==26){loadImage(uri,false,code==IMAGE?0:code-20);return;}
        if(code==MUSIC){loadMusic(uri);return;}
        LinearLayout reading=column();
        Dialog wait=panel("Reading footage…",reading,false);
        progressBar(reading);
        wait.show();
        Draft candidate=new Draft();
        Stage importStage=stage;
        io.execute(()->{
            try{
                List<Timeline.Clip> batch=Draft.probe(this,uris,candidate);
                candidate.timeline=new Timeline(batch);
                main.post(()->{
                    if(isDestroyed())return;
                    wait.dismiss();
                    if(code==VIDEO){
                        candidate.name="Edit "+new java.text.SimpleDateFormat("MMM d · HH:mm",Locale.getDefault()).format(new Date());
                        open(candidate);
                    }else if(code==RELINK){
                        if(relink<0 || relink>=draft.timeline.clips.size())return;
                        Timeline.Clip old=draft.timeline.clips.get(relink),fresh=batch.get(0);
                        if(missing.contains(old.uri)){
                            try{
                                Timeline fixed=QuickEdits.repair(draft.timeline,old.uri,fresh);
                                change(fixed,strip.getProgress());audit(draft);
                            }catch(IllegalArgumentException ex){toast(ex.getMessage());}
                            return;
                        }
                        if(fresh.photo()==old.photo() && (fresh.photo() || fresh.to>=old.to))
                            fresh=new Timeline.Clip(fresh.uri,old.from,old.to,fresh.mime,old.speed,old.rotation,old.mute,old.fill,old.fadeIn,old.fadeOut,old.shiftX,old.shiftY,old.followPitch,old.look);
                        replace(relink,fresh);audit(draft);
                    }else if(code==PIP||code==UPPER){
                        if(stage!=importStage||stage==null||draft==null)return;
                        if(code==PIP)draft.pip=uri.toString();else draft.pip2=uri.toString();
                        Layer overlay=new Layer(candidate.width,candidate.height);
                        int slot=code==PIP?2:Layer.SECOND;
                        if(stage.layers[slot]!=null){
                            overlay.restore(draft.layers[slot]);overlay.place(stage.layers[slot].start,candidate.timeline.total);
                            Layer prior=stage.layers[slot];stage.layers[slot]=null;
                            if(!Rows.fits(stage.layers,overlay,overlay.row))overlay.row=0;
                            stage.layers[slot]=prior;
                        }else overlay.place(strip.getProgress(),candidate.timeline.total);
                        setupPip(overlay,code==PIP?2:Layer.SECOND);
                        update();
                    }else{
                        try{change(draft.timeline.append(batch),draft.timeline.total);}
                        catch(IllegalArgumentException e){toast(e.getMessage());}
                    }
                });
            }catch(Exception e){
                main.post(()->{if(!isDestroyed()){wait.dismiss();toast("Could not read the selected footage. Try a local MP4.");}});
            }
        });
    }

    void change(Timeline next,int cursor){
        strip.stopGlide();
        Rows.follow(this,next);history.current=next;
        rebuild(cursor);
    }
    void rebuild(int cursor){
        pause();
        Timeline t=draft.timeline=history.current;
        duration=restoring?draft.span(null):draft.span(stage.layers);
        int pos=Math.max(0,Math.min(duration-1,cursor));
        int index=pos>=t.total?t.clips.size():t.index(pos);
        boolean effects=hasBlur(t);
        if(effects!=(blurFeed!=null)){
            player.release();
            mainPlayer(draft,Diagnostics.now(),effects);
        }
        if(blurFeed!=null)blurFeed.clip=index<t.clips.size()?t.clips.get(index):null;
        ArrayList<MediaSource> playlist=new ArrayList<>();
        DefaultMediaSourceFactory factory=new DefaultMediaSourceFactory(this);
        for(Timeline.Clip clip:t.clips)playlist.add(clip.photo()||clip.fast()?
            new SilenceMediaSource.Factory().setDurationUs(clip.length*1000L).createMediaSource():
            factory.createMediaSource(Render.item(clip)));
        if(duration>t.total)playlist.add(new SilenceMediaSource.Factory().setDurationUs((duration-t.total)*1000L).createMediaSource());
        player.setMediaSources(playlist,index,pos>=t.total?pos-t.total:t.clips.get(index).fast()?pos-t.offsets[index]:t.clips.get(index).source(pos-t.offsets[index])-t.clips.get(index).from);
        player.prepare();
        strip.timeline=t;
        strip.setMax(duration);
        strip.setProgress(pos);
        strip.invalidate();
        if(song!=null && (strip.wave==null || strip.wave.length<Math.min(duration,music.getDuration())))waveform();
        seekOverlays(pos);
        showTime(pos);update();
    }
    void step(boolean forward){
        if(imagePending)return;
        try{
            Journal session=journal;
            Draft next=session.step(draft.id,forward);
            if(next==null)return;
            float zoom=strip.unit;
            closePlayers();historyRestore=true;
            try{open(next,session);}finally{historyRestore=false;}
            strip.unit=zoom;strip.invalidate();
        }catch(Exception ex){toast("Could not restore edit.");}
    }
    void edit(String action){
        pause();
        int p=strip.getProgress();
        Timeline t=draft.timeline;
        if(p>=t.total&&duration>t.total){toast("Select a main clip first.");return;}
        int i=t.index(p);
        try{
            switch(action){
                case "Split":change(t.split(p),p);break;
                case "Set in":change(t.trim(p,true),t.offsets[i]);break;
                case "Set out":change(t.trim(p,false),p-1);break;
                case "Delete":change(t.delete(i),t.offsets[i]);break;
                case "Duplicate":change(t.duplicate(i),t.offsets[i+1]);break;
                case "Earlier":
                    if(i>0)change(t.move(i,i-1),t.offsets[i-1]);break;
                case "Later":
                    if(i+1<t.clips.size()) change(t.move(i,i+1),t.offsets[i]+t.clips.get(i+1).length);
                    break;
            }
        }catch(IllegalArgumentException e){toast(e.getMessage());}
    }
    void clipsPanel(){
        pause();
        Timeline t=draft.timeline;
        LinearLayout content=column();
        Dialog d=panel("Clips  ·  "+time(duration),content);
        missingButtons(content,d);
        int selected=t.index(strip.getProgress());
        Timeline.Clip active=t.clips.get(selected);
        button(content,"Clip controls   ·   "+active.speed+"×"+(active.mute?"   ·   Muted":""),true,()->{d.dismiss();settingsForClip(selected,active);});
        if(t.clips.size()>1){
            LinearLayout tools=row(content);
            button(tools,"Select clips",false,()->{d.dismiss();QuickEdits.show(this,false);});
            button(tools,"Copy style",false,()->{d.dismiss();QuickEdits.show(this,true);});
        }
        if(active.photo()){
            label(content,"Photo duration  ·  "+time(active.length),15,36);
            LinearLayout lengths=row(content);
            for(int seconds:new int[]{1,3,5,10})button(lengths,seconds+"s",active.length==seconds*1000,()->{
                ArrayList<Timeline.Clip> clips=new ArrayList<>(t.clips);
                clips.set(selected,new Timeline.Clip(active.uri,0,seconds*1000,active.mime,1,active.rotation,active.mute,active.fill,active.fadeIn,active.fadeOut,active.shiftX,active.shiftY,false,active.look));
                change(new Timeline(clips),t.offsets[selected]);d.dismiss();
            });
        }
        for(String[] pair:new String[][]{{"Earlier","Later"},{"Set in","Set out"},{"Duplicate","Delete"}}){
            LinearLayout r=row(content);
            for(String action:pair){
                TextView v=button(r,action,false,()->{d.dismiss();edit(action);});
                if((action.equals("Earlier") && selected==0) || (action.equals("Later") && selected==t.clips.size()-1)
                    || (action.equals("Delete") && t.clips.size()==1)){v.setEnabled(false);v.setAlpha(.35f);}
            }
        }
        label(content,"Set in/out trims the active clip at the playhead. Tap a clip below to jump to it.",13,44);
        for(int i=0;i<t.clips.size();i++){
            int k=i;
            Timeline.Clip c=t.clips.get(i);
            button(content,(c.photo()?"Photo ":"Clip ")+(i+1)+"      "+time(c.length),i==selected,()->{seek(t.offsets[k]);d.dismiss();});
        }
        d.show();
    }
    void editorGuide(){
        pause();
        LinearLayout page=column();Dialog box=panel("Editor",page);
        if(studio!=null)button(page,"Find a tool",true,()->{box.dismiss();EditorTools.search(studio);});
        label(page,"Drag to scrub. Pinch the timeline to zoom. Hold a clip and drag to reorder. Tap a layer, drag an edge to trim or the middle to move. Tap again for tools. Pinch and twist on the preview to resize and rotate. Hold the bookmark to add a marker.",15,142);
        button(page,"Audio and beats",false,()->{box.dismiss();audioPanel();});
        label(page,"Ducking lowers music while voice or sound clips play. Add loop music to unlock beat sensitivity. Higher values detect quieter hits.",14,88);
        label(page,"Easing controls how quickly a layer moves between keyframes. Chroma key removes a chosen background color from a layer.",14,88);
        button(page,"Settings",false,()->{box.dismiss();settings();});box.show();
    }
    static double estimatedMegabytes(Draft d){
        double scale=d.resolution>0?Math.min(1,d.resolution/(double)Math.min(d.width,d.height)):1;
        double rate=d.bitrate;
        if(rate==0){
            double pixels=(double)d.width*d.height*scale*scale;
            rate=Math.max(2,pixels*(d.fps>0?d.fps:30)/8000000);
        }
        return (rate+.16)*d.span(null)/8000;
    }
    void chooseQuality(){
        pause();
        LinearLayout page=column();Dialog box=panel("Export settings",page);
        TextView estimate=label(page,"",15,40);
        Runnable refresh=()->estimate.setText(String.format(Locale.US,"About %.1f MB   ·   MP4",estimatedMegabytes(draft)));
        refresh.run();
        for(int mode=0;mode<3;mode++){
            int k=mode;
            label(page,new String[]{"Resolution","Maximum frames per second","Video bitrate · Mbps"}[mode],14,38);
            int[] values=mode==0?new int[]{0,2160,1440,1080,720,480}:mode==1?new int[]{0,24,30,60}:new int[]{0,3,6,10,16,25,40,60};
            LinearLayout line=null;
            ArrayList<TextView> keys=new ArrayList<>();
            for(int v:values){
                if(mode==0 && v>0 && v>=Math.min(draft.width,draft.height))continue;
                if(keys.size()%3==0)line=row(page);
                int selected=k==0?draft.resolution:k==1?draft.fps:draft.bitrate;
                TextView key=button(line,v==0?(k==0?"Original":"Auto"):v+(k==0?"p":""),false,()->{});
                keys.add(key);key.setAlpha(v==selected?1:.52f);
                key.setOnClickListener(x->{
                    for(TextView item:keys)item.setAlpha(item==x?1:.52f);
                    if(k==0)draft.resolution=v;else if(k==1)draft.fps=v;else draft.bitrate=v;
                    refresh.run();studio.qualityLabel();
                });
            }
        }
        label(page,"Frame limits drop excess frames. Size depends on codec and footage.",13,40);
        box.setOnDismissListener(v->persist());box.show();
    }
    void toggleMarker(){
        int ms=strip.getProgress();
        if(!draft.markers.add(ms))draft.markers.remove(ms);
        strip.invalidate();persist();
    }
    void markersPanel(){
        pause();
        LinearLayout content=column();
        Dialog d=panel("Timeline markers",content);
        int at=strip.getProgress();
        button(content,(draft.markers.contains(at)?"Remove at ":"Add at ")+time(at),true,()->{toggleMarker();d.dismiss();});
        for(int ms:draft.markers){
            LinearLayout pair=row(content);
            TextView jump=button(pair,time(ms),false,()->{seek(ms);d.dismiss();});
            jump.setEnabled(ms<=duration);
            button(pair,"Remove",false,()->{draft.markers.remove(ms);strip.invalidate();persist();d.dismiss();});
        }
        label(content,"Hold the bookmark during playback to mark a beat.",13,42);
        d.show();
    }
    void stickers(){
        LinearLayout content=column();
        Dialog d=panel("Stickers",content);
        LinearLayout line=null;
        for(int i=0;i<Stickers.names.length;i++){
            if(i%3==0)line=row(content);
            String name=Stickers.names[i];
            ImageView option=new ImageView(this);
            option.setContentDescription(name);
            option.setImageBitmap(Stickers.make(name,144).image);
            option.setPadding(dp(12),dp(12),dp(12),dp(12));
            option.setOnClickListener(v->{setSticker(name);d.dismiss();});
            line.addView(option,new LinearLayout.LayoutParams(0,dp(84),1));
        }
        d.show();
    }
    void setSticker(String name){
        Layer old=stage.layers[3],layer=Stickers.make(name,768);
        if(old!=null){
            layer.uid=old.uid;layer.row=old.row;layer.keys=old.keys;layer.size=old.size;layer.alpha=old.alpha;layer.x=old.x;layer.y=old.y;
            layer.start=old.start;layer.end=old.end;
        }
        draft.sticker=name;stage.layers[3]=layer;update();
    }
    void layersPanel(){
        pause();
        LinearLayout content=column();
        Dialog d=panel("Assets",content);
        LinearLayout sources=row(content);
        button(sources,"Add clip",false,()->{d.dismiss();pick(ADD);});
        button(sources,"Audio",false,()->{d.dismiss();audioPanel();});
        LinearLayout line=row(content);
        button(line,"Text",false,()->{d.dismiss();textMenu();});
        button(line,"Sticker",false,()->{d.dismiss();editLayer(3);});
        int free=-1;
        for(int k:new int[]{0,4,6})if(stage.layers[k]==null&&draft.content(k).isEmpty()){free=k;break;}
        int slot=free;
        line=row(content);
        if(slot>=0)button(line,"＋   Add image",true,()->{d.dismiss();editLayer(slot);});
        button(line,stage.layers[2]==null?"＋   Video overlay":"Video overlay",false,()->{d.dismiss();editLayer(2);});
        if(stage.layers[2]!=null||stage.layers[Layer.SECOND]!=null)
            button(content,stage.layers[Layer.SECOND]==null?"＋   Video overlay 2":"Video overlay 2",false,()->{d.dismiss();editLayer(Layer.SECOND);});
        StackTools.menu(this,content,d);
        label(content,"Layer tools",16,36);
        label(content,"Blend and parent artwork below. Chroma key works on images and video overlays. New video overlays play once, muted.",14,78);
        for(int k=0;k<StackTools.ADJ;k++){
            int id=k;
            if(k==2)continue;
            Layer l=stage.layers[k];
            if(l==null){
                if(Layer.picture(k)&&!draft.content(k).isEmpty())button(content,"Replace unavailable image",false,()->{d.dismiss();editLayer(id);});
                continue;
            }
            LinearLayout actions=row(content);
            button(actions,StackTools.name(k)+(l.locked?" · Locked":""),false,()->{d.dismiss();editLayer(id);});
            if(!l.locked)button(actions,Layer.picture(k)?"Blend · Parent · Key":"Blend · Parent",false,()->{d.dismiss();StackTools.advanced(this,id);});
        }
        d.show();
    }
    static boolean startsOnVideo(Draft d){
        if(d.cursor>=d.timeline.total && d.span(null)>d.timeline.total)return false;
        Timeline.Clip c=d.timeline.clips.get(d.timeline.index(d.cursor));
        return !c.photo() && !c.fast();
    }
    int previewCap;
    VideoBlur.Feed blurFeed;
    static boolean hasBlur(Timeline t){
        for(Timeline.Clip c:t.clips)if(!c.photo()&&!c.fast()&&c.look.blur.enabled())return true;
        return false;
    }
    void mainPlayer(Draft d,long opened,boolean effects){
        player=Tone.player(this,draft.originalFilter);
        blurFeed=effects?new VideoBlur.Feed(null):null;
        java.util.List<androidx.media3.common.Effect> chain=new java.util.ArrayList<>();
        if(previewCap>0)chain.add(new Workspace.Limit(previewCap));
        if(effects)chain.add(blurFeed);
        if(!chain.isEmpty())player.setVideoEffects(chain);
        player.setVolume(originalVolume/100f);
        player.setVideoTextureView(stage.texture);
        ExoPlayer openedPlayer=player;
        Timeline openingTimeline=d.timeline;
        boolean measureVideo=startsOnVideo(d);
        player.addListener(new Player.Listener(){
            boolean measured;
            @Override public void onRenderedFirstFrame(){
                if(player==openedPlayer && scrubQueue.busy){
                    Diagnostics.end("Scrub request to decoded frame",scrubStarted);advanceScrub.run();
                }
                if(!measured){
                    measured=true;
                    if(measureVideo && player==openedPlayer && draft==d && d.timeline==openingTimeline)
                        Diagnostics.end("Editor open to first video frame",opened);
                }}
            @Override public void onVideoSizeChanged(VideoSize s){
                if(player==openedPlayer && s.width>0 && s.height>0 && s.pixelWidthHeightRatio>0 && stage!=null){stage.videoAspect=s.width*s.pixelWidthHeightRatio/s.height;stage.requestLayout();}
            }
            @Override public void onPlaybackStateChanged(int state){
                if(state==Player.STATE_ENDED && player==openedPlayer && !scrubQueue.active){if(auditionEnd>=0)endAudition();else{pause();seek(0);}}
            }
            @Override public void onIsPlayingChanged(boolean playing){if(player==openedPlayer)sync(true,position());}
            @Override public void onMediaItemTransition(MediaItem item,int reason){
                if(player==openedPlayer && draft!=null && player.isPlaying())showTime(position());
            }
            @Override public void onPlayerError(PlaybackException e){
                if(player!=openedPlayer)return;
                pause();toast("A clip cannot play. Check the original file or remove it in Edit.");
            }
        });
    }
    void open(Draft d){open(d,new Journal());}
    void open(Draft d,Journal session){
        leaving=null;
        long opened=Diagnostics.now();
        try{Rows.migrate(d);}catch(org.json.JSONException bad){toast("Cannot restore rows");return;}
        journal=session;
        if(d.sourceWidth==0){d.sourceWidth=d.width;d.sourceHeight=d.height;}
        if(!autoOpening)prefs().edit().putString("active",d.id).apply();
        library=null;
        draft=d;navigation();
        audit(d);
        history=new Timeline.History(d.timeline);
        restoring=true;
        title=d.title;
        originalVolume=d.original; musicVolume=d.music;
        duration=d.timeline.total;
        seeking=false;
        root.removeAllViews();
        applyInsets();
        previewCap=Workspace.cap(this);
        stage=new Stage(this);stage.tolerance=prefs().getInt("snapRange",5);
        strip=new Filmstrip(this);
        strip.layers=stage.layers;
        clockTick=-1;studio=new Studio(this);studio.gestures();stage.guides=enabled("Alignment guides");theme();
        root.addView(studio,MATCH_PARENT,MATCH_PARENT);
        UiMotion.enter(this,studio,250,10);
        Diagnostics.draw(studio,"Editor open to draw",opened);
        strip.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){pause();seeking=true;}
            public void onStopTrackingTouch(SeekBar b){seeking=false;seek(b.getProgress());persist();}
            public void onProgressChanged(SeekBar b,int p,boolean fromUser){
                if(fromUser){pause();seek(p);}
            }
        });
        if(d.sourceWidth>0 && d.sourceHeight>0)stage.videoAspect=d.sourceWidth/(float)d.sourceHeight;
        stage.setAspect(d.width/(float)d.height);
        stage.changed=this::persist;
        mainPlayer(d,opened,hasBlur(d.timeline));
        for(int j=StackTools.FIRST;j<=StackTools.ADJ;j++)if(d.layers[j]!=null)StackTools.restore(this,j,d.layers[j]);
        if(!d.sticker.isEmpty()){
            stage.layers[3]=Stickers.make(d.sticker,768);
            stage.layers[3].restore(d.layers[3]);
        }
        for(int i:Layer.TEXT_SLOTS)if(!d.content(i).isEmpty())stage.layers[i]=Layer.styled(d.content(i),d.layers[i],fonts);
        for(int i:new int[]{0,4,6})if(!d.content(i).isEmpty())loadImage(Uri.parse(d.content(i)),true,i);
        if(!d.pip.isEmpty() && d.layers[2]!=null){
            Layer l=new Layer(d.layers[2].optInt("iw",640),d.layers[2].optInt("ih",360));
            l.restore(d.layers[2]);
            setupPip(l);
        }
        if(!d.pip2.isEmpty()&&d.layers[Layer.SECOND]!=null){
            org.json.JSONObject data=d.layers[Layer.SECOND];
            Layer l=new Layer(data.optInt("iw",640),data.optInt("ih",360));
            l.restore(data);setupPip(l,Layer.SECOND);
        }
        if(!d.audio.isEmpty())loadMusic(Uri.parse(d.audio));
        rebuild(d.cursor);
        restoring=false;
        persist();
    }
    void update(){
        showTime(strip.getProgress());
        stage.refresh();
        strip.invalidate();
        persist();
    }
    String time(int ms){
        return String.format(Locale.US,"%02d:%02d.%02d",ms/60000,ms/1000%60,ms/10%100);
    }
    int clockTick=-1,clockDuration;
    boolean sampling;int sampleAt=-1;
    private static void clearStill(ImageView still){
        if(still.getTag()==null)return;
        still.setTag(null);still.setImageDrawable(null);still.setVisibility(View.GONE);
    }
    void updateClock(int p){
        // Show fractional seconds while positioning, without relayout on each playback frame.
        boolean precise=player==null||!player.getPlayWhenReady();
        int tick=precise?p/10:-2-p/1000;
        if(clockTick!=tick || clockDuration!=duration){
            clockTick=tick;clockDuration=duration;
            String elapsed=precise?time(p):String.format(Locale.US,"%02d:%02d",p/60000,p/1000%60);
            String readout=elapsed+String.format(Locale.US," / %02d:%02d",duration/60000,duration/1000%60);
            if(!readout.contentEquals(clock.getText())){
                clock.setText(readout);
                clock.setContentDescription(readout+" • Fine seek");
            }
        }
    }
    void showTime(int p){
        updateClock(p);
        Timeline t=draft.timeline;
        int i=t.index(p);
        boolean tail=duration>t.total&&p>=t.total;
        // Clip tools use the playhead, so their highlight must follow it too.
        if(strip.selectedClip>=0)strip.selectedClip=tail?-1:i;
        if(blurFeed!=null)blurFeed.clip=tail||stage.before?null:t.clips.get(i);
        stage.mainVisible(!tail);
        if(tail){
            stage.clip=null;clearStill(stage.still);
            player.setVolume(0);
            if(player.getPlaybackParameters().speed!=1||player.getPlaybackParameters().pitch!=1)
                player.setPlaybackParameters(androidx.media3.common.PlaybackParameters.DEFAULT);
            strip.start=t.total;strip.end=duration;
            stage.total=duration;stage.time(Math.min(duration-1,p));return;
        }
        Timeline.Clip clip=t.clips.get(i);
        boolean newClip=stage.clip!=clip;
        if(newClip){
            stage.clip=clip;stage.grade(clip.look);stage.requestLayout();
            androidx.media3.common.PlaybackParameters current=player.getPlaybackParameters();
            float rate=clip.fast()?1:clip.speed,pitch=clip.fast()?1:clip.pitch();
            if(current.speed!=rate||current.pitch!=pitch)
                player.setPlaybackParameters(new androidx.media3.common.PlaybackParameters(rate,pitch));
        }
        if(newClip || stage.trial!=null || clip.look.keys.active() || clip.look.entrance!=0)stage.entrance(clip.look,p-t.offsets[i],clip.length);
        float fade=Sound.level(p-t.offsets[i],clip.length,clip.fadeIn,clip.fadeOut);
        float opacity=stage.before?1:fade*stage.pose.alpha;
        stage.texture.setAlpha(opacity);stage.still.setAlpha(opacity);
        float volume=solo!=null || clip.mute || clip.fast()?0:fade*originalVolume/100f;
        if(player.getVolume()!=volume)player.setVolume(volume);
        ImageView still=stage.still;
        if(clip.fast()){
            if(still.getTag()!=clip){still.setTag(clip);still.setImageDrawable(null);sampleAt=-1;}
            still.setVisibility(View.VISIBLE);
            int src=t.sourceTime(p);
            if(!sampling&&sampleAt!=src){
                sampling=true;sampleAt=src;
                io.execute(()->{
                    Bitmap b=null;
                    try{b=MotionTools.frame(this,clip,src,previewCap==0?960:Math.min(960,previewCap));}catch(Exception ignored){}
                    Bitmap frame=b;
                    main.post(()->{
                        if(stage==null||stage.still!=still)return;
                        sampling=false;
                        if(draft==null||stage.clip==null||!stage.clip.fast())return;
                        if(still.getTag()==clip&&frame!=null)still.setImageBitmap(frame);
                        if(!player.getPlayWhenReady()&&(stage.clip!=clip||draft.timeline.sourceTime(strip.getProgress())!=src))
                            showTime(strip.getProgress());
                    });
                });
            }
        }else if(!clip.photo()){if(still.getTag()!=null)clearStill(still);}
        else if(!clip.uri.equals(still.getTag())){
            still.setTag(clip.uri);still.setImageDrawable(null);still.setVisibility(View.VISIBLE);
            io.execute(()->{
                try{
                    Bitmap b=Photos.read(this,Uri.parse(clip.uri),previewCap==0?1920:Math.min(1920,previewCap*16/9));
                    main.post(()->{if(stage!=null&&stage.still==still&&clip.uri.equals(still.getTag()))still.setImageBitmap(b);});
                }catch(Exception ex){main.post(()->{if(stage!=null&&stage.still==still&&clip.uri.equals(still.getTag()))toast("Photo unavailable");});}
            });
        }
        strip.start=t.offsets[i];strip.end=t.offsets[i+1];
        stage.total=duration;stage.time(Math.min(duration-1,p));

    }
    int gridFps(){return draft.fps>0?draft.fps:30;}
    String frameTime(int ms){return time(ms)+"   F"+QuickEdits.frame(ms,gridFps());}
    void fineSeek(){
        pause();
        LinearLayout content=column();
        Dialog d=panel("Fine seek",content);
        TextView position=label(content,frameTime(strip.getProgress()),19,46);
        position.setTypeface(Typeface.MONOSPACE);
        Change jump=value->{
            seek(Math.min(duration,Math.max(0,value)));
            position.setText(frameTime(strip.getProgress()));
        };
        label(content,gridFps()+" fps editing grid"+(draft.fps==0?" (Auto)":"")+"  •  Frame 0 is the start",13,34);
        button(content,"Go to milliseconds",false,()->EditorTools.number(this,"Playhead in milliseconds",strip.getProgress(),0,duration,jump));
        LinearLayout frames=row(content);
        for(int sign:new int[]{-1,1})button(frames,sign<0?"− 1 frame":"+ 1 frame",true,
            ()->jump.apply(QuickEdits.step(strip.getProgress(),gridFps(),sign,duration)));
        for(int step:new int[]{10000,1000,100,10}){
            String unit=step>=1000?(step/1000)+" s":step+" ms";
            LinearLayout pair=row(content);
            button(pair,"− "+unit,false,()->jump.apply(strip.getProgress()-step));
            button(pair,"+ "+unit,false,()->jump.apply(strip.getProgress()+step));
        }
        LinearLayout marks=row(content);
        button(marks,"Go to in",true,()->jump.apply(strip.start));
        button(marks,"Go to out",true,()->jump.apply(strip.end-1));
        d.show();
    }
    // Main thread only. Keep one decoder request and the newest finger position.
    static final class ScrubQueue {
        boolean active,busy;
        int pending=-1;
        boolean offer(int time){
            active=true;
            if(busy){pending=time;return false;}
            busy=true;
            return true;
        }
        int rendered(){
            int next=pending;
            pending=-1;
            busy=false;
            return next;
        }
        void clear(){active=false;rendered();}
    }
    final ScrubQueue scrubQueue=new ScrubQueue();
    final Runnable advanceScrub=()->{
        main.removeCallbacks(this.advanceScrub);
        int next=scrubQueue.rendered();
        if(next>=0 && player!=null && strip!=null)requestFrame(next);
    };
    long scrubStarted;
    void requestFrame(int p){
        if(!scrubQueue.offer(p))return;
        // An unchanged seek or a decoder transition can omit the first-frame callback.
        scrubStarted=Diagnostics.now();
        main.postDelayed(advanceScrub,500);
        seekVideo(p);
    }
    void scrub(int p){
        p=Math.min(duration,Math.max(0,p));
        Timeline t=draft.timeline;
        Timeline.Clip clip=t.clips.get(t.index(p));
        if(p>=t.total || clip.photo() || clip.fast()){seek(p);return;}
        if(p==strip.getProgress())return;
        strip.setProgress(p);
        showTime(p);
        requestFrame(p);
    }
    void finishScrub(){
        if(scrubQueue.active)seek(strip.getProgress());
    }
    void seekVideo(int p){
        if(blurFeed!=null)blurFeed.revision++;
        Timeline t=draft.timeline;
        int i=t.index(p);
        if(p>=t.total&&duration>t.total)player.seekTo(t.clips.size(),p-t.total);
        else player.seekTo(i,t.clips.get(i).fast()?p-t.offsets[i]:t.sourceTime(p)-t.clips.get(i).from);
        seekOverlays(p);
    }
    void seek(int p){
        main.removeCallbacks(advanceScrub);
        scrubQueue.clear();
        p=Math.min(duration,Math.max(0,p));
        seekVideo(p);
        strip.setProgress(p);
        showTime(p);
        if(music!=null)music.seekTo(LayoutMath.musicTime(p,0,music.getDuration()));
    }
    int position(){
        Timeline t=draft.timeline;
        if(player.getCurrentMediaItemIndex()>=t.clips.size())return (int)Math.min(duration,t.total+player.getCurrentPosition());
        int i=Math.max(0,Math.min(t.clips.size()-1,player.getCurrentMediaItemIndex()));
        int ms=(int)player.getCurrentPosition();
        return t.offsets[i]+(t.clips.get(i).fast()?ms:t.clips.get(i).local(ms));
    }
    void sync(boolean force,int now){
        if(player==null || previewStopped)return;
        for(Sound sound:draft.sounds){
            if(solo!=null && solo!=sound)sound.pause();else sound.follow(this,now,force);
        }
        if(music!=null){
            float gain=musicVolume*.01f*draft.mix.gain(now,draft.sounds);
            if(music.getVolume()!=gain)music.setVolume(gain);
        }
        if(solo==null)follow(music,force,now);else if(music!=null)music.pause();
        if(stage==null)return;
        syncOverlay(pip,stage.layers[2],now,force);
        syncOverlay(upper,stage.layers[Layer.SECOND],now,force);
    }
    void syncOverlay(ExoPlayer pip,Layer overlay,int now,boolean force){
        if(overlay==null)return;
        if(pip!=null&&overlay!=null&&overlay.videoMs>0){
            if(!player.isPlaying()||!overlay.visible(now))pip.pause();
            else AudioSync.follow(pip,overlay.mediaTime(now,pip.getDuration()),0,force);
        }else follow(pip,force,now);
    }
    void follow(ExoPlayer side,boolean force,int now){
        if(side==null)return;
        if(!player.isPlaying()){side.pause();return;}
        long pos=LayoutMath.musicTime(now,0,side.getDuration());
        AudioSync.follow(side,pos,side.getDuration(),force);
    }
    void videoKey(Layer layer){
        LinearLayout page=column();Dialog box=panel("Video chroma key",page);
        android.widget.RadioGroup choices=new android.widget.RadioGroup(this);
        int n=0;
        for(String title:new String[]{"Off","Green","Blue"}){
            android.widget.RadioButton b=new android.widget.RadioButton(this);
            b.setText(title);b.setId(100+n++);b.setTextColor(palette.text);
            choices.addView(b,-1,dp(48));
        }
        choices.check(100+layer.fx.key);page.addView(choices);
        int[] tol={layer.fx.tolerance};
        slider(page,"Tolerance",tol[0],0,v->tol[0]=v);
        label(page,"Higher tolerance removes more of the selected color. Tap Done to apply.",14,64);
        box.findViewById(android.R.id.button1).setOnClickListener(v->{
            box.dismiss();
            if(stage==null)return;int slot=stage.layers[2]==layer?2:Layer.SECOND;if(stage.layers[slot]!=layer)return;
            layer.fx.key=choices.getCheckedRadioButtonId()-100;layer.fx.tolerance=tol[0];
            setupPip(layer,slot);update();
        });
        box.show();
    }
    void alignOverlay(){seekOverlays(strip.getProgress());}
    void seekOverlays(int at){
        if(stage==null)return;
        seekOverlay(pip,stage.layers[2],at);
        seekOverlay(upper,stage.layers[Layer.SECOND],at);
    }
    void seekOverlay(ExoPlayer side,Layer layer,int at){
        if(side!=null&&layer!=null)side.seekTo(layer.mediaTime(at,side.getDuration()));
    }
    void dropOverlay(int slot){
        ExoPlayer old=slot==2?pip:upper;
        if(slot==2)pip=null;else upper=null;
        if(old!=null)old.release();
    }
    void setupPip(Layer layer){setupPip(layer,2);}
    void setupPip(Layer layer,int slot){
        dropOverlay(slot);
        stage.layers[slot]=layer;
        stage.refresh();
        ExoPlayer side=new ExoPlayer.Builder(this).build();
        if(slot==2)pip=side;else upper=side;
        if(layer.fx.key!=0)side.setVideoEffects(Collections.singletonList(new VideoKey(layer.fx,true)));
        side.setVolume(0);
        side.setTrackSelectionParameters(side.getTrackSelectionParameters().buildUpon()
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO,true).build());
        side.setRepeatMode(layer.videoMs>0?Player.REPEAT_MODE_OFF:Player.REPEAT_MODE_ONE);
        side.setVideoTextureView(slot==2?stage.inset:stage.upper);
        side.addListener(new Player.Listener(){
            boolean aligned;
            boolean current(){return stage!=null&&stage.layers[slot]==layer&&(slot==2?pip:upper)==side;}
            @Override public void onPlayerError(PlaybackException ex){
                if(current())toast("Video overlay unavailable. Try a smaller video or remove a track.");
            }
            @Override public void onPlaybackStateChanged(int state){
                if(!aligned&&current()&&state==Player.STATE_READY){
                    aligned=true;seekOverlay(side,layer,strip.getProgress());
                }
            }
        });
        side.setMediaItem(MediaItem.fromUri(Uri.parse(slot==2?draft.pip:draft.pip2)));
        side.prepare();
    }
    void waveform(){
        if(wave!=null)wave.stopped=true;
        Wave next=wave=new Wave();
        long decoding=Diagnostics.now();
        Uri uri=song;
        int span=duration;
        strip.wave=null;strip.invalidate();
        if(!enabled("Music waveform"))return;
        io.execute(()->{
            if(!next.stopped && next.decode(getApplicationContext(),uri,span))
                main.post(()->{if(next==wave && strip!=null){
                    strip.wave=next;strip.invalidate();
                    Diagnostics.end("Music waveform",decoding);
                }});
        });
    }
    Sound solo;
    int auditionEnd=-1,auditionReturn;
    void endAudition(){
        int back=auditionReturn;
        pause();seek(back);persist();
    }
    void toggle(){
        strip.stopGlide();
        if(player.getPlayWhenReady()){pause();return;}
        finishScrub();
        if(strip.getProgress()>=duration) seek(0);
        else if(Math.abs(position()-strip.getProgress())>15)seek(strip.getProgress());
        for(Sound s:draft.sounds){
            int t=strip.getProgress()-s.at;
            if(!s.muted && (solo==null || solo==s) && t>=-800 && t<s.ms)s.prepare(this,t);
        }
        studio.playing(true);
        player.play();
        main.post(tick);
    }
    final Runnable tick=new Runnable(){
        public void run(){
            if(player==null || !player.getPlayWhenReady() || seeking)return;
            if(!player.isPlaying()){main.postDelayed(this,32);return;}
            int p=position();
            if(auditionEnd>=0 && p>=auditionEnd){endAudition();return;}
            if(p>=duration){pause();seek(0);return;}
            strip.setProgress(p);
            showTime(p);
            sync(false,p);
            main.postDelayed(this,solo==null?32:16);
        }
    };
    void pause(){
        if(blurFeed!=null)blurFeed.revision++;
        finishScrub();
        auditionEnd=-1;
        if(solo!=null){
            solo=null;
            if(player!=null && stage!=null)showTime(strip.getProgress());
        }
        if(strip!=null){strip.stopGlide();strip.invalidate();}
        main.removeCallbacks(tick);
        if(player!=null){player.pause();studio.playing(false);updateClock(strip.getProgress());}
        if(draft!=null)for(Sound s:draft.sounds)s.pause();
        if(music!=null)music.pause();
        if(pip!=null)pip.pause();if(upper!=null)upper.pause();
    }
    void removeMusic(){
        if(detector!=null){detector.stopped=true;detector=null;}
        if(wave!=null){wave.stopped=true;wave=null;}
        if(strip!=null){strip.wave=null;strip.invalidate();}
        if(music!=null)music.release();
        music=null;
        song=null;
        if(draft!=null)draft.musicSpan=0;
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        if(level>=TRIM_MEMORY_RUNNING_LOW){
            if(library!=null)library.freeCovers();
            if(strip!=null)strip.tiles.evictAll();
        }
    }
    void closePlayers(){
        pause();
        int savedMusic=draft==null?0:draft.musicSpan;
        removeMusic();
        if(draft!=null)draft.musicSpan=savedMusic;
        if(draft!=null)for(Sound s:draft.sounds)s.release();
        loading.clear();imagePending=false;
        dropOverlay(2);dropOverlay(Layer.SECOND);
        if(player!=null)player.release();
        player=null;
        main.removeCallbacks(advanceScrub);scrubQueue.clear();
        if(strip!=null)strip.dispose();
        saveState=null;petalTarget=null;
        if(voice!=null){voice.finish(false);voice=null;}
        sampling=false;sampleAt=-1;blurFeed=null;
        strip=null;stage=null;studio=null;
        play=clock=save=undo=redo=null;
    }

    interface Change { void apply(int amount); }
    void slider(LinearLayout parent,String name,int initial,int min,Change change){
        boolean degrees=name.equals("Rotation");
        TextView text=label(parent,name+"   "+(degrees?Math.round(initial*3.6f)+"°":initial+"%"),15,30);
        SeekBar control=new SeekBar(this);
        control.setMin(min);
        control.setMax(100);
        control.setProgress(initial);
        control.setContentDescription(name);
        control.setProgressTintList(ColorStateList.valueOf(palette.accent));
        control.setThumbTintList(ColorStateList.valueOf(palette.accent));
        parent.addView(control,MATCH_PARENT,dp(48));
        control.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int p,boolean user){
                text.setText(name+"   "+(degrees?Math.round(p*3.6f)+"°":p+"%"));
                change.apply(p);
            }
        });
    }
    ProgressBar progressBar(LinearLayout content){
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminateTintList(ColorStateList.valueOf(palette.accent));
        bar.setProgressTintList(ColorStateList.valueOf(palette.accent));
        bar.setMax(100);bar.setIndeterminate(true);
        content.addView(bar,MATCH_PARENT,dp(24));
        return bar;
    }
    Dialog panel(String name,LinearLayout content){return panel(name,content,true);}
    Dialog panel(String name,LinearLayout content,boolean canClose){
        Dialog d=new Dialog(this,palette.light?android.R.style.Theme_Material_Light_Dialog_NoActionBar:android.R.style.Theme_Material_Dialog_NoActionBar);
        LinearLayout sheet=column();
        sheet.setGravity(Gravity.TOP);
        GradientDrawable surface=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{Palette.mix(palette.base,palette.raw,.12f),palette.base, palette.base});
        surface.setCornerRadius(dp(26));surface.setStroke(1,0x55ffffff);
        sheet.setBackground(surface);sheet.setPadding(dp(12),dp(10),dp(12),dp(12));
        LinearLayout bar=row(sheet);
        TextView heading=label(bar,name,19,52);heading.setTextColor(palette.accent);
        heading.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        heading.setPadding(dp(12),0,0,0);
        TextView done=button(bar,"Done",true,d::dismiss);
        done.setId(android.R.id.button1);
        LinearLayout.LayoutParams dpDone=(LinearLayout.LayoutParams)done.getLayoutParams();
        dpDone.weight=0;dpDone.width=dp(80);
        if(!canClose)done.setVisibility(View.GONE);
        content.setPadding(dp(1),dp(4),dp(1),dp(6));
        ScrollView page=scroll(content);
        sheet.addView(page,MATCH_PARENT,WRAP_CONTENT);
        d.setContentView(sheet);d.setCancelable(canClose);d.setCanceledOnTouchOutside(canClose);
        Window win=d.getWindow();
        win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        win.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        win.setDimAmount(.32f);
        win.setWindowAnimations(0);
        d.setOnShowListener(dialog->{
            UiMotion.enter(this,sheet,180,32);
            int height=root.getHeight()-safe.top-safe.bottom;
            int width=Math.min(dp(512),root.getWidth()-safe.left-safe.right-dp(16));
            if(width>0 && height>0){
                win.setLayout(width,WRAP_CONTENT);
                content.measure(View.MeasureSpec.makeMeasureSpec(Math.max(1,width-dp(24)),View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
                page.getLayoutParams().height=Math.min(content.getMeasuredHeight(),Math.max(dp(80),(int)(height*.78f)-dp(88)));
                page.requestLayout();
            }
            WindowManager.LayoutParams layout=win.getAttributes();layout.y=dp(8);win.setAttributes(layout);
        });
        return d;
    }
    void loadMusic(Uri uri){
        int previous=draft.musicSpan;
        boolean imported=!restoring;
        if(imported&&!uri.equals(song)){draft.mix.clearBeats();draft.mix.boost=100;}
        removeMusic();
        if(!imported)draft.musicSpan=previous;
        song=uri;
        music=Tone.player(this,draft.musicFilter,draft.mix);
        music.setRepeatMode(Player.REPEAT_MODE_ONE);
        music.setVolume(musicVolume/100f);
        ExoPlayer track=music;
        music.addListener(new Player.Listener(){
            boolean measured;
            @Override public void onPlaybackStateChanged(int state){
                if(!measured&&imported&&track==music&&state==Player.STATE_READY&&track.getDuration()>0){
                    measured=true;
                    draft.musicSpan=(int)Math.min(Integer.MAX_VALUE-1L,track.getDuration());
                    update();
                }
            }
            @Override public void onPlayerError(PlaybackException e){
                if(track!=music)return;
                track.stop();toast("Audio missing. Replace the music in Audio.");
            }
        });
        music.setMediaItem(MediaItem.fromUri(uri));
        music.prepare();
        if(!restoring){seek(0);waveform();update();}
        if(!restoring)toast("Music loops from the project start.");
    }
    void applyBeats(TreeSet<Integer> found,double tempo,int anchor,boolean replace){
        applyBeats(found,tempo,anchor,replace,1);
    }
    void applyBeats(TreeSet<Integer> found,double tempo,int anchor,boolean replace,int divisions){
        Draft target=draft;
        MusicMix mix=target.mix;
        TreeSet<Integer> next=new TreeSet<>();
        if(!replace)next.addAll(mix.manual);
        boolean limit=found.size()>=10000;
        for(int t:found){if(!replace&&mix.suppressed(t))continue;if(next.size()==10000){limit=true;break;}next.add(t);}
        int span=duration;
        TreeSet<Integer> original=new TreeSet<>(mix.beats);
        Runnable apply=()->{
            if(target!=draft||span!=duration||!original.equals(mix.beats))return;
            mix.beats.clear();mix.beats.addAll(next);
            if(replace){mix.manual.clear();mix.removed.clear();}
            mix.divisions=divisions;
            mix.bpm=tempo;mix.anchor=anchor;update();
            toast(next.size()+" beats"+(tempo>0?" · "+tempo+" BPM":""));
        };
        if(limit)new AlertDialog.Builder(this).setTitle("10,000 marker limit")
            .setMessage("Later beats may be omitted. Apply this selection?")
            .setPositiveButton("Apply",(dialog,w)->apply.run()).setNegativeButton("Cancel",null).show();
        else apply.run();
    }
    void detectRange(int start,int length,boolean replace){
        detectBeats(0,replace,start,length);
    }
    void detectBeats(int mode,boolean replace){detectBeats(mode,replace,0,0);}
    void detectBeats(int mode,boolean replace,int start,int length){
        if(detector!=null)detector.stopped=true;
        Wave task=detector=new Wave();task.analyze=true;int sensitivity=draft.mix.sensitivity;
        Draft target=draft;Uri source=song;int span=duration;
        toast("Finding beats in loop music…");
        io.execute(()->{
            boolean ok=task.decode(getApplicationContext(),source,span);
            if(ok&&length>0)task.rhythm=task.rhythm.section(start,length,task.length);
            java.util.TreeSet<Integer> beats=ok?task.rhythm.detect(mode,sensitivity,span,task.length):null;
            main.post(()->{
                if(isDestroyed()||target!=draft||task!=detector)return;
                detector=null;
                if(span!=duration||!source.equals(song)||sensitivity!=target.mix.sensitivity)return;
                if(!ok||beats==null||beats.isEmpty()){toast("No clear beats. Try higher sensitivity or tap tempo.");return;}
                if(mode!=0){applyBeats(beats,0,0,replace);return;}
                Rhythm r=task.rhythm;
                int anchor=start+r.phase;
                LinearLayout page=column();Dialog dialog=panel("Choose tempo",page);
                label(page,"Pulse consistency · "+Math.round(r.confidence*100)+"%   ·   Half and double time can both fit the same music. This grid covers the project.",14,90);
                for(double rate:new double[]{r.bpm,r.bpm*2,r.bpm/2})if(rate>=30&&rate<=300){
                    button(page,String.format(Locale.US,"%.1f BPM",rate),rate==r.bpm,()->{
                        dialog.dismiss();
                        if(draft==target&&span==duration)applyBeats(Rhythm.grid(span,rate,anchor),rate,anchor,replace);
                    });
                }
                dialog.show();
            });
        });
    }
    void audioPanel(){
        pause();
        LinearLayout content=column();
        Dialog d=panel("Audio mix",content);
        button(content,"Record voice",true,()->{d.dismiss();voice=new Voice(this);voice.start();});
        button(content,"Beat markers",false,()->{d.dismiss();new Beats(this).show();});
        if(song!=null){
            LinearLayout tools=row(content);
            button(tools,"Normalize",false,()->{d.dismiss();Wave.normalize(this);});
            if(draft.mix.boost>100)button(content,"Reset boost · "+draft.mix.boost+"%",false,()->{
                d.dismiss();LayerPanel.apply(this,copy->copy.mix.boost=100);
            });
            button(tools,"Equalizer",false,()->{d.dismiss();draft.mix.equalizer(this);});
            button(content,"Volume keys and ducking",false,()->{d.dismiss();draft.mix.panel(this);});
        }else label(content,"Add loop music for beats, EQ, ducking and volume keys.",14,52);
        int selected=draft.timeline.index(strip.getProgress());
        Timeline.Clip current=draft.timeline.clips.get(selected);
        if(!current.photo() && (current.mute || originalVolume==0)){
            button(content,"Restore original sound · Clip "+(selected+1),true,()->{
                d.dismiss();restoreOriginal(selected);
            });
        }
        button(content,"Original filter   ·   "+Tone.names[draft.originalFilter],false,()->{d.dismiss();filterMenu(-2);});
        slider(content,"Original",originalVolume,0,v->{
            originalVolume=v;showTime(strip.getProgress());
        });
        if(song!=null){
            button(content,"Music filter   ·   "+Tone.names[draft.musicFilter],false,()->{d.dismiss();filterMenu(-1);});
            slider(content,"Music",musicVolume,0,v->{
                musicVolume=v;if(music!=null)music.setVolume(v/100f);
            });
            label(content,"Background music loops from the project start.",13,40);
            if(draft.sounds.size()<4 && music!=null && music.getDuration()>0)
                button(content,"Convert loop to editable track",false,()->{
                    Sound s=new Sound(song.toString(),0,0,(int)Math.min(Integer.MAX_VALUE-1L,music.getDuration()));
                    s.sourceMs=(int)Math.min(Integer.MAX_VALUE,music.getDuration());s.filter=draft.musicFilter;s.volume=musicVolume;
                    draft.sounds.add(s);draft.mix.clearBeats();removeMusic();d.dismiss();update();
                });
        }
        button(content,song==null?"＋   Loop music":"Replace loop",false,()->{d.dismiss();pick(MUSIC);});
        if(song!=null)button(content,"Remove audio",false,()->{draft.mix.clearBeats();removeMusic();update();d.dismiss();});
        for(int i=0;i<draft.sounds.size();i++){
            int k=i;Sound sound=draft.sounds.get(i);
            button(content,"Audio "+(i+1)+"   ·   "+time(sound.at)+" – "+time(sound.at+sound.ms),false,()->{d.dismiss();soundPanel(k);});
        }
        if(draft.sounds.size()<4){
            button(content,"＋   Track at playhead",true,()->{d.dismiss();pick(EXTRA_AUDIO);});
            button(content,"Extract current clip",false,()->{d.dismiss();extractCurrent();});
            button(content,"Extract audio from video",false,()->{d.dismiss();pick(EXTRACT);});
        }
        d.setOnDismissListener(x->{if(stage!=null)update();});
        d.show();
    }

    void loadImage(Uri uri,boolean restore,int slot){
        int placement=strip.getProgress();
        if(!loading.add(slot)){toast("Wait for this overlay to finish loading.");return;}
        imagePending=true;
        Stage target=stage;
        save.setEnabled(false);
        if(!restore)toast("Opening overlay…");
        io.execute(()->{
            try {
                Bitmap bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),
                    (decoder,info,src)->{
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                        float factor=Math.min(1,1440f/Math.max(w,h));
                        decoder.setTargetSize(Math.max(1,Math.round(w*factor)),Math.max(1,Math.round(h*factor)));
                    });
                main.post(()->{
                    if(stage!=target || isDestroyed())return;
                    loading.remove(slot);imagePending=!loading.isEmpty();
                    save.setEnabled(!imagePending);
                    draft.content(slot,uri.toString());
                    stage.layers[slot]=new Layer(bitmap);
                    if(restore||draft.layers[slot]!=null)stage.layers[slot].restore(draft.layers[slot]);
                    else stage.layers[slot].place(placement,0,EditorTools.still(this));
                    update();
                    if(!restore)toast("Drag to move • Tap Assets for size and opacity");
                });
            } catch(Exception e){
                main.post(()->{if(stage==target){loading.remove(slot);imagePending=!loading.isEmpty();save.setEnabled(!imagePending);toast("Could not open that image.");}});
            }
        });
    }
    void enterText(){textSlot=1;studio.compose();}
    void editLayer(int index){
        pause();
        if(Layer.picture(index) && imagePending){toast("Opening image…");return;}
        Layer l=stage.layers[index];
        if(index==StackTools.ADJ){if(l!=null)StackTools.adjust(this,l);return;}
        Runnable replace=()->{if(Layer.text(index)){textSlot=index;studio.compose();}else if(index==3)stickers();else pick(index==0?IMAGE:index==2?PIP:index==Layer.SECOND?UPPER:20+index);};
        if(l==null){replace.run();return;}
        LinearLayout content=column();
        Dialog d=panel(Layer.text(index)?"Text layer":index==Layer.SECOND?"Video overlay 2":index==2?"Video overlay":index==3?"Sticker":"Image overlay",content);
        if(l.cues!=null)button(content,"Edit caption at playhead",false,()->{d.dismiss();Captions.show(this);});
        button(content,"Layer order and effects",false,()->{d.dismiss();new LayerPanel(this).tools(index);});
        button(content,l.hidden?"Show layer":"Hide layer",l.hidden,()->{l.hidden=!l.hidden;d.dismiss();update();});
        if(l.locked){
            label(content,"Locked against changes in the preview and timeline.",15,52);
            button(content,"Unlock layer",true,()->{l.locked=false;d.dismiss();update();});
            d.show();return;
        }
        if(Layer.video(index)){
            button(content,"Chroma key · "+new String[]{"Off","Green","Blue"}[l.fx.key],true,()->{d.dismiss();videoKey(l);});
            button(content,"All layers and tools",false,()->{d.dismiss();layersPanel();});
            label(content,"Video supports keyframes. Blend and parent are for artwork.",13,72);
        }
        if(!Layer.video(index))button(content,"Layer tools · blend, parent"+(Layer.picture(index)?", key":""),false,()->{d.dismiss();StackTools.advanced(this,index);});
        button(content,"Keyframes",false,()->{d.dismiss();new KeyPanel(this,index,l).open();});
        if(!Layer.video(index))button(content,"Motion blur and mask",false,()->{d.dismiss();layerMotion(l);});
        button(content,"Lock position and timing",false,()->{l.locked=true;d.dismiss();});
        slider(content,"Size",Math.round(l.size*100),5,v->{l.size=v/100f;stage.refresh();});
        slider(content,"Rotation",Math.round(((l.angle%360+360)%360)/3.6f),0,v->{l.angle=v*3.6f;stage.refresh();});
        if(Layer.text(index))button(content,"Typography and fades",false,()->{d.dismiss();replace.run();});
        slider(content,"Opacity",Math.round(l.alpha*100),1,v->{l.alpha=v/100f;stage.refresh();});
        int at=strip.getProgress();
        label(content,"Playhead   "+time(at),13,34);
        int startBefore=l.start,endBefore=l.end,sourceBefore=l.sourceIn;
        LinearLayout timing=row(content);
        button(timing,"Start here",false,()->{
            if(at>=Math.min(duration,l.end)){toast("Choose an earlier start.");return;}
            if(Layer.video(index)&&l.videoMs>0)l.trimStart(at);else l.start=at;d.dismiss();
        });
        button(timing,"End here",false,()->{
            if(at<=l.start){toast("Choose a later end.");return;}
            if(Layer.video(index)&&l.videoMs>0)l.trimEnd(at);else l.end=at;d.dismiss();
        });
        if(Layer.video(index)&&l.videoMs>0)button(content,"Restore full video",false,()->{l.place(l.start,l.videoMs);d.dismiss();});
        else button(content,"Show for entire project",false,()->{l.start=0;l.end=Integer.MAX_VALUE;d.dismiss();});
        if(index>=StackTools.FIRST&&index<StackTools.ADJ)button(content,"Shape and fill",true,()->{d.dismiss();StackTools.shapeMenu(this,index);});
        else button(content,Layer.text(index)?"Edit title":"Replace",true,()->{d.dismiss();replace.run();});
        LinearLayout pair=row(content);
        button(pair,"Center",false,()->{l.x=l.y=.5f;d.dismiss();});
        button(pair,"Remove",false,()->{
            StackTools.remove(this,index);
            if(index==1)title="";
            if(index==3)draft.sticker="";
            if(Layer.picture(index) || Layer.text(index))draft.content(index,"");
            if(Layer.video(index)){if(index==2)draft.pip="";else draft.pip2="";dropOverlay(index);}
            d.dismiss();
        });
        d.setOnDismissListener(x->{if(stage!=null){
            if(stage.layers[index]==l&&l.row>0&&!Rows.fits(stage.layers,l,l.row)){
                l.start=startBefore;l.end=endBefore;l.sourceIn=sourceBefore;toast("Timing overlaps another asset in this row");
            }
            update();if(Layer.video(index))alignOverlay();
        }});
        d.show();
    }
    void export(boolean photo){
        pause();
        persist();
        if(busy!=null)return;
        for(Timeline.Clip c:draft.timeline.clips)if(missing.contains(c.uri)){clipsPanel();return;}
        if(!save.isEnabled()){toast("Wait for the overlay to load.");return;}
        if(!photo){
            long free=getCacheDir().getUsableSpace();
            long needed=(long)(estimatedMegabytes(draft)*2000000);
            if(free>0 && free<needed){
                LinearLayout warning=column();Dialog box=panel("Low storage",warning);
                label(warning,String.format(Locale.US,"About %.0f MB may be needed during export. %.0f MB available.",needed/1e6,free/1e6),15,72);
                button(warning,"Adjust export settings",true,()->{box.dismiss();chooseQuality();});
                button(warning,"Try anyway",false,()->{box.dismiss();startExport(false);});
                box.show();return;
            }
        }
        startExport(photo);
    }
    void startExport(boolean photo){
        exportStarted=Diagnostics.now();
        LinearLayout content=column();
        busy=panel(photo?"Save thumbnail":"Export MP4",content,false);
        jobStatus=label(content,"Preparing…",16,46);
        if(!photo)UiMotion.export(this,content);
        jobProgress=progressBar(content);
        cancelExport=button(content,"Cancel export",false,()->{
            Transformer active=transformer;
            transformer=null;
            if(active!=null)active.cancel();
            finishJob("Export cancelled.");
        });
        if(photo)cancelExport.setVisibility(View.GONE);
        busy.show();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try {
            temp=photo?File.createTempFile("dahlia-",".jpg",getCacheDir()):ExportRecovery.begin(this);
            if(photo){publish(true);return;}
            File pendingFile=temp;
            Set<String> sources=ExportRecovery.sources(draft,stage.layers,duration);
            io.execute(()->{
                try{
                    for(String uri:sources){
                        if(isDestroyed())return;
                        try(java.io.InputStream input=Dah.open(this,uri)){
                            if(input==null||input.read()<0)throw new java.io.FileNotFoundException();
                        }
                    }
                    main.post(()->{if(!isDestroyed()&&!isFinishing()&&temp==pendingFile)renderVideo();});
                }catch(Exception problem){
                    main.post(()->{if(!isDestroyed()&&temp==pendingFile)exportProblem("Media permission or missing file",problem);});
                }
            });
        }catch(Exception ex){exportProblem("Export setup",ex);}
    }
    void renderVideo(){
        try{
            // Release scarce hardware decoders while the export is running.
            long overlayMs=pip==null?0:pip.getDuration();
            previewStopped=true;
            player.stop();
            for(Sound s:draft.sounds)s.release();
            if(pip!=null)pip.stop();if(upper!=null)upper.stop();
            if(music!=null)music.stop();
            if(wave!=null && strip.wave==null)wave.stopped=true;
            Composition project=Render.project(draft,stage.layers,song,originalVolume,musicVolume,overlayMs);
            Transformer.Builder writer=new Transformer.Builder(this);
            if(draft.bitrate>0)writer.setEncoderFactory(new DefaultEncoderFactory.Builder(this)
                .setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder().setBitrate(draft.bitrate*1000000).build()).build());
            File jobFile=temp;
            transformer=writer
                .setAudioMimeType(MimeTypes.AUDIO_AAC).setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(new Transformer.Listener(){
                    @Override public void onCompleted(Composition c,ExportResult result){
                        if(transformer==null || temp!=jobFile || isDestroyed())return;
                        transformer=null;
                        publish(false);
                    }
                    @Override public void onError(Composition c,ExportResult result,ExportException e){
                        if(transformer==null || temp!=jobFile || isDestroyed())return;
                        android.util.Log.e("Dahlia","Export",e);
                        exportProblem(e.getErrorCodeName(),e);
                    }
                }).build();
            transformer.start(project,temp.getAbsolutePath());
            main.post(progress);
        } catch(Exception e){
            android.util.Log.e("Dahlia","Start",e);
            exportProblem("Export setup",e);
        }
    }
    static String exportTrace(Throwable cause){
        StringBuilder trace=new StringBuilder();
        for(int n=0;n<6&&cause!=null;n++,cause=cause.getCause()){
            trace.append(cause.getClass().getSimpleName());
            for(StackTraceElement f:cause.getStackTrace()){
                String c=f.getClassName();
                if((c.startsWith("androidx.media3.")||c.startsWith("dev.dahlia.editor."))&&!c.endsWith(".Assertions")){
                    trace.append(" · ").append(c.substring(c.lastIndexOf('.')+1)).append(".").append(f.getMethodName()).append("#").append(f.getLineNumber());
                    break;
                }
            }
            trace.append("\n");
        }
        return trace.toString();
    }
    void exportProblem(String code,Exception problem){
        String details=code+"\n"+exportTrace(problem);
        if(draft!=null&&stage!=null){
            int count=0;for(Layer l:stage.layers)if(l!=null&&!l.hidden)count++;
            details+="Clips "+draft.timeline.clips.size()+" · video "+time(draft.timeline.total)+" · total "+time(draft.span(stage.layers))+
                "\nVisible layers "+count+" · video overlay "+((stage.layers[2]!=null&&!stage.layers[2].hidden)||(stage.layers[Layer.SECOND]!=null&&!stage.layers[Layer.SECOND].hidden)?"on":"off")+
                "\nMusic "+(song==null?"off":"on")+" · audio tracks "+draft.sounds.size();
        }
        finishJob("Export stopped. Your edit is unchanged.");
        if(isDestroyed()||isFinishing())return;
        LinearLayout page=column();Dialog box=panel("Export details",page);
        label(page,ExportRecovery.guidance(code,problem),15,96);
        button(page,"Retry export",true,()->{box.dismiss();export(false);});
        button(page,"Adjust quality",false,()->{box.dismiss();chooseQuality();});
        button(page,"Retry at up to 720p · 30 fps · 6 Mbps",false,()->{
            box.dismiss();
            draft.resolution=draft.resolution==0?720:Math.min(720,draft.resolution);
            draft.fps=draft.fps==0?30:Math.min(30,draft.fps);
            draft.bitrate=draft.bitrate==0?6:Math.min(6,draft.bitrate);
            studio.qualityLabel();persist();export(false);
        });
        String diagnostic=details;
        button(page,"Technical details",false,()->{
            LinearLayout inner=column();Dialog report=panel("Export details",inner);
            label(inner,diagnostic,14,180).setTextIsSelectable(true);report.show();
        });
        box.show();
    }
    final Runnable progress=new Runnable(){
        public void run(){
            if(transformer==null || busy==null)return;
            ProgressHolder p=new ProgressHolder();
            boolean known=transformer.getProgress(p)==Transformer.PROGRESS_STATE_AVAILABLE;
            jobProgress.setIndeterminate(!known);
            if(known)jobProgress.setProgress(p.progress);
            jobStatus.setText(known?"Rendering   "+p.progress+"%":"Preparing video…");
            main.postDelayed(this,350);
        }
    };
    void publish(boolean photo){
        jobProgress.setIndeterminate(true);
        jobStatus.setText(photo?"Capturing frame…":"Saving to Movies / Dahlia…");
        cancelExport.setVisibility(View.GONE);
        if(!photo){
            try{temp=ExportRecovery.complete(temp);}
            catch(Exception error){
                if(temp.length()>0){
                    File completed=temp;
                    temp=null;
                    ExportRecovery.remember(this,completed);
                    finishJob("Render kept. Retry saving from Completed renders.");
                    ExportRecovery.show(this);
                }else exportProblem("Finalize render",error);
                return;
            }
        }
        File file=temp;
        if(!photo){temp=null;ExportRecovery.publishing.add(file);}
        int p=Math.min(strip.getProgress(),duration-1);
        Layer[] layers=stage.layers.clone();
        Draft current=draft;
        io.execute(()->{
            try{
                if(photo)Render.cover(this,current,p,layers,file);
                Render.publish(getApplicationContext(),file,photo);
                if(file.delete()&&!photo)ExportRecovery.discardRecord(this,file);
                main.post(()->{Diagnostics.end(photo?"Save thumbnail":"Export and save video",exportStarted);finishJob(photo?"Saved to Pictures / Dahlia":"Saved to Movies / Dahlia");});
            } catch(Exception e){
                android.util.Log.e("Dahlia","Save",e);
                main.post(()->{
                    finishJob(photo?"Could not save. Check storage and source.":"Gallery save failed. Render kept.");
                    if(!photo)ExportRecovery.show(this);
                });
            } finally {if(photo)file.delete();else ExportRecovery.publishing.remove(file);}
        });
    }
    void finishJob(String text){
        main.removeCallbacks(progress);
        transformer=null;
        if(temp!=null)temp.delete();
        temp=null;
        if(isDestroyed())return;
        if(previewStopped && player!=null){
            previewStopped=false;
            player.prepare();
            if(pip!=null)pip.prepare();if(upper!=null)upper.prepare();
            if(music!=null){music.prepare();if(strip.wave==null)waveform();}
            seek(strip.getProgress());
        }
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(busy!=null)busy.dismiss();
        busy=null;jobStatus=null;cancelExport=null;jobProgress=null;
        toast(text);
    }
    void leave(){
        pause();
        if(draft==null||stage==null||restoring||leaving!=null)return;
        leaving=draft;
        persist();
    }
    @Override public void onBackPressed(){
        if(player==null)super.onBackPressed();else if(studio.composer!=null)studio.finishText(false);else if(studio.expanded)studio.toggleFull();else if(busy==null)leave();
    }
    Benchmark benchmark;
    @Override protected void onPause(){if(voice!=null&&voice.recorder!=null)voice.finish(false);if(benchmark!=null)benchmark.cancel();if(shelf!=null)shelf.stopPlayer();pause();persist();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putBoolean("dahLegacy",dahLegacy);state.putString("dahId",dahId);state.putBoolean("dahPortable",dahPortable);
        if(draft!=null)state.putString("draft",draft.id);
    }
    @Override protected void onDestroy(){
        if(transformer!=null){
            Transformer active=transformer;transformer=null;
            active.cancel();
            if(temp!=null)temp.delete();
        }else if(temp!=null&&temp.getName().endsWith(".part"))temp.delete();
        if(busy!=null)busy.dismiss();
        if(shelf!=null)shelf.page.d.dismiss();
        closePlayers();
        main.removeCallbacksAndMessages(null);
        io.shutdown();
        super.onDestroy();
    }
}
