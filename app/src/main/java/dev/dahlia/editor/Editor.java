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
    ExoPlayer pip;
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
        try{Layer.nunito=getResources().getFont(R.font.nunito);}catch(android.content.res.Resources.NotFoundException ignored){}
        root=column();
        theme();
        if(Build.VERSION.SDK_INT>=30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        root.setOnApplyWindowInsetsListener((v,w)->{
            Insets i=Build.VERSION.SDK_INT>=30 ?
                w.getInsetsIgnoringVisibility((draft==null?WindowInsets.Type.systemBars():WindowInsets.Type.statusBars()|WindowInsets.Type.captionBar())|WindowInsets.Type.displayCutout())
                : draft==null?Insets.max(w.getStableInsets(),w.getSystemWindowInsets()):w.getSystemWindowInsets();
            if(Build.VERSION.SDK_INT==29&&draft!=null&&w.getDisplayCutout()!=null){
                DisplayCutout cut=w.getDisplayCutout();
                i=Insets.max(i,Insets.of(cut.getSafeInsetLeft(),cut.getSafeInsetTop(),cut.getSafeInsetRight(),cut.getSafeInsetBottom()));
            }
            safe=i;
            if(studio!=null && studio.composer!=null && Build.VERSION.SDK_INT>=30)
                safe=Insets.max(i,w.getInsets(WindowInsets.Type.ime()));
            applyInsets();
            return w;
        });
        setContentView(root);
        Diagnostics.start(root,created);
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
            try{open(Draft.read(id,drafts().getString(id,"")));}catch(Exception e){home();}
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
    SharedPreferences drafts(){return getSharedPreferences("projects",MODE_PRIVATE);}
    Home library;
    void applyInsets(){
        int gap=draft==null?dp(16):0;
        root.setPadding(safe.left+gap,safe.top+(draft==null?dp(14):0),safe.right+gap,safe.bottom+(draft==null?dp(18):0));
    }
    long exportStarted;
    @Override public void onRestart(){long t=Diagnostics.now();super.onRestart();Diagnostics.draw(root,"Return to app",t);}
    void home(){
        long homeStart=Diagnostics.now();
        closePlayers();
        draft=null;history=null;journal=null;title="";missing.clear();relink=-1;navigation();applyInsets();
        root.removeAllViews();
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
    @Override protected void onStop(){
        unregisterReceiver(clockChange);
        super.onStop();
    }
    @Override protected void onResume(){
        super.onResume();
        if(library!=null)library.refreshExports();
    }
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
    void theme(){
        palette=new Palette(this);
        root.setBackground(palette.backdrop(this));
        Appearance.systemBars(getWindow(),palette.light);
        if(studio!=null)studio.recolor();
    }
    void settings(){pause();new PreferencesPage(this).main();}
    void editorSettings(){
        pause();
        LinearLayout page=column();
        Dialog box=panel("Editing preferences",page);
        for(String key:new String[]{"Alignment guides","Timeline momentum","Opening animation","Snap to cuts and markers","Haptics","Music waveform","Resume after interruption"}){
            Switch s=new Switch(this);s.setText(key);s.setTextSize(16);s.setTextColor(palette.text);
            s.setMinHeight(dp(54));s.setChecked(enabled(key));
            s.setOnCheckedChangeListener((v,b)->{
                prefs().edit().putBoolean(key,b).apply();
                if(key.equals("Alignment guides") && stage!=null)stage.guides=b;
                if(key.equals("Music waveform") && song!=null)waveform();
            });
            page.addView(s,-1,-2);
        }
        QuickEdits.check(this,page,"Preview gestures",prefs().getBoolean("gestures",false))
            .setOnCheckedChangeListener((v,b)->{prefs().edit().putBoolean("gestures",b).apply();if(studio!=null)studio.gestures();});
        label(page,"On empty preview space, double-tap and drag sideways to scrub or down to extract audio. Triple-tap to split the main track.",13,60);
        box.show();
    }
    void duplicate(Draft d){
        try{
            Draft copy=Draft.read(UUID.randomUUID().toString(),d.encode());
            copy.name=d.name+" copy";copy.updated=System.currentTimeMillis();
            drafts().edit().putString(copy.id,copy.encode()).apply();library.refreshProjects();
        }catch(Exception ex){toast("Unable to copy project.");}
    }
    void restoreCopy(Draft d){
        String json=prefs().getString("backup:"+d.id,null);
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
    void settingsForClip(int index,Timeline.Clip c){
        if(strip.getProgress()>=draft.timeline.total&&duration>draft.timeline.total)seek(draft.timeline.offsets[index]);
        pause();
        LinearLayout page=column();
        Dialog box=panel("Clip "+(index+1)+"   ·   "+time(c.length),page);
        LinearLayout tools=row(page);
        button(tools,"Color",false,()->{box.dismiss();MotionTools.grade(this,index,c);});
        if(!c.photo()){
            button(tools,"Curve",false,()->{box.dismiss();MotionTools.curve(this,index,c);});
            button(tools,"Freeze",false,()->{box.dismiss();MotionTools.freeze(this);});
        }
        new ClipControls(this,index,c,box,page);
        label(page,"Pause to drag or pinch the main image. Center resets zoom.",13,38);
        button(page,"Center main image",false,()->{box.dismiss();positionClip(c,0,0,1);});
        if(!c.photo())button(page,"Main track filter · "+Tone.names[draft.originalFilter],false,()->{box.dismiss();filterMenu(-2);});
        button(page,"Replace source file",false,()->{relink=index;box.dismiss();pick(RELINK);});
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
    MediaShelf shelf;
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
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
        label(page,"Hold the middle to move. Drag either edge to trim or extend.",13,42);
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
        button(page,"Duplicate project",true,()->{box.dismiss();duplicate(d);});
        if(prefs().contains("backup:"+d.id))button(page,"Recover previous edit as a copy",false,()->{box.dismiss();restoreCopy(d);});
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
            try{drafts().edit().putString(d.id,d.encode()).apply();library.refreshProjects();box.dismiss();}
            catch(Exception ex){toast("Could not rename.");}
        });
        button(page,"Delete draft",false,()->{
            box.dismiss();
            LinearLayout confirm=column();Dialog check=panel("Delete this draft?",confirm);
            label(confirm,"Only the draft and its recovery copy will be deleted. Your media and exports stay on this device.",15,70);
            button(confirm,"Delete this draft",false,()->{
                prefs().edit().remove("backup:"+d.id).apply();
                drafts().edit().remove(d.id).apply();library.refreshProjects();check.dismiss();
            });
            check.show();
        });
        box.show();
    }
    boolean resizing;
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
                draft.layers[i]=l==null?null:l.data();
            }
            if(draft.span(null)!=duration&&player!=null&&!seeking&&!resizing){
                resizing=true;try{rebuild(draft.cursor);}finally{resizing=false;}return;
            }
            String encoded=draft.encode();
            if(journal.record(encoded)){
                String previous=drafts().getString(draft.id,null);
                if(previous!=null)prefs().edit().putString("backup:"+draft.id,previous).apply();
            }
            historyState();
            drafts().edit().putString(draft.id,encoded).apply();
        }catch(Exception e){toast("Draft could not be saved.");}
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
        if(uris.isEmpty())return;
        for(Uri uri:uris){
            if("media".equals(uri.getAuthority())&&!uri.getPath().startsWith("/picker"))continue;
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
                    }else if(code==PIP){
                        draft.pip=uri.toString();
                        Layer overlay=new Layer(candidate.width,candidate.height);
                        if(candidate.timeline.total>duration)overlay.end=candidate.timeline.total;
                        setupPip(overlay);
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
        history.current=next;
        rebuild(cursor);
    }
    void rebuild(int cursor){
        pause();
        Timeline t=draft.timeline=history.current;
        duration=restoring?draft.span(null):draft.span(stage.layers);
        int pos=Math.max(0,Math.min(duration-1,cursor));
        int index=pos>=t.total?t.clips.size():t.index(pos);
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
        if(pip!=null)pip.seekTo(LayoutMath.musicTime(pos,0,pip.getDuration()));
        showTime(pos);update();
    }
    void step(boolean forward){
        if(imagePending)return;
        try{
            Journal session=journal;
            Draft next=session.step(draft.id,forward);
            if(next==null)return;
            float zoom=strip.unit;
            closePlayers();open(next,session);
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
        label(page,"Drag to scrub. Pinch the timeline to zoom. Hold a clip and drag to reorder. Hold an overlay edge to trim or its middle to move it. Pinch and twist on the preview to resize and rotate. Hold the bookmark to mark a beat.",15,100);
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
            layer.size=old.size;layer.alpha=old.alpha;layer.x=old.x;layer.y=old.y;
            layer.start=old.start;layer.end=old.end;
        }
        draft.sticker=name;stage.layers[3]=layer;update();
    }
    void layersPanel(){
        pause();
        LinearLayout content=column();
        Dialog d=panel("Overlay",content);
        int free=-1;
        for(int i:new int[]{0,4,6,2}){
            int k=i;
            Layer l=stage.layers[k];
            if(k!=2 && l==null){
                if(!draft.content(k).isEmpty())button(content,"Replace unavailable image",false,()->{d.dismiss();editLayer(k);});
                else if(free<0)free=k;
                continue;
            }
            String name=k==2?"Video overlay":"Image "+(k==0?1:k==4?2:3);
            String note=l==null?"＋   "+name:name+"    "+time(l.start)+" – "+(l.end==Integer.MAX_VALUE?"End":time(l.end));
            button(content,note,false,()->{d.dismiss();editLayer(k);});
        }
        int slot=free;
        if(slot>=0)button(content,"＋   Add image",true,()->{d.dismiss();editLayer(slot);});
        label(content,"Video overlay is experimental. It loops silently from the start of the project.",13,56);
        d.show();
    }
    static boolean startsOnVideo(Draft d){
        if(d.cursor>=d.timeline.total && d.span(null)>d.timeline.total)return false;
        Timeline.Clip c=d.timeline.clips.get(d.timeline.index(d.cursor));
        return !c.photo() && !c.fast();
    }
    void open(Draft d){open(d,new Journal());}
    void open(Draft d,Journal session){
        long opened=Diagnostics.now();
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
        stage=new Stage(this);
        strip=new Filmstrip(this);
        strip.layers=stage.layers;
        clockSecond=-1;studio=new Studio(this);studio.gestures();stage.guides=enabled("Alignment guides");theme();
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
        player=Tone.player(this,draft.originalFilter);
        player.setVolume(originalVolume/100f);
        player.setVideoTextureView(stage.texture);
        ExoPlayer openedPlayer=player;
        Timeline openingTimeline=d.timeline;
        boolean measureVideo=startsOnVideo(d);
        player.addListener(new Player.Listener(){
            boolean measured;
            @Override public void onRenderedFirstFrame(){if(!measured){
                    measured=true;
                    if(measureVideo && player==openedPlayer && draft==d && d.timeline==openingTimeline)
                        Diagnostics.end("Editor open to first video frame",opened);
                }}
            @Override public void onVideoSizeChanged(VideoSize s){
                if(s.width>0 && s.height>0 && s.pixelWidthHeightRatio>0 && stage!=null){stage.videoAspect=s.width*s.pixelWidthHeightRatio/s.height;stage.requestLayout();}
            }
            @Override public void onPlaybackStateChanged(int state){
                if(state==Player.STATE_ENDED && player!=null){if(auditionEnd>=0)endAudition();else{pause();seek(0);}}
            }
            @Override public void onIsPlayingChanged(boolean playing){sync(true);}
            @Override public void onMediaItemTransition(MediaItem item,int reason){
                if(player!=null && draft!=null && player.isPlaying())showTime(position());
            }
            @Override public void onPlayerError(PlaybackException e){
                pause();toast("A clip cannot play. Check the original file or remove it in Edit.");
            }
        });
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
    int clockSecond=-1,clockDuration;
    boolean sampling;int sampleAt=-1;
    void showTime(int p){
        if(clockSecond!=p/1000 || clockDuration!=duration){
        clockSecond=p/1000;clockDuration=duration;
        String readout=String.format(Locale.US,"%02d:%02d / %02d:%02d",p/60000,p/1000%60,duration/60000,duration/1000%60);
        if(!readout.contentEquals(clock.getText())){
            clock.setText(readout);
            clock.setContentDescription(readout+" • Fine seek");
        }
        }
        Timeline t=draft.timeline;
        int i=t.index(p);
        boolean tail=duration>t.total&&p>=t.total;
        // Clip tools use the playhead, so their highlight must follow it too.
        if(strip.selectedClip>=0)strip.selectedClip=tail?-1:i;
        stage.mainVisible(!tail);
        if(tail){
            stage.clip=null;stage.still.setTag(null);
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
        if(newClip || clip.look.entrance!=0)stage.entrance(clip.look,p-t.offsets[i],clip.length);
        float opacity=clip.opacity(p-t.offsets[i]);
        stage.texture.setAlpha(opacity);stage.still.setAlpha(opacity);
        float volume=solo!=null || clip.mute || clip.fast()?0:opacity*originalVolume/100f;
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
                    try{b=MotionTools.frame(this,clip,src,960);}catch(Exception ignored){}
                    Bitmap frame=b;
                    main.post(()->{
                        sampling=false;
                        if(stage==null||draft==null||stage.clip==null||!stage.clip.fast())return;
                        if(still.getTag()==clip&&frame!=null)still.setImageBitmap(frame);
                        if(!player.getPlayWhenReady()&&(stage.clip!=clip||draft.timeline.sourceTime(strip.getProgress())!=src))
                            showTime(strip.getProgress());
                    });
                });
            }
        }else if(!clip.photo()){still.setVisibility(View.GONE);still.setTag(null);}
        else if(!clip.uri.equals(still.getTag())){
            still.setTag(clip.uri);still.setImageDrawable(null);still.setVisibility(View.VISIBLE);
            io.execute(()->{
                try{
                    Bitmap b=Photos.read(this,Uri.parse(clip.uri),1920);
                    main.post(()->{if(clip.uri.equals(still.getTag()))still.setImageBitmap(b);});
                }catch(Exception ex){main.post(()->{if(clip.uri.equals(still.getTag()))toast("Photo unavailable");});}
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
    void seek(int p){
        Timeline t=draft.timeline;
        p=Math.min(duration,Math.max(0,p));
        int i=t.index(p);
        if(p>=t.total&&duration>t.total)player.seekTo(t.clips.size(),p-t.total);
        else player.seekTo(i,t.clips.get(i).fast()?p-t.offsets[i]:t.sourceTime(p)-t.clips.get(i).from);
        strip.setProgress(p);
        showTime(p);
        if(music!=null)music.seekTo(LayoutMath.musicTime(p,0,music.getDuration()));
        if(pip!=null)pip.seekTo(LayoutMath.musicTime(p,0,pip.getDuration()));
    }
    int position(){
        Timeline t=draft.timeline;
        if(player.getCurrentMediaItemIndex()>=t.clips.size())return (int)Math.min(duration,t.total+player.getCurrentPosition());
        int i=Math.max(0,Math.min(t.clips.size()-1,player.getCurrentMediaItemIndex()));
        int ms=(int)player.getCurrentPosition();
        return t.offsets[i]+(t.clips.get(i).fast()?ms:t.clips.get(i).local(ms));
    }
    void sync(boolean force){
        if(player==null || previewStopped)return;
        int now=position();
        for(Sound sound:draft.sounds){
            if(solo!=null && solo!=sound)sound.pause();else sound.follow(this,now,force);
        }
        if(solo==null)follow(music,force);else if(music!=null)music.pause();
        follow(pip,force);
    }
    void follow(ExoPlayer side,boolean force){
        if(side==null)return;
        if(!player.isPlaying()){side.pause();return;}
        long pos=LayoutMath.musicTime(position(),0,side.getDuration());
        AudioSync.follow(side,pos,side.getDuration(),force);
    }
    void setupPip(Layer layer){
        if(pip!=null)pip.release();
        stage.layers[2]=layer;
        stage.refresh();
        pip=new ExoPlayer.Builder(this).build();
        pip.setVolume(0);
        pip.setRepeatMode(Player.REPEAT_MODE_ONE);
        pip.setVideoTextureView(stage.inset);
        ExoPlayer overlayPlayer=pip;
        pip.addListener(new Player.Listener(){
            @Override public void onPlayerError(PlaybackException e){
                if(pip==overlayPlayer)toast("Video overlay unavailable. Try a smaller video.");
            }
        });
        pip.setMediaItem(MediaItem.fromUri(Uri.parse(draft.pip)));
        pip.prepare();
        pip.addListener(new Player.Listener(){
            boolean aligned;
            @Override public void onPlaybackStateChanged(int state){
                if(!aligned && pip==overlayPlayer && state==Player.STATE_READY){
                    aligned=true;
                    pip.seekTo(LayoutMath.musicTime(strip.getProgress(),0,pip.getDuration()));
                }
            }
        });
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
        if(strip.getProgress()>=duration) seek(0);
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
            int p=position();
            if(auditionEnd>=0 && p>=auditionEnd){endAudition();return;}
            if(p>=duration){pause();seek(0);return;}
            strip.setProgress(p);
            showTime(p);
            sync(false);
            main.postDelayed(this,solo==null?32:16);
        }
    };
    void pause(){
        auditionEnd=-1;
        if(solo!=null){
            solo=null;
            if(player!=null && stage!=null)showTime(strip.getProgress());
        }
        if(strip!=null){strip.stopGlide();strip.invalidate();}
        main.removeCallbacks(tick);
        if(player!=null){player.pause();studio.playing(false);}
        if(draft!=null)for(Sound s:draft.sounds)s.pause();
        if(music!=null)music.pause();
        if(pip!=null)pip.pause();
    }
    void removeMusic(){
        if(wave!=null){wave.stopped=true;wave=null;}
        if(strip!=null){strip.wave=null;strip.invalidate();}
        if(music!=null)music.release();
        music=null;
        song=null;
        if(draft!=null)draft.musicSpan=0;
    }
    void closePlayers(){
        pause();
        int savedMusic=draft==null?0:draft.musicSpan;
        removeMusic();
        if(draft!=null)draft.musicSpan=savedMusic;
        if(draft!=null)for(Sound s:draft.sounds)s.release();
        loading.clear();imagePending=false;
        if(pip!=null){pip.release();pip=null;}
        if(player!=null)player.release();
        player=null;
        if(strip!=null){strip.stopped=true;strip.stopGlide();}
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
        control.setProgressTintList(ColorStateList.valueOf(Bloom.PINK));
        control.setThumbTintList(ColorStateList.valueOf(Bloom.PINK));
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
        bar.setIndeterminateTintList(ColorStateList.valueOf(Bloom.PINK));
        bar.setProgressTintList(ColorStateList.valueOf(Bloom.PINK));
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
        removeMusic();
        if(!imported)draft.musicSpan=previous;
        song=uri;
        music=Tone.player(this,draft.musicFilter);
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
    void audioPanel(){
        pause();
        LinearLayout content=column();
        Dialog d=panel("Audio mix",content);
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
                    draft.sounds.add(s);removeMusic();d.dismiss();update();
                });
        }
        button(content,song==null?"＋   Loop music":"Replace loop",false,()->{d.dismiss();pick(MUSIC);});
        if(song!=null)button(content,"Remove audio",false,()->{removeMusic();update();d.dismiss();});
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
                    if(restore)stage.layers[slot].restore(draft.layers[slot]);
                    else if(slot>=4)stage.layers[slot].start=Math.min(duration-1,strip.getProgress());
                    update();
                    if(!restore)toast("Drag to move • Tap Overlay for size and opacity");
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
        Runnable replace=()->{if(Layer.text(index)){textSlot=index;studio.compose();}else if(index==3)stickers();else pick(index==0?IMAGE:index==2?PIP:20+index);};
        if(l==null){replace.run();return;}
        LinearLayout content=column();
        Dialog d=panel(Layer.text(index)?"Text layer":index==2?"Video overlay":index==3?"Sticker":"Image overlay",content);
        button(content,l.hidden?"Show layer":"Hide layer",l.hidden,()->{l.hidden=!l.hidden;d.dismiss();update();});
        if(l.locked){
            label(content,"Locked against changes in the preview and timeline.",15,52);
            button(content,"Unlock layer",true,()->{l.locked=false;d.dismiss();update();});
            d.show();return;
        }
        button(content,"Lock position and timing",false,()->{l.locked=true;d.dismiss();});
        slider(content,"Size",Math.round(l.size*100),5,v->{l.size=v/100f;stage.refresh();});
        slider(content,"Rotation",Math.round(((l.angle%360+360)%360)/3.6f),0,v->{l.angle=v*3.6f;stage.refresh();});
        if(Layer.text(index))button(content,"Typography and fades",false,()->{d.dismiss();replace.run();});
        slider(content,"Opacity",Math.round(l.alpha*100),1,v->{l.alpha=v/100f;stage.refresh();});
        int at=strip.getProgress();
        label(content,"Playhead   "+time(at),13,34);
        LinearLayout timing=row(content);
        button(timing,"Start here",false,()->{
            if(at>=Math.min(duration,l.end)){toast("Choose an earlier start.");return;}
            l.start=at;d.dismiss();
        });
        button(timing,"End here",false,()->{
            if(at<=l.start){toast("Choose a later end.");return;}
            l.end=at;d.dismiss();
        });
        button(content,"Show for entire project",false,()->{l.start=0;l.end=Integer.MAX_VALUE;d.dismiss();});
        button(content,Layer.text(index)?"Edit title":"Replace",true,()->{d.dismiss();replace.run();});
        LinearLayout pair=row(content);
        button(pair,"Center",false,()->{l.x=l.y=.5f;d.dismiss();});
        button(pair,"Remove",false,()->{
            stage.layers[index]=null;
            if(index==1)title="";
            if(index==3)draft.sticker="";
            if(Layer.picture(index) || Layer.text(index))draft.content(index,"");
            if(index==2){draft.pip="";if(pip!=null)pip.release();pip=null;}
            d.dismiss();
        });
        d.setOnDismissListener(x->{if(stage!=null)update();});
        d.show();
    }
    void export(boolean photo){
        pause();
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
            if(active==null)return;
            transformer=null;
            active.cancel();
            finishJob("Export cancelled.");
        });
        if(photo)cancelExport.setVisibility(View.GONE);
        busy.show();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try {
            temp=File.createTempFile("dahlia-",photo?".jpg":".mp4",getCacheDir());
            if(photo){publish(true);return;}
            // Release scarce hardware decoders while the export is running.
            previewStopped=true;
            player.stop();
            for(Sound s:draft.sounds)s.release();
            if(pip!=null)pip.stop();
            if(music!=null)music.stop();
            if(wave!=null && strip.wave==null)wave.stopped=true;
            Composition project=Render.project(draft,stage.layers,song,originalVolume,musicVolume);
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
                        finishJob("Export failed • "+e.getErrorCodeName());
                    }
                }).build();
            transformer.start(project,temp.getAbsolutePath());
            main.post(progress);
        } catch(Exception e){
            android.util.Log.e("Dahlia","Start",e);
            finishJob("Cannot start export. Check free space and media.");
        }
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
        File file=temp;
        int p=Math.min(strip.getProgress(),duration-1);
        Layer[] layers=stage.layers.clone();
        Draft current=draft;
        io.execute(()->{
            try{
                if(photo)Render.cover(this,current,p,layers,file);
                Render.publish(this,file,photo);
                main.post(()->{Diagnostics.end(photo?"Save thumbnail":"Export and save video",exportStarted);finishJob(photo?"Saved to Pictures / Dahlia":"Saved to Movies / Dahlia");});
            } catch(Exception e){
                android.util.Log.e("Dahlia","Save",e);
                main.post(()->finishJob("Could not save. Check storage and source."));
            } finally {file.delete();}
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
            if(pip!=null)pip.prepare();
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
        persist();prefs().edit().remove("active").apply();home();
    }
    @Override public void onBackPressed(){
        if(player==null)super.onBackPressed();else if(studio.composer!=null)studio.finishText(false);else if(studio.expanded)studio.toggleFull();else if(busy==null)leave();
    }
    Benchmark benchmark;
    @Override protected void onPause(){if(benchmark!=null)benchmark.cancel();if(shelf!=null)shelf.stopPlayer();pause();persist();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(draft!=null)state.putString("draft",draft.id);
    }
    @Override protected void onDestroy(){
        if(transformer!=null){
            Transformer active=transformer;transformer=null;
            active.cancel();
            if(temp!=null)temp.delete();
        }
        if(busy!=null)busy.dismiss();
        if(shelf!=null)shelf.page.d.dismiss();
        closePlayers();
        main.removeCallbacksAndMessages(null);
        io.shutdown();
        super.onDestroy();
    }
}
