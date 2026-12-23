package dev.dahlia.editor;

import android.app.Dialog;
import android.widget.*;
import java.io.File;
import java.util.*;

final class Workspace {
    static String folder(Editor e,Draft d){return e.prefs().getString("folder:"+d.id,"");}
    static boolean star(Editor e,Draft d){return e.prefs().getBoolean("star:"+d.id,false);}
    static Set<String> folders(Editor e){
        Set<String> names=new TreeSet<>();
        for(String id:e.drafts().getAll().keySet()){
            String f=e.prefs().getString("folder:"+id,"");if(!f.isEmpty())names.add(f);
        }
        return names;
    }
    static void organize(Editor e,Draft d){
        LinearLayout page=e.column();Dialog box=e.panel("Organize project",page);
        CheckBox favorite=QuickEdits.check(e,page,"Favorite",star(e,d));
        e.label(page,"Folder · leave blank to unfile",15,44);
        EditText name=new EditText(e);name.setSingleLine();name.setTextColor(e.palette.text);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(48)});
        name.setText(folder(e,d));page.addView(name);
        for(String f:folders(e))e.button(page,f,false,()->name.setText(f));
        box.findViewById(android.R.id.button1).setOnClickListener(v->{
            e.prefs().edit().putString("folder:"+d.id,name.getText().toString().trim())
              .putBoolean("star:"+d.id,favorite.isChecked()).apply();box.dismiss();e.library.refreshProjects();
        });
        box.show();
    }
    static int cap(Editor e){
        if(!e.enabled("Bloom adaptive preview"))return 0;
        String result=e.prefs().getString(Benchmark.LAST,"");
        int pos=result.lastIndexOf("Editing guide · ");
        if(pos<0)return 0;
        String guide=result.substring(pos+"Editing guide · ".length());
        if(guide.startsWith("4K")||guide.startsWith("1440p"))return 0;
        if(guide.startsWith("1080p"))return 1080;
        if(guide.startsWith("720p"))return 720;
        return 480;
    }
    static final class Limit implements androidx.media3.effect.MatrixTransformation{
        final int max;
        Limit(int max){this.max=max;}
        public android.graphics.Matrix getMatrix(long us){return new android.graphics.Matrix();}
        public androidx.media3.common.util.Size configure(int w,int h){
            float s=Math.min(1,max/(float)Math.min(w,h));
            return new androidx.media3.common.util.Size(Math.max(1,Math.round(w*s)),Math.max(1,Math.round(h*s)));
        }
    }
    static String size(Editor e,long bytes){return android.text.format.Formatter.formatShortFileSize(e,bytes);}
    static boolean scratch(File f){
        return f.isFile()&&f.getName().matches("(bloom|dahlia)-[0-9]+[.](png|mp4|jpg)")&&f.lastModified()<System.currentTimeMillis()-86400000L;
    }
    static void storage(Editor e){
        LinearLayout page=e.column();Dialog box=e.panel("Storage",page);
        long drafts=0;
        for(Object v:e.drafts().getAll().values())drafts+=v.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        e.label(page,"Free on device · "+size(e,e.getFilesDir().getUsableSpace()),16,42);
        e.label(page,"Project data · "+size(e,drafts),16,42);
        long snapshots=0,renders=0;
        File[] dirs=e.drafts().root.listFiles();
        if(dirs!=null)for(File dir:dirs){
            File[] versions=ProjectStore.generations(dir);
            for(int i=1;i<versions.length;i++)snapshots+=versions[i].length();
        }
        e.label(page,"Earlier edits · "+size(e,snapshots),16,42);
        File[] pending=ExportRecovery.pending(e);
        for(File f:pending)renders+=f.length();
        if(pending.length>0)e.button(page,"Completed renders · "+size(e,renders),false,()->ExportRecovery.show(e));
        long voice=0,imported=0,cache=0;
        File[] files=e.getFilesDir().listFiles();
        if(files!=null)for(File f:files){
            if(f.getName().startsWith("voice-"))voice+=f.length();
            if(f.getName().startsWith("dah-")){
                File[] assets=f.listFiles();if(assets!=null)for(File a:assets)imported+=a.length();
            }
        }
        e.label(page,"Voice recordings · "+size(e,voice),16,42);
        e.label(page,"Imported projects · "+size(e,imported),16,42);
        List<File> old=new ArrayList<>();
        File[] tmp=e.getCacheDir().listFiles();
        if(tmp!=null)for(File f:tmp)if(scratch(f)){old.add(f);cache+=f.length();}
        e.label(page,"Only leftover Bloom and export files older than a day can be cleared. Projects and saved exports stay.",14,88);
        if(cache>0){long amount=cache;
            e.button(page,"Clear "+size(e,amount),true,()->{
                long freed=0;
                for(File f:old)if(scratch(f)){long n=f.length();if(f.delete())freed+=n;}
                box.dismiss();e.toast("Cleared "+size(e,freed));
            });
        }else e.label(page,"No old temporary files.",14,46);
        box.show();
    }
}
