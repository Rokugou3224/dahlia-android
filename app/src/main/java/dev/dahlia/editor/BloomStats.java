package dev.dahlia.editor;

import android.os.*;
import android.app.ActivityManager;
import java.util.*;

final class BloomStats {
    static final int STRESS=9;
    static final class Pacing {
        private long last;
        private final long[] gaps=new long[240];
        private int count;
        synchronized void frame(long ns){
            if(ns<=0||ns==Long.MAX_VALUE||ns<=last)return;
            if(last>0&&count<gaps.length)gaps[count++]=ns-last;
            last=ns;
        }
        synchronized double percentile(double p){
            if(count==0)return Double.NaN;
            long[] a=Arrays.copyOf(gaps,count);
            Arrays.sort(a);
            return a[(int)Math.ceil(count*p)-1]/1e6;
        }
    }
    final Editor e;
    final long start, cpu, base, free;
    final int battery,heat;
    final boolean saver;
    int hottest;
    long previewPeak, exportPeak, heap, nativeHeap, minFree;
    final Set<String> codecs=new LinkedHashSet<>();
    final Pacing[] pacing=new Pacing[STRESS];
    final long[] ram=new long[STRESS];
    final int[] thermal=new int[STRESS];
    void track(int i,long kb){
        ram[i]=Math.max(ram[i],kb);
        thermal[i]=Math.max(thermal[i],power().getCurrentThermalStatus());
        hottest=Math.max(hottest,thermal[i]);
    }
    final int[] frames=new int[STRESS];
    final long[] durations=new long[STRESS];
    BloomStats(Editor editor){
        e=editor;
        start=SystemClock.elapsedRealtime();
        cpu=android.os.Process.getElapsedCpuTime();
        base=Benchmark.rss();
        free=minFree=available();
        battery=charge();
        saver=power().isPowerSaveMode();
        hottest=heat=power().getCurrentThermalStatus();
        for(int i=0;i<STRESS;i++)pacing[i]=new Pacing();
    }
    PowerManager power(){return e.getSystemService(PowerManager.class);}
    long available(){
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
        e.getSystemService(ActivityManager.class).getMemoryInfo(info);
        return info.availMem;
    }
    int charge(){return e.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);}
    static String percent(int n){return n>=0&&n<=100?n+"%":"unknown";}
    static String heat(int n){
        String[] names={"Normal","Light","Moderate","Severe","Critical","Emergency","Shutdown"};
        return n>=0&&n<names.length?names[n]:"unknown";
    }
    void sample(long rss,boolean exporting){
        if(exporting)exportPeak=Math.max(exportPeak,rss);
        else previewPeak=Math.max(previewPeak,rss);
        Runtime rt=Runtime.getRuntime();
        heap=Math.max(heap,rt.totalMemory()-rt.freeMemory());
        nativeHeap=Math.max(nativeHeap,Debug.getNativeHeapAllocatedSize());
        minFree=Math.min(minFree,available());
        hottest=Math.max(hottest,power().getCurrentThermalStatus());
    }
    static String mib(long kb){return kb>0?Math.round(kb/1024d)+" MiB":"unavailable";}
    static String ms(double v){return Double.isNaN(v)?"n/a":String.format(Locale.US,"%.1f",v);}
    String details(double[][] rows,int n){
        long wall=Math.max(1,SystemClock.elapsedRealtime()-start);
        long cpuMs=android.os.Process.getElapsedCpuTime()-cpu;
        double[] p95=new double[n],speed=new double[n],fps=new double[n],rate=new double[n];
        double worst=0;
        StringBuilder rounds=new StringBuilder();
        for(int i=0;i<n;i++){
            double seconds=rows[3][i]/1000;
            p95[i]=pacing[i].percentile(.95);
            worst=Math.max(worst,pacing[i].percentile(1));
            speed[i]=durations[i]/1000d/seconds;
            fps[i]=frames[i]/seconds;
            rate[i]=rows[4][i]*.008/durations[i];
            rounds.append(String.format(Locale.US,"\n%d   %.1f fps · %.0f drops · %.2f s · %s · %s",i+1,rows[0][i],rows[1][i],seconds,mib(ram[i]),heat(thermal[i])));
        }
        return String.format(Locale.US,
            "\n\nFrame release targets\nP95 gap %s ms · worst %s ms\n\nExport\n%.2f× real time · %.1f fps\n%.2f Mbps including container\n%s\n\nResources · %.1f s\nApp CPU %.2f s · %.0f%% of one core\nRAM start %s · finish %s\nPreview peak %s · export peak %s\nHeap peaks · Java %d MiB · native %d MiB\nAvailable RAM start %d MiB · low %d MiB\nThermal %s → %s · peak %s\nBattery %s → %s · saver at start %s%s",
            ms(Benchmark.median(p95,n)),ms(worst),Benchmark.median(speed,n),Benchmark.median(fps,n),Benchmark.median(rate,n),
            String.join("\n",codecs),wall/1000d,cpuMs/1000d,100d*cpuMs/wall,mib(base),mib(Benchmark.rss()),
            mib(previewPeak),mib(exportPeak),heap/1048576,nativeHeap/1048576,free/1048576,minFree/1048576,
            heat(heat),heat(power().getCurrentThermalStatus()),heat(hottest),percent(battery),percent(charge()),saver?"on":"off",
            "\n\nRuns · preview, drops, export, peak RAM and heat"+rounds);
    }
}
