package dev.dahlia.editor;

import android.app.Dialog;
import android.content.*;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.MediaStore;
import android.provider.MediaStore.MediaColumns;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.*;

final class Home extends LinearLayout {
    private final int WHITE,MUTED;
    private final Editor editor;
    private final ListView list;
    private final TextView projects,exports;
    private final List<Entry> items=new ArrayList<>();
    private final Rows adapter=new Rows();
    private final String version;
    private int order,query;
    private boolean showingExports,loading,failed;
    void freeCovers(){covers.evictAll();}
    private final LruCache<String,Bitmap> covers=new LruCache<String,Bitmap>(6144){
        @Override protected int sizeOf(String key,Bitmap b){return Math.max(1,b.getByteCount()/1024);}
    };

    private static final class Entry {
        Draft project;
        boolean recovery;
        String name,mime;
        long modified;
        Uri uri;
        int duration;
        Entry(Draft d){
            project=d;name=d.name;modified=d.updated;duration=d.span(null);
            uri=Uri.parse(d.timeline.clips.get(0).uri);
        }
        Entry(Uri uri,String name,long modified,String mime,int duration){
            this.uri=uri;this.name=name;this.modified=modified;this.mime=mime;this.duration=duration;
        }
    }

    TextView pending;
    void refreshPending(){
        int count=ExportRecovery.pending(editor).length;
        pending.setText("Completed renders · "+count+" · Save or discard");
        pending.setVisibility(count>0?VISIBLE:GONE);
    }
    Home(Editor e){
        super(e);
        editor=e;WHITE=e.palette.text;MUTED=e.palette.muted;
        version=readVersion();
        setOrientation(VERTICAL);
        LinearLayout brand=line();
        Bloom flower=new Bloom(e,true);brand.addView(flower,dp(40),dp(40));
        TextView word=text("Dahlia",30,e.palette.accent);
        word.setSingleLine();word.setAutoSizeTextTypeUniformWithConfiguration(14,30,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        word.setPadding(dp(9),0,0,0);
        word.setTypeface(Typeface.create("sans-serif-black",Typeface.NORMAL));
        brand.addView(word,new LayoutParams(0,WRAP_CONTENT,1));
        TextView info=text("v"+version,12,e.palette.accent);
        info.setGravity(Gravity.CENTER);
        info.setPadding(dp(8),dp(6),dp(8),dp(6));
        info.setBackground(box(e.palette.card,18,true));
        FrameLayout about=new FrameLayout(e);
        about.addView(info,new FrameLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT,Gravity.CENTER));
        about.setMinimumHeight(dp(48));
        about.setContentDescription("About Dahlia "+version);
        about.setOnClickListener(v->about());
        brand.addView(about,WRAP_CONTENT,WRAP_CONTENT);
        Symbol gear=new Symbol(e,4);
        gear.setContentDescription("Settings");gear.setOnClickListener(v->e.settings());
        gear.setBackground(ripple(24));brand.addView(gear,dp(48),dp(48));
        brand.setPadding(dp(2),dp(2),dp(3),dp(14));
        addView(brand,MATCH_PARENT,WRAP_CONTENT);
        pending=text("",15,e.palette.accent);pending.setGravity(Gravity.CENTER);
        pending.setOnClickListener(v->ExportRecovery.show(editor));addView(pending,MATCH_PARENT,dp(48));refreshPending();

        list=new ListView(e){
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
                boolean atTop=getFirstVisiblePosition()==0;
                super.onSizeChanged(w,h,oldW,oldH);
                if(atTop && oldW>0 && oldW!=w)setSelectionFromTop(0,0);
            }
        };
        list.setItemsCanFocus(true);
        list.setDivider(null);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setVerticalScrollBarEnabled(false);
        list.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout header=editor.column();
        header.addView(hero(),MATCH_PARENT,WRAP_CONTENT);
        editor.button(header,"Import .dah project",false,()->editor.pickDah(null,false));
        editor.button(header,"Offline demos",false,()->Demos.show(editor));
        LinearLayout tabs=line();
        tabs.setPadding(dp(4),dp(20),0,dp(4));
        projects=tab("Projects",false);projects.setSingleLine();projects.setEllipsize(TextUtils.TruncateAt.END);exports=tab("Exports",true);
        tabs.addView(projects,new LayoutParams(0,WRAP_CONTENT,1));
        tabs.addView(exports,new LayoutParams(0,WRAP_CONTENT,1));
        View sort=new Symbol(e,0);
        sort.setContentDescription("Sort library");
        sort.setOnClickListener(v->sortMenu());
        sort.setBackground(ripple(24));
        tabs.addView(sort,dp(48),dp(48));
        header.addView(tabs,MATCH_PARENT,WRAP_CONTENT);
        View rule=new View(e);rule.setBackgroundColor(e.palette.card);
        header.addView(rule,MATCH_PARENT,Math.max(1,dp(1)));
        list.addHeaderView(header,null,true);
        list.setAdapter(adapter);
        addView(list,MATCH_PARENT,0);
        ((LayoutParams)list.getLayoutParams()).weight=1;
        refreshProjects();
    }

    private int dp(int v){return editor.dp(v);}
    private String readVersion(){
        try{return editor.getPackageManager().getPackageInfo(editor.getPackageName(),0).versionName;}
        catch(Exception e){return "dev";}
    }
    private GradientDrawable box(int color,int radius,boolean border){
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(dp(radius));bg.setColor(color);
        if(border)bg.setStroke(Math.max(1,dp(1)),0x28ffffff);
        return bg;
    }
    private RippleDrawable ripple(int radius){
        return new RippleDrawable(ColorStateList.valueOf(0x32ffffff),null,box(WHITE,radius,false));
    }
    private LinearLayout line(){
        LinearLayout v=new LinearLayout(editor);v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    private TextView text(String value,int size,int color){
        TextView v=new TextView(editor);
        v.setText(value);v.setTextSize(size);v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    private View hero(){
        FrameLayout panel=new FrameLayout(editor){
            @Override protected void onMeasure(int width,int height){
                super.onMeasure(width,height);
                // A scrolling list measures its header with unbounded height.
                getChildAt(0).measure(MeasureSpec.makeMeasureSpec(getMeasuredWidth(),MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(getMeasuredHeight(),MeasureSpec.EXACTLY));
            }
        };
        panel.setBackground(box(editor.palette.card,24,false));
        panel.setClipToOutline(true);
        panel.setForeground(ripple(24));
        panel.setOnClickListener(v->editor.pick(Editor.VIDEO));
        panel.setContentDescription("New project. Choose one or more videos");
        panel.addView(new Bloom(editor,false),MATCH_PARENT,MATCH_PARENT);
        LinearLayout title=editor.column();
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        title.setPadding(dp(23),dp(22),dp(18),dp(22));
        View plus=new Symbol(editor,1);
        plus.setBackground(box(editor.palette.fill,26,false));
        title.addView(plus,dp(46),dp(46));
        TextView name=text("New project",25,editor.palette.text);
        name.setTypeface(Typeface.create("sans-serif-medium",0));
        name.setPadding(0,dp(18),0,dp(2));
        title.addView(name,WRAP_CONTENT,WRAP_CONTENT);
        title.addView(text("Photos & videos",14,editor.palette.muted),WRAP_CONTENT,WRAP_CONTENT);
        panel.addView(title,WRAP_CONTENT,WRAP_CONTENT);
        return panel;
    }
    private TextView tab(String label,boolean files){
        TextView tab=new TextView(editor){
            @Override protected void onDraw(Canvas c){
                super.onDraw(c);
                if(isSelected()){
                    Paint marker=getPaint();
                    int old=marker.getColor();
                    marker.setColor(editor.palette.accent);
                    c.drawRoundRect(0,getHeight()-dp(3),dp(28),getHeight(),dp(2),dp(2),marker);
                    marker.setColor(old);
                }
            }
        };
        tab.setText(label);tab.setTextSize(19);tab.setGravity(Gravity.CENTER_VERTICAL);
        tab.setTypeface(Typeface.create("sans-serif-medium",0));
        tab.setMinHeight(dp(52));
        tab.setOnClickListener(v->{if(files)showExports();else refreshProjects();});
        tab.setBackground(ripple(12));
        return tab;
    }
    private void select(boolean files){
        query++;
        items.clear();
        showingExports=files;
        failed=false;
        loading=files;
        for(TextView tab:new TextView[]{projects,exports}){
            boolean active=files==(tab==exports);
            tab.setSelected(active);
            tab.setTextColor(active?editor.palette.accent:MUTED);
        }
        adapter.notifyDataSetChanged();
    }

    boolean favorites;
    String folder;
    void filter(String name,boolean starred){
        folder=name;favorites=starred;refreshProjects();
    }
    void refreshProjects(){
        select(false);
        for(Map.Entry<String,?> entry:editor.drafts().getAll().entrySet()){
            try{items.add(new Entry(Draft.read(entry.getKey(),(String)entry.getValue())));}
            catch(Exception err){
                try{
                    String id=entry.getKey();
                    Draft backup=Draft.read(id,editor.drafts().backup(id));
                    Entry fallback=new Entry(backup);
                    fallback.recovery=true;
                    items.add(fallback);
                }catch(Exception unavailable){failed=true;}
            }
        }
        items.removeIf(item->!item.recovery&&((favorites&&!Workspace.star(editor,item.project))||
            (folder!=null&&!folder.equals(Workspace.folder(editor,item.project)))));
        projects.setText(favorites?"★ Favorites":folder==null?"Projects":folder.isEmpty()?"Unfiled":folder);
        if(failed)editor.toast("A project could not be read. Its saved data was kept.");
        sort();
    }
    void refreshExports(){if(showingExports)showExports();}
    private void showExports(){
        select(true);
        int generation=query;
        editor.io.execute(()->{
            ArrayList<Entry> files=new ArrayList<>();
            boolean problem=false;
            try{
                readFiles(files,true);
                readFiles(files,false);
            }catch(Exception ex){problem=true;}
            boolean error=problem;
            editor.main.post(()->{
                if(editor.library!=this || generation!=query)return;
                loading=false;failed=error;
                items.addAll(files);sort();
            });
        });
    }
    private void readFiles(List<Entry> files,boolean video){
        Uri collection=video?MediaStore.Video.Media.EXTERNAL_CONTENT_URI:MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        String[] columns={MediaColumns._ID,MediaColumns.DISPLAY_NAME,MediaColumns.DATE_MODIFIED,
            MediaColumns.MIME_TYPE,video?MediaColumns.DURATION:MediaColumns.SIZE};
        String folder=video?"Movies/Dahlia":"Pictures/Dahlia";
        String where=MediaColumns.RELATIVE_PATH+" IN (?,?) AND "+MediaColumns.IS_PENDING+"=0 AND "+
            MediaColumns.DISPLAY_NAME+" LIKE ?";
        try(Cursor c=editor.getContentResolver().query(collection,columns,where,
                new String[]{folder+"/",folder,"Dahlia-%"},null)){
            if(c==null)return;
            while(c.moveToNext())files.add(new Entry(ContentUris.withAppendedId(collection,c.getLong(0)),
                c.getString(1),c.getLong(2)*1000,c.getString(3),video?c.getInt(4):0));
        }
    }
    private void sortMenu(){
        LinearLayout content=editor.column();
        Dialog sheet=editor.panel("Sort by",content);
        if(!showingExports){
            editor.button(content,"All projects",folder==null&&!favorites,()->{sheet.dismiss();filter(null,false);});
            editor.button(content,"★ Favorites",favorites,()->{sheet.dismiss();filter(null,true);});
            editor.button(content,"Unfiled","".equals(folder),()->{sheet.dismiss();filter("",false);});
            for(String name:Workspace.folders(editor))editor.button(content,"Folder · "+name,name.equals(folder),()->{sheet.dismiss();filter(name,false);});
        }
        String[] options={"Most recent","Oldest first","Name (A–Z)","Longest first"};
        for(int i=0;i<options.length;i++){
            int index=i;
            editor.button(content,options[i],i==order,()->{order=index;sort();sheet.dismiss();});
        }
        sheet.show();
    }
    private void sort(){
        items.sort((a,b)->{
            switch(order){
                case 1:return Long.compare(a.modified,b.modified);
                case 2:return a.name.compareToIgnoreCase(b.name);
                case 3:return Integer.compare(b.duration,a.duration);
                default:return Long.compare(b.modified,a.modified);
            }
        });
        adapter.notifyDataSetChanged();
    }

    private class Rows extends BaseAdapter {
        @Override public int getCount(){return Math.max(1,items.size());}
        @Override public Object getItem(int i){return items.isEmpty()?null:items.get(i);}
        @Override public long getItemId(int i){return i;}
        @Override public int getViewTypeCount(){return 2;}
        @Override public int getItemViewType(int i){return items.isEmpty()?0:1;}
        @Override public View getView(int i,View old,ViewGroup parent){
            if(items.isEmpty())return empty();
            Entry item=items.get(i);
            Card card=old instanceof Card?(Card)old:new Card();
            card.bind(item);return card;
        }
    }
    private View empty(){
        LinearLayout holder=editor.column();
        holder.setPadding(dp(14),dp(44),dp(14),dp(22));
        View symbol=new Symbol(editor,showingExports?3:2);
        holder.addView(symbol,dp(76),dp(76));
        TextView title=text(loading?"Loading exports…":failed?"Library unavailable":
            showingExports?"No exports yet":favorites||folder!=null?"No matching projects":"No projects yet",19,WHITE);
        title.setTypeface(Typeface.create("sans-serif-medium",0));
        title.setPadding(0,dp(12),0,dp(6));
        title.setGravity(Gravity.CENTER);
        holder.addView(title);
        if(loading)return holder;
        TextView note=text(failed?"Try opening this tab again.":showingExports?
            "Videos and covers you save in Dahlia will appear here.":
            favorites||folder!=null?"Open Sort library to see all projects.":"Start a project with one or more clips.\nYour edits save here automatically.",14,MUTED);
        note.setGravity(Gravity.CENTER);
        note.setLineSpacing(dp(3),1);
        holder.addView(note);
        if(!showingExports && !failed){
            TextView guide=text("Quick guide   →",14,editor.palette.accent);
            guide.setMinHeight(dp(48));guide.setPadding(dp(18),0,dp(18),0);
            guide.setBackground(box(editor.palette.card,24,true));guide.setForeground(ripple(24));
            guide.setOnClickListener(v->guide());
            LayoutParams p=new LayoutParams(WRAP_CONTENT,WRAP_CONTENT);p.topMargin=dp(22);
            holder.addView(guide,p);
        }
        return holder;
    }

    private class Card extends LinearLayout {
        final TextView name,detail,badge;
        final ImageView image;
        final View more;
        Card(){
            super(editor);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(2),dp(13),0,dp(13));
            setBackground(ripple(14));
            FrameLayout cover=new FrameLayout(editor);
            cover.setBackground(box(0xff222222,13,false));
            cover.setClipToOutline(true);
            cover.addView(new Symbol(editor,2),new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.CENTER));
            image=new ImageView(editor);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.addView(image,MATCH_PARENT,MATCH_PARENT);
            badge=text("",11,Color.WHITE);
            badge.setPadding(dp(4),0,dp(4),0);
            badge.setBackground(box(0xcc000000,4,false));
            FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT,Gravity.BOTTOM|Gravity.END);
            bp.setMargins(0,0,dp(5),dp(5));cover.addView(badge,bp);
            addView(cover,dp(94),dp(72));
            LinearLayout meta=editor.column();
            meta.setPadding(dp(14),0,0,0);
            name=text("",16,WHITE);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);
            name.setTypeface(Typeface.create("sans-serif-medium",0));
            detail=text("",13,MUTED);detail.setPadding(0,dp(5),0,0);
            meta.addView(name,MATCH_PARENT,WRAP_CONTENT);meta.addView(detail,MATCH_PARENT,WRAP_CONTENT);
            addView(meta,new LayoutParams(0,WRAP_CONTENT,1));
            more=text("•••",16,WHITE);((TextView)more).setGravity(Gravity.CENTER);
            more.setBackground(ripple(24));addView(more,dp(48),dp(48));
        }
        void bind(Entry item){
            name.setText((item.project!=null&&editor.drafts().dirty(item.project.id)?"Save failed · ":"")+(item.project!=null&&Workspace.star(editor,item.project)?"★ ":"")+item.name);
            boolean file=item.project==null;
            int clips=file?0:item.project.timeline.clips.size();
            String kind=file?(item.mime.startsWith("image/")?"Cover":"Video"):clips+(clips==1?" clip":" clips");
            String date=android.text.format.DateUtils.getRelativeTimeSpanString(item.modified,
                System.currentTimeMillis(),android.text.format.DateUtils.MINUTE_IN_MILLIS).toString();
            String group=file?"":Workspace.folder(editor,item.project);
            detail.setText((group.isEmpty()?"":group+" · ")+kind+"  ·  "+date);
            badge.setText(item.duration>0?String.format(Locale.US,"%d:%02d",item.duration/60000,item.duration/1000%60):kind);
            more.setVisibility(item.recovery?GONE:VISIBLE);
            if(item.recovery){
                detail.setText("Damaged project · Tap to recover a copy");
                setOnClickListener(v->editor.restoreCopy(item.project));
                more.setOnClickListener(null);
                thumbnail(item,image);
                return;
            }
            setContentDescription(!file&&editor.drafts().dirty(item.project.id)?"Save failed. Open project to retry.":null);
            setOnClickListener(v->{if(file)external(item,false);else editor.open(item.project);});
            more.setContentDescription((file?"Share ":"Manage ")+item.name);
            more.setOnClickListener(v->{if(file)external(item,true);else editor.manage(item.project);});
            thumbnail(item,image);
        }
    }
    private void thumbnail(Entry item,ImageView target){
        int at=item.project==null?0:item.project.timeline.clips.get(0).from;
        String key=item.uri+"#"+at;
        Bitmap existing=covers.get(key);
        if(key.equals(target.getTag()))return;
        target.setTag(key);target.setImageBitmap(existing);
        if(existing!=null)return;
        editor.io.execute(()->{
            if(editor.library!=this)return;
            try{
                Bitmap b;
                if(item.project==null){
                    b=editor.getContentResolver().loadThumbnail(item.uri,new android.util.Size(320,240),null);
                }else if(item.project.timeline.clips.get(0).photo()){
                    b=Photos.read(editor,item.uri,320);
                }else try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
                    r.setDataSource(editor,item.uri);
                    b=r.getScaledFrameAtTime(at*1000L,MediaMetadataRetriever.OPTION_CLOSEST,320,320);
                }
                if(b!=null)editor.main.post(()->{
                    if(editor.library!=this)return;
                    covers.put(key,b);
                    if(key.equals(target.getTag()))target.setImageBitmap(b);
                });
            }catch(Exception ignored){/* Keep the film icon for inaccessible media. */}
        });
    }
    private void external(Entry item,boolean share){
        Intent i=new Intent(share?Intent.ACTION_SEND:Intent.ACTION_VIEW);
        if(share)i.setType(item.mime).putExtra(Intent.EXTRA_STREAM,item.uri);
        else i.setDataAndType(item.uri,item.mime);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{editor.startActivity(share?Intent.createChooser(i,"Share export"):i);}
        catch(Exception ex){editor.toast("No app could open that export.");}
    }
    private void about(){
        LinearLayout content=editor.column();
        Dialog sheet=editor.panel("Dahlia   v"+version,content);
        editor.button(content,"About Dahlia by Roku",false,()->{sheet.dismiss();new PreferencesPage(editor).about();});
        editor.label(content,"Projects stay on this device. Keep your original photos, videos and audio available.",15,72);
        editor.label(content,"Videos save to Movies/Dahlia and covers to Pictures/Dahlia.",14,56);
        editor.button(content,"Settings",true,()->{sheet.dismiss();editor.settings();});
        editor.button(content,"Quick guide",false,()->{sheet.dismiss();guide();});
        sheet.show();
    }
    private void guide(){
        LinearLayout content=editor.column();
        Dialog sheet=editor.panel("Your first edit",content);
        for(String step:new String[]{"1    Start with photos or videos. The first item sets the frame.",
                "2    Drag the timeline to a cut and tap Split. Hold a clip and drag to reorder.",
                "3    Tap a clip for its tools. Swipe the toolbar to find overlays, music and titles.",
                "4    Tap Export for an MP4 or Cover for a still image."})
            editor.label(content,step,15,64).setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        editor.button(content,"New project",true,()->{sheet.dismiss();editor.pick(Editor.VIDEO);});
        sheet.show();
    }

    private static final class Symbol extends View {
        final int kind;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Symbol(Context c,int kind){super(c);this.kind=kind;}
        @Override protected void onDraw(Canvas c){
            c.save();
            c.scale(getWidth()/48f,getHeight()/48f);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);
            p.setColor(((Editor)getContext()).palette.accent);p.setStrokeWidth(1.7f);
            if(kind==4){
                c.drawCircle(24,24,4,p);c.drawCircle(24,24,9,p);
                p.setStrokeWidth(3);
                for(int i=0;i<8;i++){c.drawLine(24,13,24,15,p);c.rotate(45,24,24);}
            }else if(kind==0){
                for(int i=0;i<3;i++)c.drawLine(15+i*3,18+6*i,33-i*3,18+6*i,p);
            }else if(kind==1){
                p.setColor(((Editor)getContext()).palette.onFill);p.setStrokeWidth(2.4f);
                c.drawLine(14,24,34,24,p);c.drawLine(24,14,24,34,p);
            }else{
                p.setStrokeWidth(1.1f);p.setColor(0xff626262);
                c.rotate(-13,24,24);c.drawRoundRect(6,10,38,34,5,5,p);
                c.rotate(21,24,24);
                p.setStyle(Paint.Style.FILL);p.setColor(0xff151515);c.drawRoundRect(10,13,42,37,5,5,p);
                p.setStyle(Paint.Style.STROKE);p.setColor(0xffc7c7c7);c.drawRoundRect(10,13,42,37,5,5,p);
                if(kind==2){
                    Path t=new Path();t.moveTo(23,20);t.lineTo(31,25);t.lineTo(23,30);t.close();
                    p.setStyle(Paint.Style.FILL);c.drawPath(t,p);
                }else{
                    c.drawLine(26,20,26,30,p);c.drawLine(22,26,26,30,p);c.drawLine(30,26,26,30,p);
                }
            }
            c.restore();
        }
    }
}
