package dev.dahlia.editor;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.security.MessageDigest;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Versions 1 through 3. Archive names never become filesystem paths or external URIs. */
final class Dah {
    static final int OPEN=381, SAVE=382, JSON_LIMIT=2<<20;
    static final long MAX=8L<<30;
    static void check(boolean ok)throws IOException{if(!ok)throw new IOException("Invalid Dahlia project");}
    static long copy(InputStream in,OutputStream out,long limit)throws IOException{
        check(in!=null && out!=null);
        byte[] buffer=new byte[65536];
        long total=0;
        for(int n;(n=in.read(buffer))!=-1;){
            check(n>0 && (total+=n)<=limit);
            out.write(buffer,0,n);
        }
        check(total>0);
        return total;
    }
    interface MapRef {String get(String value)throws Exception;}
    static JSONObject map(Draft d,MapRef ref)throws Exception{
        JSONObject j=new JSONObject(d.encode());
        JSONArray clips=j.getJSONArray("clips"),sounds=j.getJSONArray("sounds");
        for(int i=0;i<clips.length();i++){
            JSONArray clip=clips.getJSONArray(i);
            clip.put(0,ref.get(clip.getString(0)));
        }
        for(String k:new String[]{"image","audio","pip","pip2","extra0","extra2"})
            if(!j.optString(k).isEmpty())j.put(k,ref.get(j.getString(k)));
        for(int i=0;i<sounds.length();i++){
            JSONObject s=sounds.getJSONObject(i);
            s.put("uri",ref.get(s.getString("uri")));
        }
        return j;
    }
    static Set<String> fonts(Draft d)throws Exception{
        Set<String> ids=new TreeSet<>();
        for(JSONObject l:d.layers)if(l!=null && l.has("typeface")){
            String id=l.getString("typeface");
            check(FontLibrary.valid(id));ids.add(id);
        }
        return ids;
    }
    static File font(Context c,String id){return new File(c.getDir("typefaces",0),id+".font");}
    static SharedPreferences links(Context c){return c.getSharedPreferences("dahLinks",0);}
    static InputStream open(Context c,String value)throws Exception{
        Uri u=Uri.parse(value);
        check("content".equals(u.getScheme()) || "file".equals(u.getScheme()));
        return c.getContentResolver().openInputStream(u);
    }
    static void validate(Draft d)throws Exception{
        check(!d.timeline.clips.isEmpty() && d.timeline.clips.size()<=4096 && d.name.length()<=256);
        check(d.width<=16384 && d.height<=16384 && (long)d.width*d.height<=100000000);
        check(d.sourceWidth>0 && d.sourceWidth<=16384 && d.sourceHeight>0 && d.sourceHeight<=16384);
        check(d.resolution>=0 && d.resolution<=8192 && d.fps>=0 && d.fps<=240);
        check(d.title.length()<=4096 && d.sticker.length()<=256);
        for(String s:d.extra)check(s.length()<=4096);
        for(Timeline.Clip clip:d.timeline.clips)check(clip.speed>=.01f && clip.speed<=1000 && clip.mime.length()<128);
    }
    static void write(Context c,Draft d,boolean portable,OutputStream output)throws Exception{
        write(c,d,portable,output,false);
    }
    static void write(Context c,Draft d,boolean portable,OutputStream output,boolean legacy)throws Exception{
        LinkedHashMap<String,String> refs=new LinkedHashMap<>();
        JSONObject project=map(d,value->{
            if(!refs.containsKey(value))refs.put(value,"media/"+refs.size());
            return refs.get(value);
        });
        if(legacy&&d.needsV3())throw new IOException("Manual rows need Dahlia 17.2");
        if(legacy)new Legacy().convert(project);
        validate(Draft.read("check",project.toString()));
        String token=UUID.randomUUID().toString();
        JSONObject meta=new JSONObject().put("format","Dahlia").put("version",legacy?1:d.needsV3()?3:2)
            .put("portable",portable).put("project",project);
        if(!portable)meta.put("link",token);
        byte[] bytes=meta.toString().getBytes(UTF_8);
        check(bytes.length<=JSON_LIMIT);
        long left=MAX;
        try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(output))){
            z.setLevel(1);
            z.putNextEntry(new ZipEntry("project.json"));z.write(bytes);z.closeEntry();
            for(String value:refs.keySet()){
                try(InputStream in=open(c,value)){
                    if(portable){
                        z.putNextEntry(new ZipEntry(refs.get(value)));
                        left-=copy(in,z,left);z.closeEntry();
                    }else check(in!=null && in.read()!=-1);
                }
            }
            for(String id:fonts(d))try(InputStream in=new FileInputStream(font(c,id))){
                if(portable){
                    z.putNextEntry(new ZipEntry("fonts/"+id));
                    left-=copy(in,z,Math.min(left,FontLibrary.LIMIT));z.closeEntry();
                }
            }
        }
        if(!portable)check(links(c).edit().putString(token,new JSONArray(refs.keySet()).toString()).commit());
    }
    static ZipEntry entry(ZipInputStream z,String name)throws Exception{
        ZipEntry e=z.getNextEntry();
        check(e!=null && name.equals(e.getName()));return e;
    }
    static Draft read(Context c,InputStream input)throws Exception{
        File dir=new File(c.getFilesDir(),"dah-"+UUID.randomUUID());
        boolean success=false;
        try(ZipInputStream z=new ZipInputStream(new BufferedInputStream(input))){
            entry(z,"project.json");
            ByteArrayOutputStream buf=new ByteArrayOutputStream();
            copy(z,buf,JSON_LIMIT);
            JSONObject meta=new JSONObject(buf.toString("UTF-8"));
            check("Dahlia".equals(meta.getString("format")) && (meta.getDouble("version")==1||meta.getDouble("version")==2||meta.getDouble("version")==3));
            boolean portable=meta.getBoolean("portable");
            Draft d=Draft.read(UUID.randomUUID().toString(),meta.getJSONObject("project").toString());
            validate(d);
            JSONArray local=portable?null:new JSONArray(links(c).getString(meta.getString("link"),"[]"));
            LinkedHashMap<String,String> refs=new LinkedHashMap<>();
            JSONObject project=map(d,key->{
                if(!refs.containsKey(key)){
                    int i=refs.size();
                    check(key.equals("media/"+i));
                    String value=portable?Uri.fromFile(new File(dir,"asset"+i)).toString():local.optString(i);
                    if(!portable){
                        if(value.isEmpty())throw new FileNotFoundException();
                        try(InputStream in=open(c,value)){check(in!=null && in.read()!=-1);}
                    }
                    refs.put(key,value);
                }
                return refs.get(key);
            });
            Draft result=Draft.read(d.id,project.toString());
            long left=MAX;
            if(portable){
                check(dir.mkdir());
                int i=0;
                for(String key:refs.keySet()){
                    entry(z,key);
                    try(OutputStream out=new FileOutputStream(new File(dir,"asset"+i++))){
                        left-=copy(z,out,Math.min(left,dir.getUsableSpace()-(64L<<20)));
                    }
                }
            }
            Set<String> ids=fonts(d);
            for(String id:ids){
                if(!portable){if(!font(c,id).isFile())throw new FileNotFoundException();continue;}
                entry(z,"fonts/"+id);
                File tmp=new File(dir,id);
                MessageDigest digest=MessageDigest.getInstance("SHA-256");
                try(OutputStream out=new java.security.DigestOutputStream(new FileOutputStream(tmp),digest)){
                    left-=copy(z,out,Math.min(left,FontLibrary.LIMIT));
                }
                FontLibrary.inspect(tmp);
                check(id.equals(String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,digest.digest()))));
            }
            check(z.getNextEntry()==null);
            if(portable)for(String id:ids){
                File tmp=new File(dir,id),dest=font(c,id);
                if(dest.exists())tmp.delete();else check(tmp.renameTo(dest));
            }
            result.updated=System.currentTimeMillis();
            success=true;return result;
        }finally{
            if(!success && dir.isDirectory()){
                File[] files=dir.listFiles();
                if(files!=null)for(File f:files)f.delete();
                dir.delete();
            }
        }
    }
}
