package dev.dahlia.editor;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import androidx.core.graphics.PathParser;
import static android.view.ViewGroup.LayoutParams.*;

/** The editing workspace. Its children share the screen-safe area supplied by Editor. */
final class Studio extends ViewGroup {
    static final String SEARCH="M17 10A7 7 0 1 1 3 10A7 7 0 1 1 17 10M15 15L21 21";
    static final String BACK="M20 12H4M12 4L4 12L12 20", CLOSE="M5 5L19 19M19 5L5 19",
        ADD="M4 12H20M12 4V20",
        PLAY="M6 3L20 12L6 21Z", PAUSE="M8 4V20M16 4V20",
        FULL="M3 9V3H9M15 3H21V9M21 15V21H15M9 21H3V15",
        SMALL="M3 9H9V3M15 3V9H21M21 15H15V21M9 21V15H3",
        UNDO="M9 4L3 10L9 16M4 10H14Q21 10 21 17V19",
        REDO="M15 4L21 10L15 16M20 10H10Q3 10 3 17V19",
        MARK="M6 3H18V21L12 16L6 21ZM9 9H15M12 6V12",
        CUT="M9 6A3.5 3.5 0 1 1 2 6A3.5 3.5 0 1 1 9 6M9 18A3.5 3.5 0 1 1 2 18A3.5 3.5 0 1 1 9 18M8 8L21 20M8 16L21 4",
        SPLIT="M8 5H3V19H8M16 5H21V19H16M12 2V22",
        AUDIO="M9 17V5L20 3V15M9 17C9 21 2 22 2 18C2 15 6 14 9 15M20 15C20 19 13 20 13 16C13 13 17 12 20 13",
        TYPE="M4 7V4H20V7M12 4V20M8 20H16",
        STACK="M2 8L12 3L22 8L12 13ZM2 12L12 17L22 12M2 16L12 21L22 16",
        STICK="M3 6Q3 3 6 3H18Q21 3 21 6V14L14 21H6Q3 21 3 18ZM14 21V17Q14 14 17 14H21M8 8V9M15 8V9M8 12Q10 15 13 13",
        COVER="M3 4H21V20H3ZM3 17L9 11L13 15L16 12L21 17M16 8A1 1 0 1 1 14 8A1 1 0 1 1 16 8",
        HELP="M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12M9 9C9 5 16 5 15 9C15 11 12 11 12 14M12 17V17.3";

    final Editor e;
    final boolean alternate;
    final LinearLayout shortcuts;
    int rail,stripHeight;
    void shortKey(String label,String icon,Runnable run){
        TextView key=key(label,icon,true,run);
        key.setBackground(surface(e.palette.card,12));
        key.setTextSize(10);
        if(!e.enabled("toolLabels"))key.setText("");
        shortcuts.addView(key);
    }
    void layerTools(int index,Layer selected){
        if(!alternate)return;
        buttons.removeAllViews();dock.scrollTo(0,0);
        addKey(buttons,"Back",BACK,this::standard);
        addKey(buttons,"Edit layer",STACK,()->{if(e.stage.layers[index]==selected)e.editLayer(index);});
        addKey(buttons,"Animate",COVER,()->{if(e.stage.layers[index]==selected)new KeyPanel(e,index,selected).open();});
        addKey(buttons,selected.hidden?"Show":"Hide",FULL,()->{
            if(e.stage.layers[index]!=selected)return;
            selected.hidden=!selected.hidden;e.update();layerTools(index,selected);
        });
        addKey(buttons,"Tracks",STACK,e.strip::tracks);
    }
    final LinearLayout header;
    final HorizontalScrollView dock;
    final LinearLayout toolbar;
    final FrameLayout transport;
    final TextView expand,quality;
    boolean expanded;
    private final float density;

    private final class Glyph extends Drawable {
        final Path path;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(String data){
            path=PathParser.createPathFromPathData(data);
            p.setStrokeWidth(1.7f);p.setColor(e.palette.accent);
            p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
        }
        @Override public void draw(Canvas c){
            Rect r=getBounds();c.save();c.translate(r.left,r.top);c.scale(r.width()/24f,r.height()/24f);
            p.setColor(e.palette.accent);c.drawPath(path,p);c.restore();
        }
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        @Override public void setAlpha(int alpha){p.setAlpha(alpha);}
        @Override public void setColorFilter(ColorFilter filter){p.setColorFilter(filter);}
    }
    private int dp(int n){return Math.round(n*density);}
    private RippleDrawable surface(int color,int radius){
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(dp(radius));bg.setColor(color);
        GradientDrawable mask=new GradientDrawable();mask.setColor(Color.WHITE);mask.setCornerRadius(dp(radius));
        return new RippleDrawable(ColorStateList.valueOf(0x44aaaaaa),bg,mask);
    }
    void icon(TextView v,String path,int size){
        Glyph g=new Glyph(path);
        g.setBounds(0,0,dp(size),dp(size));
        v.setCompoundDrawables(null,g,null,null);
    }
    TextView key(String name,String path,boolean caption,Runnable run){
        TextView v=new TextView(e){
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
                super.onSizeChanged(w,h,oldW,oldH);
                if(!caption)return;
                int gap=dp(3),height=Math.max(0,h-(getText().length()==0?0:getLineHeight()+gap));
                int side=Math.min(dp(21),height);
                if(path!=null)icon(this,path,Math.max(1,Math.round(side/density)));
                int margin=(height-side)/2;
                setPadding(getPaddingLeft(),margin,getPaddingRight(),margin);
            }
        };
        v.setSingleLine();v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setTextColor(e.palette.text);v.setTextSize(11);v.setGravity(Gravity.CENTER);
        v.setIncludeFontPadding(false);
        v.setContentDescription(name);v.setOnClickListener(x->run.run());
        v.setBackground(surface(Color.TRANSPARENT,12));
        if(path!=null){
            if(caption){v.setText(name);v.setCompoundDrawablePadding(dp(3));}
            icon(v,path,caption?23:21);
            if(!caption)v.setPadding(0,dp(13),0,0);
        }
        return v;
    }
    void playing(boolean active){
        icon(e.play,active?PAUSE:PLAY,24);
        e.play.setContentDescription(active?"Pause":"Play");
    }
    void qualityLabel(){
        String label=e.draft.resolution==0?"Original":e.draft.resolution+"p";
        quality.setText(label+"  ▾");
        quality.setContentDescription("Export resolution, "+label);
    }
    Studio(Editor e){
        super(e);this.e=e;density=getResources().getDisplayMetrics().density;
        alternate=e.prefs().getBoolean("studio",false);
        shortcuts=new LinearLayout(e);
        if(alternate){
            shortKey("Media",ADD,()->e.pick(Editor.ADD));
            shortKey("Layers",STACK,()->new LayerPanel(e).show());
            shortKey("Audio",AUDIO,e::audioPanel);
            shortKey("Previous","M5 4V20M19 4L8 12L19 20Z",()->e.seek(QuickEdits.step(e.strip.getProgress(),e.gridFps(),-1,e.duration)));
            shortKey("Next","M19 4V20M5 4L16 12L5 20Z",()->e.seek(QuickEdits.step(e.strip.getProgress(),e.gridFps(),1,e.duration)));
            shortKey("Find",SEARCH,()->EditorTools.search(this));
            addView(shortcuts);
        }
        setBackgroundColor(0xff0b0b0d);
        header=new LinearLayout(e);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(4),0,dp(10),0);
        header.addView(key("Back to projects",BACK,false,e::leave),dp(48),dp(48));
        header.addView(key("Editor guide",HELP,false,e::editorGuide),dp(48),dp(48));
        e.saveState=new TextView(e);e.saveState.setTextSize(11);e.saveState.setGravity(Gravity.CENTER);
        e.saveState.setContentDescription("Draft status and recovery");
        e.saveState.setOnClickListener(v->e.saveOptions());
        header.addView(e.saveState,new LinearLayout.LayoutParams(0,dp(48),1));
        quality=key("Resolution",null,false,e::chooseQuality);
        quality.setTextSize(13);quality.setTypeface(Typeface.DEFAULT_BOLD);
        quality.setBackground(surface(0xff302239,11));
        qualityLabel();
        header.addView(quality,dp(96),dp(40));
        header.addView(new Space(e),dp(8),1);
        e.save=key("Export",null,false,()->e.export(false));
        e.save.setText("Export");e.save.setTextSize(14);e.save.setTypeface(Typeface.DEFAULT_BOLD);
        e.save.setBackground(surface(e.palette.fill,11));e.save.setTextColor(e.palette.onFill);
        header.addView(e.save,dp(77),dp(40));
        addView(header);
        addView(e.stage);
        transport=new FrameLayout(e);
        transport.setBackgroundColor(0xff101012);
        expand=key("Expand preview",FULL,false,this::toggleFull);
        transport.addView(expand,new FrameLayout.LayoutParams(dp(46),MATCH_PARENT,Gravity.LEFT));
        e.clock=new TextView(e){
            final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                String value=getText().toString();
                ink.setTypeface(Typeface.create("sans-serif-medium",0));
                ink.setTextSize(dp(11));
                float ratio=(getWidth()-dp(4))/Math.max(1,ink.measureText(value));
                if(ratio<1)ink.setTextSize(ink.getTextSize()*ratio);
                float y=(getHeight()-ink.ascent()-ink.descent())/2;
                int split=Math.max(0,value.indexOf(" / "));
                ink.setColor(e.palette.accent);
                c.drawText(value,0,split,dp(2),y,ink);
                ink.setColor(e.palette.muted);
                c.drawText(value,split,value.length(),dp(2)+ink.measureText(value,0,split),y,ink);
            }
        };
        e.clock.setContentDescription("Fine seek");
        e.clock.setOnClickListener(v->e.fineSeek());
        e.clock.setBackground(surface(Color.TRANSPARENT,12));
        FrameLayout.LayoutParams clockPos=new FrameLayout.LayoutParams(dp(82),MATCH_PARENT,Gravity.LEFT);
        clockPos.leftMargin=dp(44);
        transport.addView(e.clock,clockPos);
        e.play=key("Play",PLAY,false,e::toggle);
        e.play.setPadding(0,dp(12),0,0);
        transport.addView(e.play,new FrameLayout.LayoutParams(dp(52),MATCH_PARENT,Gravity.CENTER));
        LinearLayout end=new LinearLayout(e);
        TextView mark=key("Markers",MARK,false,e::markersPanel);
        mark.setOnLongClickListener(v->{e.toggleMarker();return true;});
        end.addView(mark,dp(42),MATCH_PARENT);
        e.undo=key("Undo edit",UNDO,false,()->e.step(false));
        e.redo=key("Redo edit",REDO,false,()->e.step(true));
        end.addView(e.undo,dp(42),MATCH_PARENT);
        end.addView(e.redo,dp(42),MATCH_PARENT);
        transport.addView(end,new FrameLayout.LayoutParams(WRAP_CONTENT,MATCH_PARENT,Gravity.RIGHT));
        addView(transport);
        addView(e.strip);
        dock=new HorizontalScrollView(e);
        dock.setHorizontalScrollBarEnabled(true);
        dock.setScrollBarSize(dp(2));
        dock.setHorizontalFadingEdgeEnabled(true);
        dock.setFadingEdgeLength(dp(14));
        dock.setFillViewport(true);
        buttons=new LinearLayout(e);
        dock.addView(buttons,WRAP_CONTENT,MATCH_PARENT);
        standard();
        toolbar=new LinearLayout(e);
        toolbar.setBackgroundColor(0xff101012);
        addKey(toolbar,"Assets",ADD,e::layersPanel);
        toolbar.addView(dock,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        toolbar.getChildAt(0).setLayoutParams(new LinearLayout.LayoutParams(dp(68),MATCH_PARENT));
        addView(toolbar);
    }
    final LinearLayout buttons;
    void gradingKeys(){
        addKey(buttons,"Adjust","M3 6H7M11 6H21M3 12H13M17 12H21M3 18H7M11 18H21M9 4V8M15 10V14M9 16V20",()->Adjust.open(e,false));
        addKey(buttons,"Entrance","M4 4H20V20H4Z M12 17V7M7 12L12 7L17 12",()->Adjust.open(e,true));
    }
    final java.util.ArrayList<TextView> tools=new java.util.ArrayList<>();
    void customize(){
        e.pause();
        LinearLayout page=e.column();android.app.Dialog box=e.panel("Customize toolbar",page);
        e.label(page,"Check tools to show them. Tap ↑ to move one to the front. Assets and Customize stay accessible.",14,78);
        for(TextView tool:tools){
            String name=tool.getText().toString();
            LinearLayout row=e.row(page);
            CheckBox check=QuickEdits.check(e,row,name,e.enabled("tool:"+name));
            check.setLayoutParams(new LinearLayout.LayoutParams(0,dp(52),3));
            check.setOnCheckedChangeListener((v,on)->e.prefs().edit().putBoolean("tool:"+name,on).apply());
            e.button(row,"↑",false,()->{
                e.prefs().edit().putLong("rank:"+name,System.currentTimeMillis()).putBoolean("tool:"+name,true).apply();
                box.dismiss();standard();customize();
            }).setContentDescription("Move "+name+" to front");
        }
        e.button(page,"Reset toolbar",false,()->{
            android.content.SharedPreferences.Editor edit=e.prefs().edit();
            for(TextView v:tools)edit.remove("rank:"+v.getText()).remove("tool:"+v.getText());
            edit.apply();box.dismiss();
        });
        box.setOnDismissListener(x->{if(e.studio==this)standard();});box.show();
    }
    void compare(boolean before){
        if(e.stage==null||e.studio!=this||e.stage.before==before)return;
        e.stage.compare(before);e.showTime(e.strip.getProgress());
        if(e.blurFeed!=null&&!e.player.isPlaying())e.seekVideo(e.strip.getProgress());
    }
    void standard(){
        buttons.removeAllViews();dock.scrollTo(0,0);
        addKey(buttons,"Edit",CUT,e::clipsPanel);
        addKey(buttons,"Animate",COVER,()->new KeyPanel(e,e.draft.timeline.index(e.strip.getProgress()),null).open());
        addKey(buttons,"Layers",STACK,()->new LayerPanel(e).show());
        addKey(buttons,"Captions",TYPE,()->Captions.show(e));
        addKey(buttons,"Compare",FULL,()->compare(!e.stage.before));
        TextView compare=(TextView)buttons.getChildAt(buttons.getChildCount()-1);
        compare.setContentDescription("Hold to see original");
        compare.setOnTouchListener((v,event)->{
            int a=event.getActionMasked();
            if(a==MotionEvent.ACTION_DOWN)compare(true);
            if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL)compare(false);
            return true;
        });
        addKey(buttons,"Tracks",STACK,e.strip::tracks);
        addKey(buttons,"Frames",FULL,e::fineSeek);
        addKey(buttons,"Split",SPLIT,()->e.edit("Split"));
        addKey(buttons,"Audio",AUDIO,e::audioPanel);
        addKey(buttons,"Text",TYPE,e::textMenu);
        gradingKeys();
        addKey(buttons,"Stickers",STICK,()->e.editLayer(3));
        addKey(buttons,"Add clip",ADD,()->e.pick(Editor.ADD));
        addKey(buttons,"Cover",COVER,()->e.export(true));
        addKey(buttons,"Canvas",FULL,e::frameMenu);
        addKey(buttons,"Settings",HELP,e::settings);
        tools.clear();
        for(int i=0;i<buttons.getChildCount();i++)tools.add((TextView)buttons.getChildAt(i));
        tools.sort((a,b)->Long.compare(e.prefs().getLong("rank:"+b.getText(),0),e.prefs().getLong("rank:"+a.getText(),0)));
        buttons.removeAllViews();
        for(TextView v:tools)if(e.enabled("tool:"+v.getText()))buttons.addView(v);
        addKey(buttons,"Find",SEARCH,()->EditorTools.search(this));
        addKey(buttons,"Customize",HELP,this::customize);
    }
    void clipTools(){
        buttons.removeAllViews();dock.scrollTo(0,0);
        addKey(buttons,"Back",BACK,this::standard);
        addKey(buttons,"Animate",COVER,()->new KeyPanel(e,e.draft.timeline.index(e.strip.getProgress()),null).open());
        addKey(buttons,"Frames",FULL,e::fineSeek);
        gradingKeys();
        addKey(buttons,"Edit",FULL,()->e.settingsForClip(e.draft.timeline.index(e.strip.getProgress()),e.draft.timeline.clips.get(e.draft.timeline.index(e.strip.getProgress()))));
        addKey(buttons,"Trim",CUT,e::clipsPanel);
        addKey(buttons,"Select",STACK,()->QuickEdits.show(e,false));
        addKey(buttons,"Copy style",COVER,()->QuickEdits.show(e,true));
        for(String action:new String[]{"Split","Duplicate","Delete"})addKey(buttons,action,action.equals("Split")?SPLIT:action.equals("Delete")?CLOSE:STACK,()->e.edit(action));
    }
    void addKey(LinearLayout parent,String label,String path,Runnable run){
        TextView v=key(label,path,true,run);
        v.setPadding(dp(6),dp(11),dp(6),dp(5));
        if(!e.enabled("toolLabels")){v.setTextSize(0);v.setCompoundDrawablePadding(0);v.setTooltipText(label);}
        v.setMinWidth(dp(61));
        parent.addView(v,new LinearLayout.LayoutParams(WRAP_CONTENT,MATCH_PARENT,1));
    }
    void tint(View view){
        if(view instanceof TextView)((TextView)view).setTextColor(e.palette.text);
        if(view instanceof ViewGroup){
            ViewGroup g=(ViewGroup)view;
            for(int i=0;i<g.getChildCount();i++)tint(g.getChildAt(i));
        }
        view.invalidate();
    }
    void recolor(){
        Palette p=e.palette;
        setBackgroundColor(p.base);
        for(View area:new View[]{header,transport,toolbar,shortcuts}){
            area.setBackgroundColor(p.base);tint(area);
        }
        for(int i=0;i<shortcuts.getChildCount();i++)shortcuts.getChildAt(i).setBackground(surface(p.card,12));
        quality.setBackground(surface(p.card,11));
        e.save.setBackground(surface(p.fill,11));e.save.setTextColor(p.onFill);
        e.strip.setBackgroundColor(p.base);e.strip.invalidate();
    }
    LinearLayout composer;
    EditText input;
    Typography typography;
    void renderTitle(){
        String value=input.getText().toString().trim();
        try{e.stage.preview=value.isEmpty()?null:Layer.styled(value,typography.style.data(),e.fonts);}
        catch(org.json.JSONException ex){e.stage.preview=null;}
        e.stage.refresh();
    }
    void compose(){
        e.pause();
        composer=e.column();
        LinearLayout entry=new LinearLayout(e);
        entry.setBaselineAligned(false);entry.setGravity(Gravity.CENTER_VERTICAL);
        composer.addView(entry,-1,dp(50));
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setBackgroundColor(e.palette.base);
        composer.setPadding(dp(6),dp(6),dp(6),dp(6));
        input=new EditText(e);
        input.setHint("Type a title");
        input.setTextColor(e.palette.text);input.setHintTextColor(e.palette.muted);
        input.setTextSize(17);input.setSingleLine(false);input.setMaxLines(3);input.setHorizontallyScrolling(false);
        input.setBackground(surface(e.palette.card,14));
        input.setPadding(dp(14),0,dp(10),0);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        TextView cancel=key("Cancel title",CLOSE,false,()->finishText(false));
        entry.addView(cancel,dp(46),dp(48));
        entry.addView(input,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView done=key("Apply title",null,false,()->finishText(true));
        done.setText("Done");done.setTextSize(15);done.setBackground(surface(e.palette.fill,14));done.setTextColor(e.palette.onFill);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(66),dp(46));lp.leftMargin=dp(8);
        entry.addView(done,lp);
        typography=new Typography(e,this::renderTitle);
        composer.addView(typography,new LinearLayout.LayoutParams(-1,0,1));
        addView(composer);
        for(View v:new View[]{header,toolbar,transport,e.strip,shortcuts})v.setVisibility(GONE);
        e.stage.composingIndex=e.textSlot;e.stage.composing=true;
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable value){
                String s=value.toString().trim();
                done.setEnabled(!s.isEmpty());done.setAlpha(done.isEnabled()?1:.4f);
                renderTitle();
            }
        });
        input.setText(e.draft.content(e.textSlot));input.selectAll();input.requestFocus();
        input.post(()->{if(input!=null)e.getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(input,0);});
    }
    void finishText(boolean commit){
        if(input==null)return;
        if(commit){
            if(e.stage.preview==null)return;
            String title=input.getText().toString().trim();
            if(e.stage.preview.cues!=null){
                if(title.length()>1024||title.split("\n").length>12){e.toast("Shorten this caption");return;}
                try{e.stage.preview.cues.getJSONArray(0).put(2,title);}catch(org.json.JSONException bad){return;}
            }
            e.draft.content(e.textSlot,title);
            e.title=e.draft.title;
            e.stage.layers[e.textSlot]=e.stage.preview;
        }
        e.stage.composing=false;e.stage.preview=null;
        e.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        removeView(composer);composer=null;input=null;typography=null;
        for(View v:new View[]{header,toolbar,transport,e.strip,shortcuts})v.setVisibility(VISIBLE);
        e.applyInsets();e.update();requestApplyInsets();
    }
    void gestures(){
        // Stage sees unclaimed touches after the overlay canvas gets first refusal.
        e.stage.setOnTouchListener(new PreviewGestures(e));
    }
    void toggleFull(){
        expanded=!expanded;
        gestures();
        icon(expand,expanded?SMALL:FULL,21);
        expand.setContentDescription(expanded?"Restore editor":"Expand preview");
        for(View v:new View[]{e.strip,toolbar,header})v.setVisibility(expanded?GONE:VISIBLE);
        shortcuts.setVisibility(expanded?GONE:VISIBLE);
        requestLayout();
    }
    private void measure(View v,int w,int h){
        v.measure(MeasureSpec.makeMeasureSpec(Math.max(1,w),MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(Math.max(1,h),MeasureSpec.EXACTLY));
    }
    @Override protected void onMeasure(int width,int height){
        int w=MeasureSpec.getSize(width),h=MeasureSpec.getSize(height);
        if(composer!=null){
            int panel=Math.min(dp(348),Math.max(dp(118),h/2));
            measure(composer,w,panel);measure(e.stage,w,h-panel);setMeasuredDimension(w,h);return;
        }
        int head=expanded?0:dp(54),bottom=expanded?0:dp(68),bar=dp(48);
        int available=h-head-bottom;
        boolean side=!expanded && w>h && w>=dp(556);
        rail=alternate&&side&&available>=dp(288)&&w>=dp(650)?dp(74):0;
        stripHeight=alternate&&!expanded&&rail==0&&available>=dp(270)?dp(62):0;
        if(alternate){
            boolean vertical=rail>0;
            shortcuts.setVisibility(vertical||stripHeight>0?VISIBLE:GONE);
            shortcuts.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
            for(int i=0;i<shortcuts.getChildCount();i++){
                LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)shortcuts.getChildAt(i).getLayoutParams();
                lp.width=vertical?MATCH_PARENT:0;lp.height=vertical?0:MATCH_PARENT;lp.weight=1;
                lp.setMargins(dp(2),dp(1),dp(2),dp(1));
            }
            measure(shortcuts,vertical?rail:w,vertical?available:stripHeight);
        }
        available-=stripHeight;
        int panel=side?Math.max(dp(300),(w-rail)/2):w;
        int tracks=expanded?0:side?available-bar:Math.min(dp(242),Math.round((available-bar)*.41f));
        measure(header,w,head);
        measure(e.stage,side?w-rail-panel:w,side?available:available-tracks-bar);
        e.clock.getLayoutParams().width=Math.min(dp(105),Math.max(dp(65),panel/2-dp(72)));
        measure(transport,panel,bar);
        measure(e.strip,panel,tracks);
        measure(toolbar,w,bottom);
        setMeasuredDimension(w,h);
    }
    private void place(View v,int x,int y){v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());}
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        if(composer!=null){place(e.stage,0,0);place(composer,0,e.stage.getBottom());return;}
        int w=r-l,top=expanded?0:header.getMeasuredHeight(),x=w-rail-transport.getMeasuredWidth();
        if(!expanded)place(header,0,0);
        place(e.stage,0,top);
        int y=x==0?e.stage.getBottom():top;
        if(alternate&&!expanded){
            place(shortcuts,rail>0?w-rail:0,y);
            y+=stripHeight;
        }
        place(transport,x,y);
        if(!expanded){place(e.strip,x,transport.getBottom());place(toolbar,0,b-t-toolbar.getMeasuredHeight());}
    }
}
