package dev.dahlia.editor;

import android.content.*;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** One process-wide disk queue, with immediate read-your-writes for the editor.
 * Generations are separate so a damaged current document can't destroy its backups. */
final class ProjectStore {
    private static ProjectStore instance;
    static synchronized ProjectStore get(Context c){
        Context app=c.getApplicationContext();
        if(instance==null||instance.app!=app)instance=new ProjectStore(app);
        return instance;
    }
    final Context app;
    final File root;
    final SharedPreferences old,prefs;
    final Map<String,String> live=new HashMap<>();
    final Map<String,Long> revisions=new HashMap<>();
    final Set<String> failed=new HashSet<>();
    final Handler ui=new Handler(Looper.getMainLooper());
    final ExecutorService disk=Executors.newSingleThreadExecutor();
    long next;
    interface Result {void done(boolean ok);}
    ProjectStore(Context c){
        app=c;root=new File(c.getFilesDir(),"projects-v2");
        old=c.getSharedPreferences("projects",0);prefs=c.getSharedPreferences("preferences",0);
        for(Map.Entry<String,?> entry:old.getAll().entrySet())
            if(entry.getValue() instanceof String)live.put(entry.getKey(),(String)entry.getValue());
        File[] dirs=root.listFiles();
        if(dirs!=null)for(File dir:dirs){
            if(!dir.isDirectory())continue;
            File[] files=generations(dir);
            if(files.length>0){
                String id=dir.getName();
                if(files[0].getName().equals("0000000000000000.json")&&live.containsKey(id))continue;
                live.put(id,read(files[0]));
            }
        }
        for(Map.Entry<String,String> item:new HashMap<>(live).entrySet()){
            String id=item.getKey(),json=item.getValue();
            if(old.contains(id)&&safe(id)&&valid(id,json))save(id,json,false,null);
        }
    }
    static boolean sameEdit(String x,String y){
        try{
            org.json.JSONObject a=new org.json.JSONObject(x),b=new org.json.JSONObject(y);
            for(String key:new String[]{"updated","cursor"}){a.remove(key);b.remove(key);}
            return a.toString().equals(b.toString());
        }catch(Exception ex){return false;}
    }
    static boolean valid(String id,String json){
        try{Draft.read(id,json);return true;}catch(Exception|StackOverflowError ex){return false;}
    }
    static boolean safe(String id){return id!=null&&id.matches("[A-Za-z0-9_-]{1,128}");}
    static String read(File file){
        try{return new String(Files.readAllBytes(file.toPath()),UTF_8);}catch(IOException e){return "";}
    }
    static File[] generations(File dir){
        File[] files=dir.listFiles((f,n)->n.matches("[0-9]{16}\\.json"));
        if(files==null)return new File[0];
        Arrays.sort(files,Collections.reverseOrder());return files;
    }
    synchronized Map<String,String> getAll(){return new HashMap<>(live);}
    synchronized String getString(String id,String fallback){return live.getOrDefault(id,fallback);}
    synchronized void encodingFailed(String id){
        revisions.put(id,++next);
        failed.add(id);
    }
    synchronized boolean dirty(String id){return failed.contains(id);}
    List<String> history(String id){
        ArrayList<String> result=new ArrayList<>();
        if(!safe(id))return result;
        File[] files=generations(new File(root,id));
        for(int i=1;i<files.length&&result.size()<3;i++){
            String json=read(files[i]);if(valid(id,json))result.add(json);
        }
        String legacy=prefs.getString("backup:"+id,null);
        if(legacy!=null&&result.size()<3&&!result.contains(legacy)&&valid(id,legacy))result.add(legacy);
        return result;
    }
    String backup(String id){List<String> list=history(id);return list.isEmpty()?null:list.get(0);}
    static void write(File dir,File dest,String json)throws IOException{
        File tmp=File.createTempFile("save-",".tmp",dir);
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(json.getBytes(UTF_8));out.getFD().sync();}
            if(!json.equals(read(tmp)))throw new IOException("Verification failed");
            Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{tmp.delete();}
    }
    void store(String id,String json,boolean edit)throws IOException{
        if(!safe(id)||!valid(id,json))throw new IOException("Invalid draft");
        File dir=new File(root,id);
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Project storage unavailable");
        File[] files=generations(dir);
        long generation=files.length==0?0:Long.parseLong(files[0].getName().substring(0,16));
        String previous=prefs.getString("backup:"+id,null);
        if(files.length==0&&previous!=null&&valid(id,previous)){
            write(dir,new File(dir,"0000000000000000.json"),previous);
        }
        File dest=generation==0||files.length==0||edit?new File(dir,String.format(Locale.ROOT,"%016d.json",generation+1)):files[0];
        write(dir,dest,json);
        if(!json.equals(read(dest)))throw new IOException("Verification failed");
        files=generations(dir);
        for(int i=4;i<files.length;i++)files[i].delete();
        if(old.contains(id))old.edit().remove(id).commit();
        if(previous!=null)prefs.edit().remove("backup:"+id).commit();
    }
    synchronized void save(String id,String json,boolean edit,Result cb){
        long token=++next;revisions.put(id,token);live.put(id,json);
        disk.execute(()->{
            synchronized(this){
                if(!revisions.containsKey(id))return;
                if(!edit&&!Long.valueOf(token).equals(revisions.get(id))&&!old.contains(id))return;
            }
            boolean ok=true;
            try{store(id,json,edit||dirty(id));}catch(Exception|StackOverflowError e){ok=false;}
            boolean saved=ok;
            synchronized(this){
                if(!saved)failed.add(id);
                else failed.remove(id);
            }
            if(cb!=null)ui.post(()->{
                synchronized(this){if(!Long.valueOf(token).equals(revisions.get(id)))return;}
                cb.done(saved);
            });
        });
    }
    boolean importDraft(Draft d)throws Exception{
        String json=d.encode();
        disk.submit(()->{store(d.id,json,true);return true;}).get();
        synchronized(this){live.put(d.id,json);}
        return true;
    }
    synchronized void delete(String id,Result cb){
        revisions.remove(id);
        String json=live.remove(id);
        disk.execute(()->{
            boolean ok=false;
            try{
                if(!safe(id))throw new IOException();
                File dir=new File(root,id);
                if(!old.edit().remove(id).commit())throw new IOException();
                if(dir.exists()){
                    File trash=new File(root.getParentFile(),"discard-"+UUID.randomUUID());
                    Files.move(dir.toPath(),trash.toPath(),StandardCopyOption.ATOMIC_MOVE);
                    File[] files=trash.listFiles();if(files!=null)for(File f:files)f.delete();
                    trash.delete();
                }
                prefs.edit().remove("backup:"+id).apply();ok=true;
            }catch(Exception ex){synchronized(this){if(json!=null)live.put(id,json);}}
            boolean removed=ok;
            ui.post(()->cb.done(removed));
        });
    }
}
