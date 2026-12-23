package dev.dahlia.editor;

import android.app.ActivityManager;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.transformer.*;
import java.io.*;
import java.util.Arrays;
import java.util.Locale;

/** Local workload, isolated from the editor's players, draft store and gallery. */
final class Benchmark {
    static final String SAMPLE="android.resource://dev.dahlia.editor/raw/bloom_sample";
    static final String LAST="bloom.result.1";
    final PreferencesPage page;
    final Editor e;
    final Handler ui=new Handler(Looper.getMainLooper());
    TextView status;
    TextureView preview;
    Bloom flower;
    ProgressBar progress;
    ExoPlayer player;
    Transformer writer;
    File temp;
    int round,runs,token;
    long started,first,peak;
    BloomStats stats;
    final double[][] samples=new double[5][BloomStats.STRESS];
    Benchmark(PreferencesPage p){page=p;e=p.e;}

    final boolean[] supported=BloomQuality.supported();
    int selected=BloomQuality.BASE,current=selected;
    BloomQuality quality=new BloomQuality(selected);
    File pattern,source;
    boolean preparing,ladder;
    StringBuilder steps=new StringBuilder();
    String best="";
    TextView qualityView;
    void choose(){
        page.page("Test quality",this::show);
        page.note("Dimmed combinations lack advertised hardware AVC support. 720p30 uses the original Bloom clip. Other modes generate a moving pattern locally.");
        for(int row=0;row<5;row++){
            page.section(row==4?"4K · 2160p":BloomQuality.HEIGHT[row]+"p");
            LinearLayout line=e.row(page.content);
            for(int j=0;j<3;j++){
                int i=row*3+j;
                TextView v=e.button(line,BloomQuality.RATE[j]+" fps",i==selected,()->{selected=i;show();});
                LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)v.getLayoutParams();
                lp.width=0;lp.weight=1;
                enable(v,supported[i]);
            }
        }
    }
    static void enable(TextView v,boolean ok){v.setEnabled(ok);v.setAlpha(ok?1f:.35f);}
    void begin(boolean progressive,int n){
        if(e.benchmark!=null)return;
        ladder=progressive;
        current=ladder?BloomQuality.next(supported,-1,selected%3):selected;
        if(current<0||!supported[current])return;
        best="";steps.setLength(0);
        start(n);
    }
    String uri(){return source==null?SAMPLE:Uri.fromFile(source).toString();}
    void clearSample(){
        if(pattern!=null){pattern.delete();pattern=null;}
        if(source!=null){source.delete();source=null;}
        preparing=false;
    }
    void prepare(){
        if(e.benchmark!=this)return;
        quality=new BloomQuality(current);
        qualityView.setText((ladder?"Progressive · ":"")+quality.label()+" · AVC");
        if(stats.power().getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE){fail("Stopped for heat.");return;}
        if(current==BloomQuality.BASE){play();return;}
        if(e.getCacheDir().getUsableSpace()<(quality.height>=1440?256L:96L)*1048576){
            fail("Insufficient storage for "+quality.label());return;
        }
        int id=++token;
        preparing=true;
        status.setText("Generating sample…");
        try{
            pattern=File.createTempFile("bloom-", ".png",e.getCacheDir());
            source=File.createTempFile("bloom-", ".mp4",e.getCacheDir());
            EditedMediaItem item=quality.sample(pattern);
            writer=new Transformer.Builder(e).setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(new Transformer.Listener(){
                    @Override public void onCompleted(Composition c,ExportResult r){
                        if(!active(id))return;
                        writer=null;preparing=false;
                        if(!quality.matches(r)){fail("Phone changed the sample format at "+quality.label());return;}
                        stats=new BloomStats(e);
                        ui.post(()->{if(active(id))play();});
                    }
                    @Override public void onError(Composition c,ExportResult r,ExportException error){
                        if(active(id)){writer=null;fail("Sample failed · "+error.getErrorCodeName());}
                    }
                }).build();
            started=SystemClock.elapsedRealtime();
            writer.start(item,source.getAbsolutePath());
        }catch(Exception error){fail("Could not generate "+quality.label());}
    }

    void show(){
        if(!supported[selected])for(int i=0;i<15;i++)if(supported[i]){selected=i;break;}
        page.page("Diagnostics",page::main);
        page.link("Session diagnostics","Launch, load times, memory and battery",()->Diagnostics.show(page));
        page.content.addView(new Bloom(e,true),e.dp(70),e.dp(70));
        page.label(page.content,"Dahlia Bloom",28,e.palette.text,900);
        page.note("Play a silent six-second sample, then export it with a title at your selected quality. Bloom uses a temporary file and leaves your projects alone.");
        page.link("Test quality",supported[selected]?new BloomQuality(selected).label():"No compatible hardware reported",this::choose);
        page.section("Before you start");
        page.note("Let your phone cool down, close other apps and keep Dahlia open. Use the same power settings for comparisons.");
        page.space(12);
        enable(e.button(page.content,"Run benchmark",true,()->begin(false,1)),supported[selected]);
        enable(e.button(page.content,"Run 3 times · median",false,()->begin(false,3)),supported[selected]);
        page.section("Stress test");
        page.note("Nine consecutive runs. Keep the phone uncovered. Bloom stops at severe thermal status. Cancel anytime.");
        enable(e.button(page.content,"Run stress test · 9 passes",false,()->begin(false,BloomStats.STRESS)),supported[selected]);
        page.section("This session");
        page.note(Diagnostics.timings());
        page.section("Progressive test");
        page.note("One pass per supported resolution, 480p through 4K. Select the frame rate in Test quality.");
        enable(e.button(page.content,"Progressive · "+BloomQuality.RATE[selected%3]+" fps",false,()->begin(true,1)),supported[selected]);
        String last=e.prefs().getString(LAST,"");
        if(!last.isEmpty())page.link("Last result","View, share or send to Greenhouse",()->results(last));
        if(!last.isEmpty())page.link("Run history","Last 10 completed sessions on this device",this::history);
        page.note("Results stay on this phone unless you choose to share them.");
    }
    static Draft project(){
        Draft d=new Draft();d.width=1280;d.height=720;d.fps=30;
        d.timeline=new Timeline(java.util.Collections.singletonList(new Timeline.Clip(SAMPLE,0,6000,"video/mp4")));
        return d;
    }
    static Composition composition(){
        return composition(project());
    }
    static Composition composition(Draft d){
        Layer[] layers=new Layer[Layer.COUNT];
        layers[1]=Layer.title("Dahlia Bloom");layers[1].y=.75f;layers[1].size=.4f;
        return Render.project(d,layers,null,100,0);
    }
    void start(int count){
        if(e.benchmark!=null)return;
        if(e.getCacheDir().getUsableSpace()<64L*1024*1024){e.toast("Free at least 64 MB to run Bloom.");return;}
        stats=new BloomStats(e);
        if(stats.hottest>=PowerManager.THERMAL_STATUS_SEVERE){e.toast("Let your phone cool before running Bloom.");return;}
        e.benchmark=this;runs=count;round=0;peak=0;
        page.page("Dahlia Bloom",this::cancel);
        page.d.setOnDismissListener(dialog->stop());
        page.frame.setKeepScreenOn(true);
        flower=new Bloom(e,true);page.content.addView(flower,e.dp(88),e.dp(88));
        status=page.label(page.content,"Preparing sample…",19,e.palette.text,800);
        progress=new ProgressBar(e,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);page.content.addView(progress,-1,e.dp(16));
        e.button(page.content,"Cancel",false,this::cancel);
        FrameLayout frame=new FrameLayout(e);frame.setBackgroundColor(Color.BLACK);
        preview=new TextureView(e);frame.addView(preview,-1,-1);
        frame.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l>0&&b-t!=(r-l)*9/16){v.getLayoutParams().height=(r-l)*9/16;v.requestLayout();}
        });
        page.content.addView(frame,-1,e.dp(170));
        qualityView=page.label(page.content,"",16,e.palette.text,700);
        ui.post(this::prepare);ui.post(monitor);
    }
    boolean active(int id){return e.benchmark==this&&token==id;}
    void play(){
        if(stats.power().getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE){fail("Stopped for heat.");return;}
        int id=++token;
        first=0;started=SystemClock.elapsedRealtime();
        preview.setVisibility(View.VISIBLE);
        try{
            player=new ExoPlayer.Builder(e).build();
            BloomStats.Pacing pacing=stats.pacing[round];
            player.setVideoFrameMetadataListener((pts,release,format,media)->pacing.frame(release));
            player.addAnalyticsListener(new androidx.media3.exoplayer.analytics.AnalyticsListener(){
                @Override public void onVideoDecoderInitialized(EventTime event,String name,long timestamp,long duration){
                    if(active(id))stats.codecs.add("Preview · "+name);
                }
            });
            player.setVolume(0);player.setVideoTextureView(preview);
            player.addListener(new Player.Listener(){
                @Override public void onRenderedFirstFrame(){
                    if(active(id)&&first==0)first=SystemClock.elapsedRealtime();
                }
                @Override public void onPlayerError(PlaybackException error){
                    if(active(id))fail("Preview failed · "+error.getErrorCodeName());
                }
                @Override public void onPlaybackStateChanged(int state){
                    if(state==Player.STATE_ENDED&&active(id))ui.post(()->{if(active(id))finishPreview();});
                }
            });
            player.setMediaItem(MediaItem.fromUri(Uri.parse(uri())));
            player.prepare();player.play();
        }catch(RuntimeException error){fail("Could not start the preview.");}
    }
    void finishPreview(){
        long now=SystemClock.elapsedRealtime();
        DecoderCounters counters=player.getVideoDecoderCounters();
        if(first==0||now<=first||counters==null){fail("No video measurements available.");return;}
        counters.ensureUpdated();
        if(counters.renderedOutputBufferCount<=0){fail("No frames rendered.");return;}
        samples[0][round]=1000d*counters.renderedOutputBufferCount/(now-first);
        samples[1][round]=counters.droppedBufferCount;
        samples[2][round]=first-started;
        int id=++token;
        player.release();player=null;preview.setVisibility(View.GONE);
        try{
            temp=File.createTempFile("bloom-", ".mp4",e.getCacheDir());
            Draft d=project();
            d.width=quality.width;d.height=quality.height;d.fps=quality.fps;
            d.timeline=new Timeline(java.util.Collections.singletonList(new Timeline.Clip(uri(),0,6000,"video/mp4")));
            Composition edit=composition(d);
            writer=new Transformer.Builder(e).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(new Transformer.Listener(){
                    @Override public void onCompleted(Composition c,ExportResult result){
                        if(!active(id))return;
                        writer=null;
                        if(!quality.matches(result)||temp.length()==0){
                            fail("Export incomplete or quality changed. Try a lower setting.");return;
                        }
                        samples[3][round]=SystemClock.elapsedRealtime()-started;
                        samples[4][round]=temp.length();
                        stats.frames[round]=result.videoFrameCount;
                        stats.durations[round]=result.durationMs;
                        stats.codecs.add("Encoder · "+(result.videoEncoderName==null?"unknown":result.videoEncoderName));
                        stats.track(round,rss());
                        peak=Math.max(peak,stats.ram[round]);
                        if(stats.hottest>=PowerManager.THERMAL_STATUS_SEVERE){fail("Stopped for heat.");return;}
                        clean();
                        if(++round<runs)ui.post(()->{if(active(id))play();});
                        else complete();
                    }
                    @Override public void onError(Composition c,ExportResult result,ExportException error){
                        if(active(id)){writer=null;fail("Export failed · "+error.getErrorCodeName());}
                    }
                }).build();
            started=SystemClock.elapsedRealtime();writer.start(edit,temp.getAbsolutePath());
        }catch(Exception error){fail("Could not start the sample export.");}
    }
    final Runnable monitor=new Runnable(){
        public void run(){
            if(e.benchmark!=Benchmark.this)return;
            long elapsed=SystemClock.elapsedRealtime()-started;
            if((writer!=null||player!=null)&&elapsed>(writer!=null?120000:30000)){fail("Benchmark timed out.");return;}
            long memory=rss();
            if(preparing){
                if(stats.power().getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE){fail("Stopped for heat.");return;}
                progress.setProgress(0);
                ui.postDelayed(this,400);return;
            }
            if(round>=runs)return;
            stats.track(round,memory);
            peak=Math.max(peak,memory);
            stats.sample(memory,writer!=null);
            if(stats.hottest>=PowerManager.THERMAL_STATUS_SEVERE){fail("Bloom stopped for heat. Let your phone cool.");return;}
            int part=0;
            if(player!=null)part=(int)Math.min(49,player.getCurrentPosition()/120);
            if(writer!=null){
                ProgressHolder holder=new ProgressHolder();
                part=50;
                if(writer.getProgress(holder)==Transformer.PROGRESS_STATE_AVAILABLE)part+=holder.progress/2;
            }
            int pct=(round*100+part)/runs;
            progress.setProgress(pct);
            flower.setScaleX(.45f+.0055f*pct);flower.setScaleY(flower.getScaleX());flower.setRotation(pct*.9f);
            status.setText((round+1)+" / "+runs+"    "+(writer!=null?"Exporting":"Playing sample")+"   "+pct+"%");
            ui.postDelayed(this,400);
        }
    };
    static long rss(){
        try(BufferedReader r=new BufferedReader(new FileReader("/proc/self/status"))){
            String line;
            while((line=r.readLine())!=null)if(line.startsWith("VmRSS:"))return Long.parseLong(line.trim().split("\\s+")[1]);
        }catch(Exception ignored){}
        return 0;
    }
    static double median(double[] all,int n){
        double[] v=Arrays.copyOf(all,n);Arrays.sort(v);return v[n/2];
    }
    String report(){
        ActivityManager.MemoryInfo ram=new ActivityManager.MemoryInfo();
        e.getSystemService(ActivityManager.class).getMemoryInfo(ram);
        return String.format(Locale.US,"Dahlia Bloom 1 · %s\n%s %s · Android %s\nRAM %.1f GiB · %.1f GiB available at finish\n%s · 6 s · AVC · %s\n\nPreview %.1f fps · %.0f dropped frames\nFirst frame %.0f ms\nTitle export %.2f s · %.2f MiB\nPeak sampled app RAM %s",
            page.version(),Build.MANUFACTURER,Build.MODEL,Build.VERSION.RELEASE,ram.totalMem/1073741824d,ram.availMem/1073741824d,
            quality.label(),runs==1?"single run":"median of "+runs,median(samples[0],runs),median(samples[1],runs),median(samples[2],runs),
            median(samples[3],runs)/1000,median(samples[4],runs)/1048576,peak>0?Math.round(peak/1024d)+" MiB":"unavailable")+(stats==null?"":stats.details(samples,runs));
    }
    void complete(){
        String report=report();
        boolean good=quality.smooth(median(samples[0],runs),median(samples[1],runs),median(samples[3],runs),stats==null?0:stats.hottest);
        if(good)best=quality.label();
        if(ladder){
            steps.append(String.format(Locale.US,"\n%s · %.1f fps · %.0f drops · %.2f s · %s · %s",quality.label(),samples[0][0],samples[1][0],samples[3][0]/1000,BloomStats.mib(stats.ram[0]),BloomStats.heat(stats.thermal[0])));
            int next=BloomQuality.next(supported,current,selected%3);
            if(next>=0){
                clearSample();current=next;round=0;peak=0;stats=new BloomStats(e);
                ui.post(this::prepare);return;
            }
            report+="\n\nProgressive · details above cover the final pass"+steps;
        }
        report+="\n\nEditing guide · "+(good||ladder&&!best.isEmpty()?best:"Try a lower setting");
        save(report);
    }
    void save(String report){
        stop();
        SharedPreferences.Editor edit=e.prefs().edit();
        for(int i=9;i>0;i--)edit.putString(key(i),e.prefs().getString(key(i-1),""));
        edit.putString(LAST,report+"\n\n"+java.text.DateFormat.getDateTimeInstance().format(new java.util.Date())).apply();
        results(e.prefs().getString(LAST,""));
    }
    static String key(int index){return index==0?LAST:LAST+"."+index;}
    void history(){
        page.page("Run history",this::show);
        for(int i=0;i<10;i++){
            String value=e.prefs().getString(key(i),"");
            if(value.isEmpty())break;
            int at=value.lastIndexOf("\n");
            String[] lines=value.split("\n");
            page.link(i==0?"Latest · "+lines[0]:lines[0],(value.endsWith("MiB")?"":value.substring(at+1)+"\n")+
                (lines.length>7?lines[5]+"\n"+lines[7]:"View result"),()->results(value));
        }
    }
    void remove(String report){
        SharedPreferences.Editor edit=e.prefs().edit();
        boolean found=false;
        for(int i=0;i<10;i++){
            if(report.equals(e.prefs().getString(key(i),"")))found=true;
            if(found){
                String next=e.prefs().getString(key(i+1),"");
                if(next.isEmpty())edit.remove(key(i));
                else edit.putString(key(i),next);
            }
        }
        edit.apply();show();
    }
    void results(String report){
        page.page("Bloom results",this::show);
        page.content.addView(new Bloom(e,true),e.dp(86),e.dp(86));
        page.label(page.content,report,17,e.palette.text,700).setTextIsSelectable(true);
        page.note("Preview counts frames rendered by the decoder. RAM samples cover the entire app. Frame gaps use scheduled decoder releases. CPU can exceed 100% across cores. Battery and thermal readings cover the device. RAM at finish can include caches.");
        page.note("Editing guide uses at least 90% of target fps, at most 1% drops, real-time export or faster and heat below Moderate. Complex edits may need lower settings.");
        page.space(8);
        e.button(page.content,"Share results",true,()->{
            Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report);
            e.startActivity(Intent.createChooser(send,"Share Bloom results"));
        });
        e.button(page.content,"Review for Greenhouse",false,()->{
            Feedback form=new Feedback(page,false);form.showReport(report);
        });
        e.button(page.content,"Clear result",false,()->remove(report));
    }
    void clean(){if(temp!=null){temp.delete();temp=null;}}
    void stop(){
        if(e.benchmark!=this)return;
        ++token;e.benchmark=null;ui.removeCallbacksAndMessages(null);
        page.d.setOnDismissListener(null);page.frame.setKeepScreenOn(false);
        if(player!=null){player.release();player=null;}
        if(writer!=null){writer.cancel();writer=null;}
        clean();clearSample();
    }
    void cancel(){stop();if(page.d.isShowing()&&!e.isFinishing())show();}
    void fail(String message){
        if(ladder&&steps.length()>0){
            save("Bloom progressive · "+page.version()+"\nStopped at "+quality.label()+" · "+message+"\nCompleted passes"+steps+
                "\nEditing guide · "+(best.isEmpty()?"Try a lower rate":best));return;
        }
        stop();show();status=page.label(page.content,message,16,e.palette.accent,750);e.toast(message);}
}
