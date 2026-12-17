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
    final double[][] samples=new double[5][3];
    Benchmark(PreferencesPage p){page=p;e=p.e;}

    void show(){
        page.page("Diagnostics",page::main);
        page.link("Session diagnostics","Launch, load times, memory and battery",()->Diagnostics.show(page));
        page.content.addView(new Bloom(e,true),e.dp(70),e.dp(70));
        page.label(page.content,"Dahlia Bloom",28,e.palette.text,900);
        page.note("Play a silent six-second sample, then export it with a title at 720p. Bloom uses a temporary file and leaves your projects alone.");
        page.section("Before you start");
        page.note("Let your phone cool down, close other apps and keep Dahlia open. Use the same power settings for comparisons.");
        page.space(12);
        e.button(page.content,"Run benchmark",true,()->start(1));
        e.button(page.content,"Run 3 times · median",false,()->start(3));
        String last=e.prefs().getString(LAST,"");
        if(!last.isEmpty())page.link("Last result","View, share or send to Greenhouse",()->results(last));
        page.note("Results stay on this phone unless you choose to share them.");
    }
    static Draft project(){
        Draft d=new Draft();d.width=1280;d.height=720;d.fps=30;
        d.timeline=new Timeline(java.util.Collections.singletonList(new Timeline.Clip(SAMPLE,0,6000,"video/mp4")));
        return d;
    }
    static Composition composition(){
        Layer[] layers=new Layer[Layer.COUNT];
        layers[1]=Layer.title("Dahlia Bloom");layers[1].y=.75f;layers[1].size=.4f;
        return Render.project(project(),layers,null,100,0);
    }
    void start(int count){
        if(e.benchmark!=null)return;
        if(e.getCacheDir().getUsableSpace()<64L*1024*1024){e.toast("Free at least 64 MB to run Bloom.");return;}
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
        page.note("Bloom 1   ·   1280 × 720   ·   30 fps   ·   H.264");
        ui.post(monitor);ui.post(this::play);
    }
    boolean active(int id){return e.benchmark==this&&token==id;}
    void play(){
        int id=++token;
        first=0;started=SystemClock.elapsedRealtime();
        preview.setVisibility(View.VISIBLE);
        try{
            player=new ExoPlayer.Builder(e).build();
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
            player.setMediaItem(MediaItem.fromUri(Uri.parse(SAMPLE)));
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
            Composition edit=composition();
            writer=new Transformer.Builder(e).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(new Transformer.Listener(){
                    @Override public void onCompleted(Composition c,ExportResult result){
                        if(!active(id))return;
                        writer=null;
                        if(result.videoFrameCount<=0||temp.length()==0||result.durationMs<5700||result.durationMs>6300){
                            fail("The sample export was incomplete.");return;
                        }
                        samples[3][round]=SystemClock.elapsedRealtime()-started;
                        samples[4][round]=temp.length();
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
            peak=Math.max(peak,rss());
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
        return String.format(Locale.US,"Dahlia Bloom 1 · %s\n%s %s · Android %s\nRAM %.1f GiB · %.1f GiB available at finish\n720p30 · 6 s · AVC · %s\n\nPreview %.1f fps · %.0f dropped frames\nFirst frame %.0f ms\nTitle export %.2f s · %.2f MiB\nPeak sampled app RAM %s",
            page.version(),Build.MANUFACTURER,Build.MODEL,Build.VERSION.RELEASE,ram.totalMem/1073741824d,ram.availMem/1073741824d,
            runs==3?"median of 3":"single run",median(samples[0],runs),median(samples[1],runs),median(samples[2],runs),
            median(samples[3],runs)/1000,median(samples[4],runs)/1048576,peak>0?Math.round(peak/1024d)+" MiB":"unavailable");
    }
    void complete(){
        String report=report();stop();e.prefs().edit().putString(LAST,report).apply();results(report);
    }
    void results(String report){
        page.page("Bloom results",this::show);
        page.content.addView(new Bloom(e,true),e.dp(86),e.dp(86));
        page.label(page.content,report,17,e.palette.text,700).setTextIsSelectable(true);
        page.note("Preview counts frames rendered by the decoder. RAM samples cover the entire app. Results vary with temperature and other apps.");
        page.space(8);
        e.button(page.content,"Share results",true,()->{
            Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report);
            e.startActivity(Intent.createChooser(send,"Share Bloom results"));
        });
        e.button(page.content,"Review for Greenhouse",false,()->{
            Feedback form=new Feedback(page,false);form.showReport(report);
        });
        e.button(page.content,"Clear result",false,()->{e.prefs().edit().remove(LAST).apply();show();});
    }
    void clean(){if(temp!=null){temp.delete();temp=null;}}
    void stop(){
        if(e.benchmark!=this)return;
        ++token;e.benchmark=null;ui.removeCallbacksAndMessages(null);
        page.d.setOnDismissListener(null);page.frame.setKeepScreenOn(false);
        if(player!=null){player.release();player=null;}
        if(writer!=null){writer.cancel();writer=null;}
        clean();
    }
    void cancel(){stop();if(page.d.isShowing()&&!e.isFinishing())show();}
    void fail(String message){stop();show();status=page.label(page.content,message,16,e.palette.accent,750);e.toast(message);}
}
