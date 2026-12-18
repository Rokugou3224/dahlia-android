package dev.dahlia.editor;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import static android.Manifest.permission.*;

/** The system still owns the grants. Keep only the current selection in memory. */
final class MediaShelf extends BaseAdapter {
    static final int ACCESS=701;
    static final String[] SORT={"Newest","Name","Largest"};
    static final class Entry {
        Uri uri;String name,album,kind;long date,bytes,ms;
        Entry(Uri u,String n,String k){uri=u;name=n==null?"Untitled":n;kind=k;album="Recent imports";}
    }
    final Editor e;
    final PreferencesPage page;
    final int type;
    final String mime;
    final boolean multi,audio,mixed;
    final ArrayList<Entry> all=new ArrayList<>(),shown=new ArrayList<>(),selection=new ArrayList<>();
    final ExecutorService pool=Executors.newFixedThreadPool(2);
    final LruCache<Uri,Bitmap> cache=new LruCache<>(36);
    final GridView grid;
    View shimmer;
    TextView albumButton,sortButton,status,access,add,play;
    LinearLayout tabs,tray;
    HorizontalScrollView rail;
    String filter,album="";
    int sort,generation;
    MediaPlayer player;
    Wave wave;
    View graph;
    MediaShelf(Editor editor,int code,String m,boolean multiple){
        e=editor;page=new PreferencesPage(e);type=code;mime=m;multi=multiple;
        audio=m.equals("audio/*");mixed=m.equals("*/*");
        filter=mixed?"All":audio?"Audio":m.startsWith("image")?"Photos":"Videos";
        grid=new GridView(e);
    }
    void show(){
        page.page(audio?"Audio":"Media",page.d::dismiss);
        page.d.setOnDismissListener(d->{generation++;stop();pool.shutdownNow();cache.evictAll();if(e.shelf==this)e.shelf=null;});
        LinearLayout root=page.frame;
        root.removeView(page.scroll);
        e.button(page.bar,"Files",false,()->{page.d.dismiss();e.files(type,mime,multi);}).setLayoutParams(new LinearLayout.LayoutParams(e.dp(70),e.dp(44)));
        if(mixed){tabs=e.row(root);drawTabs();}
        LinearLayout tools=e.row(root);
        albumButton=e.button(tools,"Albums ▾",false,()->{
            TreeSet<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for(Entry r:all)names.add(r.album);
            PopupMenu menu=new PopupMenu(e,albumButton);
            menu.getMenu().add("All folders").setOnMenuItemClickListener(i->{album="";refresh();return true;});
            for(String name:names)menu.getMenu().add(name).setOnMenuItemClickListener(i->{album=name;refresh();return true;});
            menu.show();
        });
        albumButton.setMaxLines(1);albumButton.setMinHeight(e.dp(50));albumButton.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sortButton=e.button(tools,"Newest ▾",false,()->{
            PopupMenu menu=new PopupMenu(e,sortButton);
            for(int i=0;i<SORT.length;i++){int key=i;menu.getMenu().add(SORT[i]).setOnMenuItemClickListener(v->{sort=key;refresh();return true;});}
            menu.show();
        });
        status=e.label(root,"Loading…",13,28);
        shimmer=UiMotion.shimmer(e);root.addView(shimmer,-1,e.dp(4));
        grid.setNumColumns(audio?1:GridView.AUTO_FIT);grid.setColumnWidth(e.dp(101));
        grid.setHorizontalSpacing(e.dp(3));grid.setVerticalSpacing(e.dp(4));
        grid.setPadding(e.dp(8),0,e.dp(8),0);grid.setAdapter(this);
        grid.setOnItemClickListener((p,v,i,id)->select(shown.get(i)));
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        if(audio){
            LinearLayout line=e.row(root);
            play=e.button(line,"Play",false,this::preview);
            graph=new View(e){
                final Paint paint=new Paint();
                protected void onDraw(Canvas c){
                    if(wave==null)return;
                    paint.setColor(e.palette.accent);paint.setStrokeWidth(e.dp(2));
                    for(int i=0;i<64;i++){
                        float a=0;for(int j=0;j<16;j++)a=Math.max(a,wave.peaks[i*16+j]);
                        float x=(i+.5f)*getWidth()/64,y=getHeight()/2f,h=Math.max(1,a*y);
                        c.drawLine(x,y-h,x,y+h,paint);
                    }
                }
            };
            line.addView(graph,new LinearLayout.LayoutParams(0,e.dp(40),2));
            line.setVisibility(View.GONE);
        }
        rail=new HorizontalScrollView(e);tray=new LinearLayout(e);rail.addView(tray);root.addView(rail,-1,-2);
        LinearLayout actions=e.row(root);
        access=e.button(actions,"Library access",false,()->e.requestPermissions(permissions(),ACCESS));
        if(!audio&&Build.VERSION.SDK_INT>=33)e.button(actions,"Gallery",false,this::gallery);
        add=e.button(actions,"Add",true,this::submit);
        selected();load();
    }
    void drawTabs(){
        tabs.removeAllViews();
        for(String k:new String[]{"All","Videos","Photos"})e.button(tabs,k,k.equals(filter),()->{filter=k;drawTabs();refresh();});
    }
    String[] permissions(){
        if(Build.VERSION.SDK_INT<33)return new String[]{READ_EXTERNAL_STORAGE};
        if(audio)return new String[]{READ_MEDIA_AUDIO};
        ArrayList<String> p=new ArrayList<>();
        if(mixed||mime.startsWith("image"))p.add(READ_MEDIA_IMAGES);
        if(mixed||mime.startsWith("video"))p.add(READ_MEDIA_VIDEO);
        if(Build.VERSION.SDK_INT>=34)p.add(READ_MEDIA_VISUAL_USER_SELECTED);
        return p.toArray(new String[0]);
    }
    void gallery(){
        Intent pick=new Intent(MediaStore.ACTION_PICK_IMAGES);
        if(!mixed)pick.setType(mime);
        if(multi)pick.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX,MediaStore.getPickImagesMaxLimit());
        try{e.startActivityForResult(pick,type);}catch(ActivityNotFoundException err){e.files(type,mime,multi);}
        page.d.dismiss();
    }
    void submit(){
        if(selection.isEmpty())return;
        ClipData data=ClipData.newRawUri("Dahlia",selection.get(0).uri);
        for(int i=1;i<selection.size();i++)data.addItem(new ClipData.Item(selection.get(i).uri));
        Intent result=new Intent();result.setClipData(data);page.d.dismiss();e.importMedia(type,result);
    }
    void select(Entry r){
        if(!selection.remove(r)){if(!multi)selection.clear();selection.add(r);}
        if(audio){
            stop();
            if(!selection.isEmpty()){
                Wave w=new Wave();wave=w;graph.invalidate();
                pool.execute(()->{w.decode(e,r.uri,30000);e.main.post(()->{if(wave==w)graph.invalidate();});});
            }
        }
        selected();notifyDataSetChanged();
    }
    void selected(){
        tray.removeAllViews();rail.setVisibility(selection.isEmpty()?View.GONE:View.VISIBLE);
        if(audio)((View)play.getParent()).setVisibility(rail.getVisibility());
        add.setEnabled(!selection.isEmpty());add.setAlpha(add.isEnabled()?1:.45f);
        add.setText(selection.isEmpty()?"Add":"Add ("+selection.size()+")");
        int n=0;
        for(Entry r:selection){
            TextView chip=e.button(tray,(++n)+"  "+r.name+"  ×",false,()->select(r));
            chip.setMaxLines(1);chip.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            chip.setLayoutParams(new LinearLayout.LayoutParams(e.dp(156),e.dp(46)));
        }
        rail.post(()->rail.fullScroll(View.FOCUS_RIGHT));
    }
    void stopPlayer(){
        if(player!=null){player.release();player=null;}
        if(play!=null)play.setText("Play");
    }
    void stop(){stopPlayer();if(wave!=null)wave.stopped=true;wave=null;}
    void preview(){
        if(player!=null){stopPlayer();return;}
        if(selection.isEmpty())return;
        try{
            MediaPlayer p=new MediaPlayer();player=p;play.setText("Stop");
            p.setOnPreparedListener(v->{if(player==v)v.start();});
            p.setOnCompletionListener(v->{if(player==v)stopPlayer();});
            p.setOnErrorListener((v,a,b)->{if(player==v){stopPlayer();e.toast("Preview unavailable");}return true;});
            p.setDataSource(e,selection.get(0).uri);p.prepareAsync();
        }catch(Exception ex){stopPlayer();e.toast("Preview unavailable");}
    }
    void load(){
        int id=++generation;
        if(shimmer!=null && UiMotion.active(e)==UiMotion.FULL)shimmer.setVisibility(View.VISIBLE);
        boolean full=true,any=false;
        for(String perm:permissions()){
            if(e.checkSelfPermission(perm)==0)any=true;
            else if(!perm.equals(READ_MEDIA_VISUAL_USER_SELECTED))full=false;
        }
        access.setVisibility(full?View.GONE:View.VISIBLE);
        access.setText(any?"Manage access":"Allow access");
        boolean library=any;
        long loading=Diagnostics.now();
        pool.execute(()->{
            ArrayList<Entry> result=new ArrayList<>();
            if(library){
                if(audio)read(result,MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,"Audio");
                if(mixed||mime.startsWith("video"))read(result,MediaStore.Video.Media.EXTERNAL_CONTENT_URI,"Videos");
                if(mixed||mime.startsWith("image"))read(result,MediaStore.Images.Media.EXTERNAL_CONTENT_URI,"Photos");
            }
            if(result.isEmpty())recent(result);
            e.main.post(()->{
                if(id!=generation||!page.d.isShowing())return;
                if(shimmer!=null)shimmer.setVisibility(View.GONE);
                all.clear();all.addAll(result);refresh();
                Diagnostics.draw(page.content,audio?"Audio browser":"Media browser",loading);
            });
        });
    }
    void recent(List<Entry> result){
        ContentResolver cr=e.getContentResolver();
        for(UriPermission grant:cr.getPersistedUriPermissions()){
            if(!grant.isReadPermission()||Thread.currentThread().isInterrupted())continue;
            try{
                Uri u=grant.getUri();String m=cr.getType(u);
                String k=m.startsWith("video/")?"Videos":m.startsWith("image/")?"Photos":m.startsWith("audio/")?"Audio":"";
                if(k.isEmpty()||!(mixed?!k.equals("Audio"):mime.startsWith(m.split("/")[0]+"/")))continue;
                try(Cursor c=cr.query(u,new String[]{"_display_name","_size"},null,null,null)){
                    if(c==null||!c.moveToFirst())continue;
                    Entry r=new Entry(u,c.getString(0),k);r.date=grant.getPersistedTime();r.bytes=c.getLong(1);result.add(r);
                }
            }catch(Exception ignored){}
        }
    }
    void read(List<Entry> rows,Uri base,String kind){
        boolean photo=kind.equals("Photos");
        String[] columns={"_id","_display_name","relative_path","date_added","_size",photo?"width":"duration"};
        try(Cursor c=e.getContentResolver().query(base,columns,"is_pending=0",null,null)){
            while(c!=null&&c.moveToNext()&&!Thread.currentThread().isInterrupted()){
                Entry r=new Entry(ContentUris.withAppendedId(base,c.getLong(0)),c.getString(1),kind);
                r.album=c.isNull(2)?"Other":c.getString(2);r.date=c.getLong(3);r.bytes=c.getLong(4);
                if(!photo)r.ms=c.getLong(5);
                rows.add(r);
            }
        }catch(RuntimeException ignored){}
    }
    void refresh(){
        shown.clear();
        for(Entry r:all)if((filter.equals("All")||filter.equals(r.kind))&&(album.isEmpty()||album.equalsIgnoreCase(r.album)))shown.add(r);
        shown.sort((a,b)->sort==1?a.name.compareToIgnoreCase(b.name):sort==2?Long.compare(b.bytes,a.bytes):Long.compare(b.date,a.date));
        albumButton.setText(album.isEmpty()?"All folders ▾":album);
        sortButton.setText(SORT[sort]+" ▾");
        status.setText(shown.isEmpty()?"Use Files or allow access to browse media.":shown.size()+" items · Tap to select");
        notifyDataSetChanged();grid.setSelection(0);
    }
    public int getCount(){return shown.size();}
    public Entry getItem(int i){return shown.get(i);}
    public long getItemId(int i){return i;}
    public View getView(int i,View old,ViewGroup parent){
        Entry r=getItem(i);
        FrameLayout cell=(FrameLayout)old;
        if(cell==null){
            cell=new FrameLayout(e);cell.setBackground(page.box(e.palette.card,10));cell.setClipToOutline(true);
            cell.setLayoutParams(new AbsListView.LayoutParams(-1,e.dp(audio?64:113)));
            ImageView image=new ImageView(e);image.setScaleType(ImageView.ScaleType.CENTER_CROP);cell.addView(image,-1,-1);
            TextView name=new TextView(e);name.setTextColor(audio?e.palette.text:Color.WHITE);name.setTextSize(audio?15:12);
            name.setMaxLines(audio?2:1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setPadding(e.dp(6),e.dp(4),e.dp(audio?44:5),e.dp(4));
            if(!audio)name.setBackgroundColor(0xa0000000);
            cell.addView(name,new FrameLayout.LayoutParams(-1,-2,audio?Gravity.CENTER_VERTICAL:Gravity.BOTTOM));
            TextView order=new TextView(e);order.setGravity(Gravity.CENTER);order.setTextColor(e.palette.onFill);
            order.setBackground(page.box(e.palette.fill,16));
            cell.addView(order,new FrameLayout.LayoutParams(e.dp(32),e.dp(32),Gravity.END|Gravity.TOP));
        }
        int index=selection.indexOf(r);
        TextView badge=(TextView)cell.getChildAt(2);badge.setVisibility(index<0?View.GONE:View.VISIBLE);badge.setText(""+(index+1));
        String duration=r.ms>0?String.format(Locale.ROOT,"%d:%02d  ",r.ms/60000,r.ms/1000%60):"";
        ((TextView)cell.getChildAt(1)).setText(duration+r.name);
        ImageView v=(ImageView)cell.getChildAt(0);
        v.setTag(r);Bitmap cached=cache.get(r.uri);v.setImageBitmap(cached);
        if(!audio&&cached==null&&!pool.isShutdown())pool.execute(()->{
            if(v.getTag()!=r)return;
            try{
                Bitmap b=e.getContentResolver().loadThumbnail(r.uri,new Size(256,256),null);
                cache.put(r.uri,b);e.main.post(()->{if(v.getTag()==r&&page.d.isShowing())v.setImageBitmap(b);});
            }catch(Exception ignored){}
        });
        return cell;
    }
}
