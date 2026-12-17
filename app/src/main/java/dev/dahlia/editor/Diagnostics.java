package dev.dahlia.editor;

import android.app.ActivityManager;
import android.content.*;
import android.os.*;
import android.view.*;
import java.util.*;

final class Diagnostics {
    private static boolean launched;
    private static final Map<String,Stats> samples=new LinkedHashMap<>();
    static class Stats {
        long count,total,last,max;
        void add(long ms){count++; total+=ms; last=ms; max=Math.max(ms,max);}
        public String toString(){
            return last+" ms"+(count>1?" · avg "+Math.round((double)total/count)+" · max "+max+" · "+count+" runs":"");
        }
    }
    static long now(){return SystemClock.uptimeMillis();}
    static void end(String key,long start){
        long elapsed=now()-start;
        if(elapsed>=0)samples.computeIfAbsent(key,k->new Stats()).add(elapsed);
    }
    static void draw(View v,String key,long start){
        v.getViewTreeObserver().addOnDrawListener(new ViewTreeObserver.OnDrawListener(){
            boolean done;
            public void onDraw(){
                if(done)return;
                done=true;
                if(v.isShown())end(key,start);
                v.post(()->v.getViewTreeObserver().removeOnDrawListener(this));
            }
        });
        v.invalidate();
    }
    static void start(View root,long created){
        if(!launched){
            launched=true;
            draw(root,"Process start to first draw",android.os.Process.getStartUptimeMillis());
        }
        draw(root,"Activity creation to first draw",created);
    }
    static String timings(){
        StringBuilder out=new StringBuilder();
        samples.forEach((k,v)->out.append(k).append("\n").append(v).append("\n\n"));
        return out.length()==0?"No samples yet. Open a project or browse media.":out.toString().trim();
    }
    static String device(Editor e){
        ActivityManager am=e.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo mem=new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mem);
        PowerManager pm=e.getSystemService(PowerManager.class);
        Runtime rt=Runtime.getRuntime();
        String[] levels={"Normal","Light","Moderate","Severe","Critical","Emergency","Shutdown"};
        int heat=pm.getCurrentThermalStatus();
        int battery=e.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        long rss=Benchmark.rss();
        String apk=e.getApplicationInfo().sourceDir;
        return Build.MANUFACTURER+" "+Build.MODEL+" · Android "+Build.VERSION.RELEASE+
            "\n"+rt.availableProcessors()+" CPU threads · "+Math.round(e.getWindowManager().getDefaultDisplay().getRefreshRate())+" Hz"+
            "\nAvailable RAM "+mem.availMem/1048576+" of "+mem.totalMem/1048576+" MiB"+(mem.lowMemory?" · LOW":"")+
            "\nApp resident RAM "+(rss>0?rss/1024+" MiB":"unavailable")+
            "\nJava heap "+(rt.totalMemory()-rt.freeMemory())/1048576+" of "+rt.maxMemory()/1048576+" MiB"+
            "\nFree storage "+e.getFilesDir().getUsableSpace()/1048576+" MiB"+
            "\nBase APK "+(apk==null?"unavailable":new java.io.File(apk).length()/1024+" KiB")+
            "\nBattery "+(battery>=0&&battery<=100?battery+"%":"unknown")+" · Power saver "+(pm.isPowerSaveMode()?"on":"off")+
            "\nThermal status "+(heat>=0&&heat<levels.length?levels[heat]:"unknown");
    }
    static void show(PreferencesPage p){
        Editor e=p.e;
        p.page("Session diagnostics",()->new Benchmark(p).show());
        String times=timings(),info=device(e);
        p.note("Latest time in ms for each completed task this process. First draw measures when drawing begins, excluding time before process startup. A preloaded process can inflate launch time.");
        p.section("Launch & load times");p.note(times);
        p.section("Device now");p.note(info);
        String report="Dahlia "+p.version()+" · Session diagnostics\n"+times+"\n\n"+info;
        p.note("Only these readings and the app version are shared when you choose a destination.");
        e.button(p.content,"Refresh readings",true,()->show(p));
        e.button(p.content,"Share diagnostics",false,()->e.startActivity(Intent.createChooser(
            new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report),"Share diagnostics")));
        e.button(p.content,"Clear timings",false,()->{samples.clear();show(p);});
    }
}
