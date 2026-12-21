package dev.dahlia.editor;

import android.content.*;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.LruCache;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

final class FontLibrary {
    static final int PICK=320;
    static final int LIMIT=12*1024*1024;
    final Editor e;
    private final LruCache<String,Typeface> cache=new LruCache<>(6);
    private Typography target;
    private PreferencesPage manager;
    private boolean importing;
    FontLibrary(Editor editor){e=editor;}
    private SharedPreferences names(){return e.getSharedPreferences("typefaces",Context.MODE_PRIVATE);}
    private File dir(){return e.getDir("typefaces",Context.MODE_PRIVATE);}
    private File file(String id){return new File(dir(),id+".font");}
    static boolean valid(String id){return id!=null && id.matches("[0-9a-f]{64}");}
    Map<String,String> entries(){
        Map<String,String> result=new TreeMap<>();
        for(Map.Entry<String,?> item:names().getAll().entrySet()){
            if(valid(item.getKey()) && item.getValue() instanceof String && file(item.getKey()).isFile())
                result.put(item.getKey(),(String)item.getValue());
        }
        return result;
    }
    Typeface get(String id){
        if(!valid(id))return null;
        Typeface face=cache.get(id);
        if(face==null){
            if(!file(id).isFile())return null;
            try{
                face=new Typeface.Builder(file(id)).build();
                if(face!=null)cache.put(id,face);
            }catch(RuntimeException ignored){}
        }
        return face;
    }
    void pick(Typography panel,PreferencesPage page){
        if(importing){e.toast("Wait for the font to finish importing.");return;}
        target=panel;manager=page;
        try{
            e.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),PICK);
        }catch(ActivityNotFoundException ex){target=null;manager=null;e.toast("Install a file picker to import fonts.");}
    }
    void result(Uri uri){
        Typography panel=target;PreferencesPage page=manager;
        target=null;manager=null;
        if(uri==null || importing)return;
        importing=true;
        e.io.execute(()->{
            try{
                ContentResolver resolver=e.getContentResolver();
                String name=uri.getLastPathSegment();
                try(Cursor c=resolver.query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(c!=null && c.moveToFirst())name=c.getString(0);
                }catch(RuntimeException ignored){}
                String id;
                try(InputStream stream=resolver.openInputStream(uri)){id=install(stream,name);}
                e.main.post(()->{
                    importing=false;
                    if(e.isDestroyed()||e.isFinishing())return;
                    if(panel!=null && e.studio!=null && e.studio.typography==panel)panel.choose(id);
                    if(page!=null && page.d.isShowing() && page.back==pageExit)manage(page);
                    e.toast("Font ready in Text → Fonts");
                });
            }catch(Exception ex){
                e.main.post(()->{importing=false;if(!e.isDestroyed())e.toast("Choose a valid TTF or OTF file up to 12 MiB.");});
            }
        });
    }
    static void inspect(File file)throws IOException{
        try(RandomAccessFile f=new RandomAccessFile(file,"r")){
            int magic=f.readInt(),count=f.readUnsignedShort();
            if((magic!=0x00010000 && magic!=0x4f54544f && magic!=0x74727565)
                || count<1 || count>512 || 12+count*16>f.length())throw new IOException();
            Set<Integer> tags=new HashSet<>();
            f.seek(12);
            for(int i=0;i<count;i++){
                int tag=f.readInt();f.readInt();
                long offset=f.readInt()&0xffffffffL,length=f.readInt()&0xffffffffL;
                if(offset+length>f.length() || !tags.add(tag))throw new IOException();
            }
            if(!tags.contains(0x636d6170)||!tags.contains(0x68656164)||!tags.contains(0x6d617870))throw new IOException();
        }
    }
    String install(InputStream in,String filename)throws Exception{
        if(in==null || filename==null || !filename.toLowerCase(Locale.ROOT).matches(".*\\.(ttf|otf)"))throw new IOException();
        File tmp=File.createTempFile("incoming-",".tmp",dir());
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(OutputStream out=new FileOutputStream(tmp)){
                byte[] buf=new byte[16384];int n,total=0;
                while((n=in.read(buf))!=-1){
                    if(n==0 || (total+=n)>LIMIT)throw new IOException();
                    digest.update(buf,0,n);out.write(buf,0,n);
                }
            }
            inspect(tmp);
            Typeface face=new Typeface.Builder(tmp).build();
            if(face==null)throw new IOException();
            StringBuilder hex=new StringBuilder();
            for(byte b:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
            String id=hex.toString();
            File dest=file(id);
            if(!dest.exists() && !tmp.renameTo(dest))throw new IOException();
            String label=new File(filename).getName();
            label=label.substring(0,label.length()-4).trim();
            if(label.isEmpty())label="Imported";
            if(!names().contains(id))names().edit().putString(id,label.substring(0,Math.min(48,label.length()))).apply();
            cache.put(id,face);
            return id;
        }finally{tmp.delete();}
    }
    boolean referenced(String id){
        for(Map.Entry<String,String> item:e.drafts().getAll().entrySet()){
            if(item.getValue().contains(id))return true;
            for(String saved:e.drafts().history(item.getKey()))if(saved.contains(id))return true;
        }
        for(Map.Entry<String,?> item:e.prefs().getAll().entrySet())
            if(item.getKey().startsWith("backup:") && String.valueOf(item.getValue()).contains(id))return true;
        if(e.journal!=null){
            for(String s:e.journal.past)if(s.contains(id))return true;
            for(String s:e.journal.future)if(s.contains(id))return true;
        }
        if(e.stage!=null)for(Layer l:e.stage.layers)if(l!=null && id.equals(l.custom))return true;
        return false;
    }
    boolean remove(String id){
        if(!valid(id))return false;
        boolean keep=referenced(id);
        if(!keep && file(id).exists() && !file(id).delete())return false;
        names().edit().remove(id).apply();cache.remove(id);
        return true;
    }
    private Runnable pageExit;
    void manage(PreferencesPage p){manage(p,0);}
    void manage(PreferencesPage p,int offset){
        pageExit=p::main;
        p.page("Imported fonts",pageExit);
        p.note("Import a TTF or OTF file you have permission to use. Fonts stay on this device. Removing a font keeps it available to projects and backups that use it.");
        e.button(p.content,"Import font",true,()->pick(null,p));
        Map<String,String> list=entries();
        if(offset>0)e.button(p.content,"Previous fonts",false,()->manage(p,offset-6));
        int n=0;
        for(Map.Entry<String,String> item:list.entrySet()){
            if(n++<offset)continue;
            if(n>offset+6)break;
            String id=item.getKey();
            p.section(item.getValue()+" · "+id.substring(0,6));
            p.label(p.content,"Dahlia Aa 123",24,e.palette.text,400).setTypeface(get(id));
            e.button(p.content,"Remove from picker",false,()->{
                if(importing){e.toast("Wait for the import to finish.");return;}
                if(!remove(id))e.toast("Unable to remove font.");
                manage(p,list.size()-1<=offset?Math.max(0,offset-6):offset);
            });
        }
        if(list.size()>offset+6)e.button(p.content,"Next fonts",false,()->manage(p,offset+6));
    }
}
