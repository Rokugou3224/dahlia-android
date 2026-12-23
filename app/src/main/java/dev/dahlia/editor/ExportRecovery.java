package dev.dahlia.editor;

import android.app.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.nio.file.*;

/** File extension changes only once the encoder has completed its MP4. */
final class ExportRecovery {
    static final Set<File> publishing=Collections.synchronizedSet(new HashSet<>());
    static Set<String> sources(Draft d,Layer[] live,int span){
        Set<String> refs=new LinkedHashSet<>();
        for(Timeline.Clip clip:d.timeline.clips)refs.add(clip.uri);
        for(int i:new int[]{0,4,6,2,Layer.SECOND}){
            if(live[i]!=null?live[i].hidden:d.layers[i]!=null&&d.layers[i].optBoolean("hidden"))continue;
            String ref=i==2?d.pip:i==Layer.SECOND?d.pip2:d.content(i);
            if(!ref.isEmpty())refs.add(ref);
        }
        if(d.music>0&&!d.audio.isEmpty())refs.add(d.audio);
        for(Sound sound:d.sounds)if(!sound.muted&&sound.volume>0&&sound.at<span)refs.add(sound.uri);
        return refs;
    }
    static android.content.SharedPreferences journal(android.content.Context c){
        return c.getSharedPreferences("export-recovery",0);
    }
    static void remember(android.content.Context c,File f){
        journal(c).edit().putBoolean(f.getName(),true).commit();
    }
    static void discardPending(android.content.Context c,File f){
        String uri=journal(c).getString("uri:"+f.getName(),null);
        if(uri!=null){
            android.net.Uri row=android.net.Uri.parse(uri);
            try{c.getContentResolver().delete(row,android.provider.MediaStore.MediaColumns.IS_PENDING+" = 1",null);}
            catch(RuntimeException ignored){}
        }
    }
    static void discardRecord(android.content.Context c,File f){
        journal(c).edit().remove(f.getName()).remove("uri:"+f.getName()).apply();
    }
    static File folder(android.content.Context c){return new File(c.getFilesDir(),"pending-exports");}
    static void cleanupInterrupted(android.content.Context c){
        File[] stale=folder(c).listFiles((dir,n)->n.startsWith("render-")&&n.endsWith(".part"));
        if(stale!=null)for(File file:stale)if(!journal(c).getBoolean(file.getName(),false)&&file.lastModified()<System.currentTimeMillis()-86400000L)file.delete();
    }
    static File begin(android.content.Context c)throws IOException{
        File dir=folder(c);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Storage unavailable");
        return File.createTempFile("render-",".part",dir);
    }
    static File complete(File part)throws IOException{
        if(part.length()==0)throw new IOException("Empty render");
        File ready=new File(part.getParentFile(),part.getName().replace(".part",".mp4"));
        Files.move(part.toPath(),ready.toPath(),StandardCopyOption.ATOMIC_MOVE);
        return ready;
    }
    static File[] pending(android.content.Context c){
        File[] files=folder(c).listFiles((dir,n)->n.startsWith("render-")&&(n.endsWith(".mp4")||n.endsWith(".part")&&journal(c).getBoolean(n,false)));
        return files==null?new File[0]:files;
    }
    static String guidance(String code,Exception error){
        String reason=(code+" "+error.getMessage()).toLowerCase(Locale.ROOT);
        if(reason.contains("overlay"))return "Wait for video overlays to load. Check their end times or replace an unreadable overlay.";
        if(reason.contains("storage")||reason.contains("enospc")||reason.contains("disk"))return "Free space for both the render and gallery copy, then retry.";
        if(error instanceof SecurityException||error instanceof FileNotFoundException||reason.contains("permission")||reason.contains("file_not_found"))
            return "Reconnect missing clips, audio and overlays or restore media access before retrying.";
        if(reason.contains("decod")||reason.contains("resource"))return "Close other video apps. Try hiding a video overlay or replacing the source with an AVC clip.";
        if(reason.contains("encod")||reason.contains("codec")||reason.contains("format"))return "Try 720p, 30 fps and a lower bitrate. This device may not support these settings.";
        return "Check that all media still plays. Try a lower resolution or frame rate.";
    }
    static void show(Editor e){
        if(e.isDestroyed()||e.isFinishing())return;
        LinearLayout page=e.column();Dialog d=e.panel("Completed renders",page);
        e.label(page,"Save to the gallery without rendering again. Free space first if saving failed.",15,80);
        for(File f:pending(e)){
            e.label(page,java.text.DateFormat.getDateTimeInstance().format(new Date(f.lastModified()))+" · "+Workspace.size(e,f.length()),14,48);
            e.button(page,"Retry gallery save",true,()->{
                if(!publishing.add(f)){e.toast("Already saving.");return;}
                d.dismiss();
                e.io.execute(()->{
                    boolean ok=false;
                    try{Render.publish(e.getApplicationContext(),f,false);ok=true;if(f.delete())discardRecord(e,f);}
                    catch(Exception ignored){}finally{publishing.remove(f);}
                    boolean saved=ok;
                    e.runOnUiThread(()->{
                        if(e.isDestroyed())return;
                        e.toast(saved?"Saved to Movies / Dahlia":"Save failed. The render is still available.");
                        if(e.library!=null)e.library.refreshPending();
                    });
                });
            });
            e.button(page,"Discard render",false,()->new AlertDialog.Builder(e)
                .setTitle("Delete this completed render?").setMessage("Your project stays on this device.")
                .setNegativeButton("Cancel",null).setPositiveButton("Discard",(v,w)->{
                    if(!publishing.add(f)){e.toast("Already saving.");return;}
                    try{discardPending(e,f);if(!f.delete())e.toast("Could not delete render.");else discardRecord(e,f);}finally{publishing.remove(f);}
                    d.dismiss();if(e.library!=null)e.library.refreshPending();
                }).show());
        }
        d.show();
    }
}
