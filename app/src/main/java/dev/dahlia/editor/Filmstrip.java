package dev.dahlia.editor;

import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.util.LruCache;
import android.view.*;
import android.widget.SeekBar;
import java.util.*;

/** Project time is always under the fixed playhead. Only visible tiles are requested. */
final class Filmstrip extends SeekBar {
    static final int VIDEO=-1, AUDIO=-2;
    final Editor e;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final ScaleGestureDetector zoom;
    final LruCache<String,Bitmap> tiles=new LruCache<String,Bitmap>(8192){
        protected int sizeOf(String key,Bitmap b){return Math.max(1,b.getByteCount()/1024);}
    };
    final Set<String> missing=new HashSet<>();
    final float dp;
    final int slop;
    int start,end;
    Object selected;
    int selectedClip=-1;
    private int freeTime(double t){return (int)Math.max(0,Math.min(Integer.MAX_VALUE-1L,Math.round(t)));}
    private int dragEnd;
    private void highlight(Canvas c,float left,float top,float right,float bottom){
        if(right<=left)return;
        int accent=e.palette.marker;
        fill(c,left,top,right,bottom,(accent&0xffffff)|0x44000000,4);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp*3);p.setColor(e.palette.light?Color.BLACK:Color.WHITE);
        c.drawRoundRect(left+dp,top+dp,right-dp,bottom-dp,4*dp,4*dp,p);
        p.setStrokeWidth(dp*2);p.setColor(accent);
        c.drawRoundRect(left+dp,top+dp,right-dp,bottom-dp,4*dp,4*dp,p);
        p.setStyle(Paint.Style.FILL);
    }
    private void handles(Canvas c,float a,float top,float b,float bottom){
        highlight(c,a,top,b,bottom);
        float w=Math.min(14*dp,(b-a)*.28f),mid=(top+bottom)/2;
        if(w<=0)return;
        for(int i=0;i<2;i++){
            float x=i==0?a:b-w;
            fill(c,x,top,x+w,bottom,e.palette.accent,3);
            fill(c,x+w*.4f,mid-6*dp,x+w*.6f,mid+6*dp,e.palette.base,1);
        }
    }
    int prevIn;
    Timeline timeline;
    Wave wave;
    Layer[] layers;
    volatile boolean stopped;
    boolean fetching,dragging,pinching;
    float downX,downY,unit;
    int origin;
    float scrubAnchor;
    int scrubAt(float x){
        double raw=origin+(scrubAnchor-x)/unit;
        // Reverse immediately after dragging past a boundary.
        if(raw<0||raw>getMax()){origin=clampTime(raw);scrubAnchor=x;}
        return snapPlayhead(clampTime(raw));
    }
    boolean preciseDrag(float x){
        return Math.abs(x-downX)<Math.min(40*dp,unit*500);
    }
    Layer moving;
    int source=-1,destination=-1,latched=-1;
    float scroll,downScroll;
    boolean vertical;
    private VelocityTracker velocity;
    private android.animation.ValueAnimator glide;
    private boolean caught;
    void dispose(){
        stopped=true;stopGlide();removeCallbacks(hold);
        if(velocity!=null){velocity.recycle();velocity=null;}
        tiles.evictAll();wave=null;
    }
    void stopGlide(){
        if(glide!=null){
            android.animation.ValueAnimator old=glide;
            glide=null;
            old.cancel();
            if(!stopped && e.strip==this)e.finishScrub();
        }
    }
    static int glideMs(float speedDp){
        return Math.abs(speedDp)<360?0:Math.min(440,Math.round(Math.abs(speedDp)*.24f));
    }
    private void coast(float speed){
        int ms=glideMs(speed/dp);
        if(ms==0 || !e.enabled("Timeline momentum") || !android.animation.ValueAnimator.areAnimatorsEnabled())return;
        int start=getProgress(), target=clampTime(start-speed*ms/(2000.0*unit));
        if(start==target)return;
        glide=android.animation.ValueAnimator.ofInt(start,target);
        glide.setInterpolator(new android.view.animation.DecelerateInterpolator());
        glide.setDuration(ms);
        glide.addUpdateListener(a->{
            if(stopped || e.strip!=this){stopGlide();return;}
            int t=(int)a.getAnimatedValue();
            if(a.getAnimatedFraction()>=1)t=snapPlayhead(t);
            if(t!=getProgress())e.scrub(t);
        });
        glide.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator a){
                if(glide==a){glide=null;e.finishScrub();e.persist();}
            }
        });
        glide.start();
    }
    int snap(int t){return snap(t,5*dp,false);}
    int snapPlayhead(int t){
        // Keep the first and last frame reachable even at minimum zoom.
        return snap(t,Math.min(5*dp,unit*500f/e.gridFps()),true);
    }
    private int snap(int t,float radius,boolean playhead){
        boolean markers=e.enabled("Snap to cuts and markers");
        int closest=-1;
        float best=radius;
        if(markers)for(int v:timeline.offsets){
            float distance=Math.abs(t-v)*unit;
            if(distance<best){closest=v;best=distance;}
        }
        if(markers)for(int v:e.draft.markers){
            float distance=Math.abs(t-v)*unit;
            if(v<=getMax() && distance<best){closest=v;best=distance;}
        }
        if(e.draft.mix.snap)for(Integer beat:new Integer[]{e.draft.mix.beats.floor(t),e.draft.mix.beats.ceiling(t)}){
            if(beat==null||beat>getMax())continue;
            float distance=Math.abs(t-beat)*unit;
            if(distance<best){closest=beat;best=distance;}
        }
        if(playhead&&closest!=t&&(closest==0||closest==getMax()))closest=-1;
        if(closest>=0 && latched!=closest)e.pulse();
        latched=closest;return closest<0?t:closest;
    }
    float maxScroll(){return Math.max(0,ruler+mainH+rowH*(count-1)-getHeight());}

    private Sound audioDrag;
    private int oldAt,oldOffset,oldLength;
    int prevStart,prevEnd,edge;
    private final Runnable hold=this::beginLayerDrag;

    void beginLayerDrag(){
        if(stopped || dragging || pinching || !e.seeking || downY<ruler)return;
        rows();
        if(downY>=ruler && downY<ruler+mainH && downX>=x(0) && downX<=x(timeline.total)){
            selected=null;selectedClip=source=destination=timeline.index(timeAt(downX));e.pulse();invalidate();return;
        }
        int row=1+(int)Math.floor((downY+scroll-ruler-mainH)/rowH);
        if(row<1 || row>=count)return;
        if(lanes[row]<=-10){
            Sound s=e.draft.sounds.get(-10-lanes[row]);
            float a=x(s.at),b=x(Math.min(getMax(),s.at+s.ms));
            if(downX<a-10*dp || downX>b+10*dp || b<=a)return;
            float grip=Math.min(20*dp,(b-a)*.3f);
            edge=downX<=a+grip?-1:downX>=b-grip?1:0;
            selectedClip=-1;selected=audioDrag=s;oldAt=s.at;oldOffset=s.offset;oldLength=s.ms;
            e.pulse();invalidate();return;
        }
        int slot=hit(row,downX);
        if(slot<0)return;
        Layer l=layers[slot];
        if(l==null || l.locked)return;
        targetRow=l.row;
        float left=x(l.start),right=x(Math.min(l.end,getMax()));
        if(downX<left-10*dp || downX>right+10*dp || left>=right)return;
        selectedClip=-1;selected=moving=l;dragEnd=getMax();
        prevStart=l.start;prevEnd=l.end;prevIn=l.sourceIn;
        float grip=Math.min(20*dp,(right-left)*.35f);
        edge=downX<=left+grip?-1:downX>=right-grip?1:0;
        e.pulse();
        invalidate();
    }
    private void moveLayer(float cursor){
        int last=Math.min(dragEnd,prevEnd);
        int delta=Math.round((cursor-downX)/unit);
        if((moving==layers[2]||moving==layers[Layer.SECOND])&&moving.videoMs>0&&edge!=0){
            moving.start=prevStart;moving.end=prevEnd;moving.sourceIn=prevIn;
            if(edge<0)moving.trimStart(snap(freeTime((long)prevStart+delta)));
            else moving.trimEnd(snap(freeTime((long)last+delta)));
        }else if(edge<0)moving.start=Math.max(0,Math.min(last-1,snap(prevStart+delta)));
        else if(edge>0)moving.end=Math.max(prevStart+1,snap(freeTime((long)last+delta)));
        else {
            int target=snap(freeTime((long)prevStart+delta));
            if(prevEnd==Integer.MAX_VALUE){
                // Open-ended assets follow the project end as the start is moved.
                moving.start=Math.min(Integer.MAX_VALUE-1-(last-prevStart),target);
                moving.end=target>=dragEnd?moving.start+(last-prevStart):prevEnd;
            }else{
                int length=last-prevStart;
                moving.start=Math.min(Integer.MAX_VALUE-1-length,target);
                moving.end=moving.start==prevStart?prevEnd:moving.start+length;
            }
        }
        e.stage.refresh();
        invalidate();
    }
    private void cancelMove(){
        if(audioDrag!=null){
            audioDrag.at=oldAt;audioDrag.ms=oldLength;audioDrag.offset=oldOffset;
            audioDrag=null;invalidate();
        }
        if(moving==null)return;
        moving.start=prevStart;moving.end=prevEnd;moving.sourceIn=prevIn;moving=null;
        e.stage.refresh();invalidate();
    }
    final int[] lanes=new int[Rows.MAX+Layer.COUNT+8],positions=new int[lanes.length];
    int targetRow;
    // A body drag on a grouped layer commits all member offsets or none.
    boolean commitMove(){
        if(moving==null||targetRow==0)return true;
        int dt=moving.start-prevStart,dr=targetRow-moving.row;
        java.util.Map<Layer,int[]> prior=new java.util.HashMap<>();
        prior.put(moving,new int[]{moving.start,moving.end,moving.row});
        if(edge==0&&!moving.group.isEmpty())for(Layer l:layers)if(l!=null&&l!=moving&&l.group.equals(moving.group)){
            if(l.locked||l.row+dr<1||l.row+dr>e.draft.rows||(long)l.start+dt<0||
               (long)Math.min(l.end,getMax())+dt>=Integer.MAX_VALUE)return false;
            prior.put(l,new int[]{l.start,l.end,l.row});
        }
        for(Layer l:prior.keySet()){
            l.row+=dr;
            if(l==moving)continue;
            l.start+=dt;if(l.end!=Integer.MAX_VALUE)l.end+=dt;
        }
        for(Layer l:prior.keySet())if(!Rows.fits(layers,l,l.row)){
            for(Layer b:prior.keySet()){
                int[] old=prior.get(b);b.start=old[0];b.end=old[1];b.row=old[2];
            }
            return false;
        }
        return true;
    }
    int hitSlot(Layer l){for(int i=0;i<layers.length;i++)if(layers[i]==l)return i;return -1;}
    int hit(int index,float px){
        if(positions[index]==0)return lanes[index];
        if(selected instanceof Layer){
            Layer picked=(Layer)selected;
            if(picked.row==positions[index]&&px>=x(picked.start)-6*dp&&px<=x(Math.min(getMax(),picked.end))+6*dp){
                int id=hitSlot(picked);if(id>=0)return id;
            }
        }
        for(int i=0;i<layers.length;i++){
            Layer l=layers[i];
            if(l!=null&&l.row==positions[index]&&px>=x(l.start)&&px<=x(Math.min(getMax(),l.end)))return i;
        }
        return -3;
    }
    int count;
    float ruler,mainH,rowH;
    private final Path diamond=new Path();

    Filmstrip(Editor editor){
        super(editor);
        e=editor;dp=getResources().getDisplayMetrics().density;
        slop=ViewConfiguration.get(editor).getScaledTouchSlop();
        setContentDescription("Project timeline. Drag to scrub, pinch to zoom, tap a track to edit.");
        setPadding(0,0,0,0);setBackgroundColor(e.palette.base);setThumb(null);setProgressDrawable(null);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        unit=dp*.064f;
        zoom=new ScaleGestureDetector(editor,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScaleBegin(ScaleGestureDetector detector){pinching=true;return true;}
            @Override public boolean onScale(ScaleGestureDetector detector){
                unit=LayoutMath.clamp(unit*detector.getScaleFactor(),minScale(),dp*1.2f);
                invalidate();return true;
            }
        });
        zoom.setQuickScaleEnabled(false);
    }
    float minScale(){return Math.min(dp*.064f,getWidth()*.75f/Math.max(1,getMax()));}
    int timeAt(float x){return clampTime(getProgress()+(x-getWidth()/2f)/unit);}
    int clampTime(double t){return (int)Math.min(getMax(),Math.max(0,Math.round(t)));}
    float x(int t){return getWidth()/2f+(t-getProgress())*unit;}
    final java.util.HashSet<Integer> folded=new java.util.HashSet<>();
    // Sound indices shift after a deletion. Remember the sound, not the old lane number.
    final java.util.Set<Sound> foldedSounds=new java.util.HashSet<>();
    boolean collapsed(int id){
        return id<=-10?foldedSounds.contains(e.draft.sounds.get(-10-id)):folded.contains(id);
    }
    void collapse(int id,boolean hide){
        if(id<=-10){
            Sound s=e.draft.sounds.get(-10-id);
            if(hide)foldedSounds.add(s);else foldedSounds.remove(s);
        }else if(hide)folded.add(id);else folded.remove(id);
    }
    void tracks(){
        e.pause();
        android.widget.LinearLayout page=e.column();android.app.Dialog d=e.panel("Timeline tracks",page);
        e.label(page,"Checked tracks appear on the timeline. Collapsing a track keeps it in playback and export.",14,70);
        rows(true);
        int[] active=java.util.Arrays.copyOf(lanes,count);rows();
        for(int i=1;i<active.length;i++){
            int id=active[i];
            if(id==-3)continue;
            String label=id==AUDIO?"Audio":id<=-10?"Audio "+(-9-id):id==2?"Video overlay":id==Layer.SECOND?"Video overlay 2":StackTools.name(id);
            QuickEdits.check(e,page,label,!collapsed(id)).setOnCheckedChangeListener((v,on)->{
                collapse(id,!on);scroll=0;invalidate();
            });
        }
        e.button(page,"Show all",false,()->{folded.clear();foldedSounds.clear();scroll=0;invalidate();d.dismiss();});
        d.show();
    }
    void rows(){rows(false);}
    void rows(boolean showAll){
        count=0;
        java.util.Arrays.fill(positions,0);
        lanes[count++]=VIDEO;
        if(e.draft.rows>0){
            lanes[count++]=AUDIO;
            for(int r=e.draft.rows;r>0;r--){
                positions[count]=r;
                lanes[count]=-3;
                for(int i=0;i<layers.length;i++)if(layers[i]!=null&&layers[i].row==r){lanes[count]=i;break;}
                count++;
            }
            for(int i=0;i<e.draft.sounds.size();i++)lanes[count++]=-10-i;
        }else{
        if(layers[2]!=null)lanes[count++]=2;
        if(layers[Layer.SECOND]!=null)lanes[count++]=Layer.SECOND;
        if(layers[0]!=null)lanes[count++]=0;
        for(int i=4;i<=6;i+=2)if(layers[i]!=null)lanes[count++]=i;
        lanes[count++]=AUDIO;
        for(int i=0;i<e.draft.sounds.size();i++)lanes[count++]=-10-i;
        if(layers[1]!=null)lanes[count++]=1;
        for(int i:Layer.TEXT_SLOTS)if(i!=1 && i<layers.length && layers[i]!=null)lanes[count++]=i;
        if(layers[3]!=null)lanes[count++]=3;
        for(int j=StackTools.FIRST;j<=StackTools.ADJ;j++)if(layers[j]!=null)lanes[count++]=j;
        }
        if(!foldedSounds.isEmpty())foldedSounds.retainAll(e.draft.sounds);
        if(!folded.isEmpty())folded.removeIf(i->i>=0&&layers[i]==null);
        if(!showAll&&(!folded.isEmpty()||!foldedSounds.isEmpty())){
            int kept=1;
            for(int i=1;i<count;i++)if(!collapsed(lanes[i])){positions[kept]=positions[i];lanes[kept++]=lanes[i];}
            count=kept;
        }
        ruler=Math.min(dp*28,getHeight()*.15f);
        rowH=Math.max(32*dp,(getHeight()-ruler)/(count+.55f));
        mainH=rowH*1.55f;scroll=Math.min(scroll,maxScroll());
    }
    @Override public boolean onTouchEvent(MotionEvent ev){
        if(timeline==null || stopped)return false;
        float xpos=ev.getX(),y=ev.getY();
        if(ev.getActionMasked()==MotionEvent.ACTION_DOWN){
            caught=glide!=null;
            stopGlide();
            if(velocity!=null)velocity.recycle();
            velocity=VelocityTracker.obtain();
        }
        if(velocity!=null)velocity.addMovement(ev);
        zoom.onTouchEvent(ev);
        switch(ev.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                e.pause();e.seeking=true;
                postDelayed(hold,ViewConfiguration.getLongPressTimeout());
                downScroll=scroll;vertical=false;latched=-1;pinching=dragging=false;scrubAnchor=downX=xpos;downY=y;origin=getProgress();
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:if(source>=0)selectedClip=-1;source=-1;removeCallbacks(hold);cancelMove();pinching=true;break;
            case MotionEvent.ACTION_MOVE:
                if(source>=0){
                    destination=timeline.index(timeAt(xpos));
                    invalidate();break;
                }
                if(!pinching && !dragging && !vertical && moving==null && audioDrag==null
                    && Math.max(Math.abs(xpos-downX),Math.abs(y-downY))>slop){
                    rows();
                    int laneIndex=1+(int)Math.floor((downY+scroll-ruler-mainH)/rowH);
                    if(downY>=ruler+mainH && laneIndex>0 && laneIndex<count && ((lanes[laneIndex]<=-10&&Math.abs(xpos-downX)>Math.abs(y-downY)) || (hit(laneIndex,downX)>=0 && selected!=null && layers[hit(laneIndex,downX)]==selected))){
                        removeCallbacks(hold);beginLayerDrag();
                    }
                }
                if(audioDrag!=null){
                    int base=oldAt+(edge>0?oldLength:0);
                    int target=snap(freeTime(base+(xpos-downX)/unit));
                    audioDrag.drag(oldAt,oldOffset,oldLength,edge,target,Integer.MAX_VALUE-1);
                    invalidate();break;
                }
                if(moving!=null){
                    if(edge==0&&moving.row>0){
                        int dest=1+(int)Math.floor((y+scroll-ruler-mainH)/rowH);
                        targetRow=dest>0&&dest<count&&positions[dest]>0?positions[dest]:moving.row;
                    }
                    moveLayer(xpos);break;
                }
                if(!pinching){
                    boolean fine=downY<ruler||downY<ruler+mainH&&Math.abs(downX-getWidth()/2f)<=slop;
                    float threshold=fine?Math.min(slop,Math.max(dp,unit*500/e.gridFps())):slop;
                    if(Math.abs(xpos-downX)>threshold || Math.abs(y-downY)>slop)dragging=true;
                    if(dragging){
                        if(maxScroll()>0 && Math.abs(y-downY)>Math.abs(xpos-downX))vertical=true;
                        if(vertical){scroll=LayoutMath.clamp(downScroll+downY-y,0,maxScroll());invalidate();}
                        else e.scrub(scrubAt(xpos));
                    }
                }
                break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                removeCallbacks(hold);
                float speed=0;
                if(velocity!=null){
                    if(ev.getActionMasked()==MotionEvent.ACTION_UP && dragging && !vertical && !pinching && source<0 && moving==null && audioDrag==null && !preciseDrag(xpos)){
                        velocity.computeCurrentVelocity(1000,4200*dp);
                        speed=velocity.getXVelocity();
                    }
                    velocity.recycle();velocity=null;
                }
                e.seeking=false;
                if(source>=0){
                    int a=source,b=destination;source=destination=-1;dragging=true;
                    if(ev.getActionMasked()==MotionEvent.ACTION_UP && a!=b){
                        selectedClip=b;
                        Timeline next=timeline.move(a,b);e.change(next,next.offsets[b]);e.pulse();
                    }else if(ev.getActionMasked()==MotionEvent.ACTION_UP){
                        e.seek(Math.min(timeline.total-1,timeAt(downX)));
                        e.studio.clipTools();
                    }else{
                        selectedClip=-1;
                    }
                    invalidate();
                }
                if(ev.getActionMasked()==MotionEvent.ACTION_CANCEL)cancelMove();
                if(audioDrag!=null){dragging=true;audioDrag.fitFades();audioDrag.release();audioDrag=null;invalidate();}
                if(moving!=null&&!commitMove()){
                    dragging=true;cancelMove();e.toast("Move cancelled · check space and locks");
                }
                if(moving!=null){dragging=true;moving.row=targetRow;e.stage.refresh();if(Layer.video(hitSlot(moving))||!moving.group.isEmpty())e.alignOverlay();moving=null;invalidate();}
                getParent().requestDisallowInterceptTouchEvent(false);
                if(ev.getActionMasked()==MotionEvent.ACTION_UP && !pinching && !dragging && !caught){
                    rows();
                    int ms=timeAt(xpos);
                    if(y<ruler){
                        selected=null;selectedClip=-1;invalidate();
                        ms=snapPlayhead(ms);
                        e.seek(ms);
                    }else{
                        int row=y<ruler+mainH?0:1+(int)((y+scroll-ruler-mainH)/rowH);
                        int lane=row>=count?Integer.MIN_VALUE:hit(Math.max(0,row),xpos);
                        Object prior=selected;
                        if(lane==Integer.MIN_VALUE){selected=null;selectedClip=-1;invalidate();return true;}
                        selectedClip=-1;selected=null;
                        if(lane<=-10){
                            Sound s=e.draft.sounds.get(-10-lane);
                            if(xpos>=x(s.at)&&xpos<=x(s.at+s.ms))selected=s;
                        }else if(lane>=0){
                            Layer l=layers[lane];
                            if(l!=null&&xpos>=x(l.start)&&xpos<=x(Math.min(getMax(),l.end)))selected=l;
                        }
                        else if(lane==AUDIO)selected=e.song;
                        else if(lane==VIDEO&&xpos>=x(0)&&xpos<x(timeline.total))selectedClip=timeline.index(ms);
                        invalidate();
                        if(e.studio.alternate){
                            if(lane>=0&&selected instanceof Layer)e.studio.layerTools(lane,(Layer)selected);
                            else if(lane!=VIDEO||selectedClip<0)e.studio.standard();
                        }
                        if(lane==VIDEO && xpos>=x(timeline.total) && xpos<x(timeline.total)+48*dp)e.pick(Editor.ADD);
                        else if(lane<=-10){if(selected!=null&&selected==prior)e.soundPanel(-10-lane);}
                        else if(lane==AUDIO)e.audioPanel();
                        else if(lane==VIDEO){e.seek(ms);if(selectedClip>=0)e.studio.clipTools();}
                        else if(selected!=null&&selected==prior)e.editLayer(lane);
                    }
                }
                e.persist();
                if(speed!=0)coast(speed);
                if(glide==null)e.finishScrub();
                break;
        }
        return true;
    }
    @Override public boolean performClick(){super.performClick();e.fineSeek();return true;}

    private void fill(Canvas c,float l,float top,float r,float b,int color,float radius){
        p.setColor(color);p.setStyle(Paint.Style.FILL);c.drawRoundRect(l,top,r,b,radius*dp,radius*dp,p);
    }
    private void text(Canvas c,String text,float a,float y,int color,float sp){
        p.setColor(color);p.setStyle(Paint.Style.FILL);p.setTextSize(sp*dp);
        c.drawText(text,a,y-(p.ascent()+p.descent())*.5f,p);
    }
    private void timeScale(Canvas c){
        long step=100;
        for(long m:new long[]{100,200,500,1000,2000,5000,10000,15000,30000,60000,120000,300000,600000,1800000,3600000,7200000,21600000,86400000,604800000}){
            step=m;if(m*unit>=54*dp)break;
        }
        long lo=timeAt(0)/step*step,hi=timeAt(getWidth());
        for(long t=lo;t<=hi;t+=step){
            float a=x((int)t);
            String label=step>=1000?String.format(Locale.US,"%02d:%02d",t/60000,t/1000%60):
                String.format(Locale.US,"%02d:%02d.%d",t/60000,t/1000%60,t/100%10);
            p.setTextAlign(Paint.Align.CENTER);
            text(c,label,a,ruler*.42f,e.palette.muted,10);
            p.setTextAlign(Paint.Align.LEFT);
            if(t+step/2<=getMax())c.drawCircle(a+step*unit/2,ruler*.42f,1.15f*dp,p);
        }
        p.setColor(e.palette.light?0xff007873:0xff57e6d4);
        float previous=-100;
        if(e.draft.beatView!=2)for(int ms:e.draft.mix.beats.subSet(timeAt(0),true,timeAt(getWidth()),true)){
            boolean bar=e.draft.mix.downbeat(ms);
            if(x(ms)-previous<6*dp&&!bar)continue;
            previous=x(ms);c.drawRect(previous-dp,ruler-(bar?10:5)*dp,previous+dp,ruler,p);
        }
        for(int ms:e.draft.markers.subSet(timeAt(0),true,timeAt(getWidth()),true)){
            float a=x(ms),b=ruler-3*dp;
            diamond.reset();diamond.moveTo(a,b-5*dp);diamond.lineTo(a+5*dp,b);
            diamond.lineTo(a,b+5*dp);diamond.lineTo(a-5*dp,b);diamond.close();
            p.setColor(e.palette.light?0xff905400:0xffffd36d);c.drawPath(diamond,p);
        }
    }
    private long nextTile;
    private void request(String key,String uri,int time){
        if(fetching || stopped || missing.contains(key))return;
        if(e.player!=null && e.player.isPlaying()){
            long now=android.os.SystemClock.uptimeMillis();
            if(now<nextTile)return;
            nextTile=now+350;
        }
        fetching=true;
        e.io.execute(()->{
            Bitmap b=null;
            if(!stopped)try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
                if(time<0)b=Photos.read(e,Uri.parse(uri),192);else{r.setDataSource(e,Uri.parse(uri));
                b=r.getScaledFrameAtTime(time*1000L,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,192,192);}
            }catch(Exception ignored){}
            Bitmap frame=b;
            e.main.post(()->{
                fetching=false;
                if(stopped){if(frame!=null)frame.recycle();return;}
                if(frame==null)missing.add(key);else tiles.put(key,frame);
                invalidate();
            });
        });
    }
    private void bitmap(Canvas c,Bitmap b,float a,float y,float width,float h){
        if(b==null || h<=0 || width<=0)return;
        float scale=Math.max(width/b.getWidth(),h/b.getHeight());
        float w=b.getWidth()*scale,bh=b.getHeight()*scale;
        c.save();c.clipRect(a,y,a+width,y+h);
        p.setColor(Color.WHITE);
        float x=a+(width-w)/2,t=y+(h-bh)/2;
        c.drawBitmap(b,null,new RectF(x,t,x+w,t+bh),p);
        c.restore();
    }
    private void diamonds(Canvas c,Keys keys,float a,float b,float bottom){
        if(!keys.active())return;
        p.setStyle(Paint.Style.FILL);
        for(long tick:keys.points.keySet()){
            float x=a+(b-a)*(tick/(float)Keys.END);
            if(x<-6*dp||x>getWidth()+6*dp)continue;
            c.save();c.translate(x,bottom-6*dp);c.rotate(45);
            p.setColor(0xcc281e29);c.drawRect(-4*dp,-4*dp,4*dp,4*dp,p);
            p.setColor(e.palette.accent);c.drawRect(-3*dp,-3*dp,3*dp,3*dp,p);
            c.restore();
        }
    }
    private void video(Canvas c,float top,float bottom){
        if(x(0)>90*dp)text(c,"Main video",12*dp,(top+bottom)/2,e.palette.muted,12);
        float cell=dp*44;
        int first=timeline.index(timeAt(0)),last=timeline.index(timeAt(getWidth()));
        for(int i=first;i<=last;i++){
            float a=x(timeline.offsets[i]),b=x(timeline.offsets[i+1]);
            if(b<=0 || a>=getWidth())continue;
            Timeline.Clip clip=timeline.clips.get(i);
            boolean active=selectedClip==i;
            fill(c,a,top,b,bottom,e.palette.light?0xffdad4de:0xff343439,4);
            c.save();c.clipRect(a+dp,top+dp,b-dp,bottom-dp);
            int tile=Math.max(0,(int)Math.floor(-a/cell));
            for(float j=a+tile*cell;j<Math.min(b,getWidth());j+=cell){
                int time=Math.min(clip.to-1,clip.source(Math.max(0,(int)((j-a+cell/2)/unit))));
                int sample=Math.max(clip.from,time/100*100);
                if(clip.photo())sample=-1;
                String key=clip.uri+"#"+sample;
                Bitmap frame=tiles.get(key);
                if(frame==null)request(key,clip.uri,sample);
                bitmap(c,frame,j,top,cell+.5f,bottom-top);
            }
            float tag=Math.max(a,0)+6*dp;
            fill(c,tag,top+4*dp,tag+27*dp,top+20*dp,0xb0000000,4);
            text(c,String.format(Locale.US,"%02d",i+1),tag+6*dp,top+12*dp,Color.WHITE,10);
            if(clip.speed!=1 || clip.mute){
                fill(c,tag-2*dp,bottom-19*dp,tag+74*dp,bottom,0xb0000000,3);
                text(c,(clip.mute?"Mute ":"")+(clip.speed!=1?clip.speed+"×":""),tag,bottom-10*dp,Color.WHITE,10);
            }
            diamonds(c,clip.look.keys,a,b,bottom);
            if(i==source)fill(c,a,top,b,bottom,0x99ffffff,3);
            if(source>=0 && i==destination)fill(c,a,top,b,bottom,0x889f78ff,3);
            c.restore();
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp*(active?1.7f:.7f));
            p.setColor(active?e.palette.marker:e.palette.base);
            c.drawRoundRect(a+dp,top+dp,b-dp,bottom-dp,4*dp,4*dp,p);
            if(active){
                highlight(c,a,top,b,bottom);
                float mid=(top+bottom)/2;
                fill(c,a,mid-9*dp,a+4*dp,mid+9*dp,e.palette.marker,1);
                fill(c,b-4*dp,mid-9*dp,b,mid+9*dp,e.palette.marker,1);
            }
        }
        float plus=x(timeline.total)+22*dp;
        if(plus<getWidth()+dp*20){
            float y=(top+bottom)/2;
            fill(c,plus-15*dp,y-15*dp,plus+15*dp,y+15*dp,e.palette.fill,8);
            text(c,"+",plus-6.5f*dp,y,e.palette.onFill,22);
        }
    }
    private void audio(Canvas c,float a,float top,float b,float bottom){
        fill(c,a,top,b,bottom,e.palette.light?0xffc4eff3:0xff12454b,5);
        if(wave==null || wave.length<=0){
            text(c,"♫   Music",Math.max(0,a)+10*dp,(top+bottom)/2,e.palette.light?0xff004a51:0xff74e6ed,11);return;
        }
        float mid=(top+bottom)/2;
        p.setStrokeWidth(1.1f*dp);p.setColor(e.palette.light?0xff006870:0xff38d0dc);
        int span=Math.min(wave.peaks.length,1+(int)(dp*1.6f/unit*wave.peaks.length/wave.length));
        for(float j=Math.max(a,0);j<Math.min(getWidth(),b);j+=1.6f*dp){
            int first=(int)((long)(timeAt(j)%wave.length)*wave.peaks.length/wave.length);
            float peak=0;
            for(int k=0;k<span;k++)peak=Math.max(peak,wave.peaks[(first+k)%wave.peaks.length]);
            float amp=dp+(bottom-top)*.41f*(float)Math.sqrt(Math.min(1,peak));
            c.drawLine(j,mid-amp,j,mid+amp,p);
        }
    }
    private void lane(Canvas c,int id,float top,float bottom){
        float mid=(top+bottom)/2,a=x(0),b=x(getMax());
        if(id<0||layers[id].row==0)fill(c,0,top,getWidth(),bottom,e.palette.card,5);
        if(id==AUDIO && e.song!=null){
            if(a>90*dp)text(c,"Music",12*dp,mid,e.palette.light?0xff005b61:0xff71dee4,12);
            audio(c,a,top,b,bottom);if(selected==e.song)highlight(c,a,top,b,bottom);return;
        }
        if(id<=-10){
            Sound s=e.draft.sounds.get(-10-id);
            float left=x(s.at),right=x(s.at+s.ms);
            fill(c,left,top,right,bottom,e.palette.light?0xffb6eee2:0xff11665c,4);
            fill(c,left,top,Math.min(right,left+4*dp),bottom,e.palette.light?0xff00645b:0xff99eee1,2);
            fill(c,Math.max(left,right-4*dp),top,right,bottom,e.palette.light?0xff00645b:0xff99eee1,2);
            c.save();c.clipRect(left,top,right,bottom);
            int visible=s.available(getMax());
            if(visible>0 && (s.in>0 || s.out>0)){
                float h=bottom-top-5*dp;
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f*dp);p.setColor(e.palette.light?0xff00544a:0xffa9fff0);
                float rise=left+Math.min(s.in,visible)*unit,fall=right-Math.min(s.out,visible)*unit;
                if(rise>fall){
                    float peak=left+(right-left)*s.in/(s.in+(float)s.out);
                    float y=bottom-2*dp-h*visible/(s.in+(float)s.out);
                    c.drawLine(left,bottom,peak,y,p);c.drawLine(peak,y,right,bottom,p);
                }else{
                    if(s.in>0)c.drawLine(left,bottom,rise,top+3*dp,p);
                    if(s.out>0)c.drawLine(fall,top+3*dp,right,bottom,p);
                    c.drawLine(rise,top+3*dp,fall,top+3*dp,p);
                }
            }
            text(c,"Audio "+(-9-id)+(s.muted?"   Muted":"   "+s.volume+"%"),Math.max(left,0)+8*dp,mid,e.palette.light?0xff003d35:Color.WHITE,12);
            c.restore();if(selected==s)handles(c,left,top,right,bottom);return;
        }
        Layer l=id<0?null:layers[id];
        String name=id==Layer.SECOND?"Video overlay 2":id>=StackTools.FIRST?StackTools.name(id):id==AUDIO?"Audio":Layer.picture(id)?"Image":id==2?"Video overlay":Layer.text(id)?"Text":"Sticker";
        if(l==null){
            text(c,"＋   "+name,12*dp,mid,e.palette.muted,12);return;
        }
        a=x(l.start);b=x(l.end==Integer.MAX_VALUE?getMax():l.end);
        if(a>=getWidth() || b<=0 || b<=a){if(l.row!=0)return;text(c,name,12*dp,mid,e.palette.muted,11);return;}
        if(x(0)>90*dp)text(c,name,12*dp,mid,e.palette.muted,12);
        int color=Layer.text(id)?0xffac5014:id==3?0xff6b4e8a:0xff39435e;
        if(e.palette.light)color=Layer.text(id)?0xffffdfb9:id==3?0xffead9ff:0xffd6e5ff;
        fill(c,a,top,b,bottom,color,5);
        c.save();c.clipRect(a,top,b,bottom);
        float left=Math.max(a,0)+6*dp;
        if(Layer.picture(id) || id==3){
            float h=bottom-top-6*dp;
            bitmap(c,l.image,left,top+3*dp,h,h);
            left+=h+4*dp;
        }
        text(c,(l.hidden?"Hidden  ":"")+(l.locked?"🔒 ":"")+(!l.label.isEmpty()?l.label:Layer.text(id)?e.draft.content(id):id==3?e.draft.sticker:name),left+4*dp,mid,e.palette.text,12);
        fill(c,a,top,a+3*dp,bottom,e.palette.light?e.palette.muted:0xafffffff,1);
        diamonds(c,l.keys,a,b,bottom);
        if(l==selected){if(l.locked)highlight(c,a,top,b,bottom);else handles(c,a,top,b,bottom);}
        if(l==moving){
            fill(c,a,top,a+7*dp,bottom,e.palette.marker,2);
            fill(c,b-7*dp,top,b,bottom,e.palette.marker,2);
            p.setStyle(Paint.Style.STROKE);p.setColor(e.palette.marker);p.setStrokeWidth(2*dp);
            c.drawRoundRect(a,top,b,bottom,5*dp,5*dp,p);
        }
        c.restore();
    }
    @Override protected synchronized void onDraw(Canvas c){
        if(timeline==null || stopped || getWidth()==0 || getHeight()<1)return;
        rows();
        timeScale(c);
        float y=ruler;
        for(int i=0;i<count;i++){
            if(i==1){c.save();c.clipRect(0,y,getWidth(),getHeight());y-=scroll;}
            float h=i==0?mainH:rowH;
            if(i==0)video(c,y,y+h-4*dp);
            else if(y>=getHeight())break;
            else if(y+h>ruler+mainH){
                if(positions[i]==0)lane(c,lanes[i],y,y+h-4*dp);
                else{
                    int r=positions[i];
                    fill(c,0,y,getWidth(),y+h-4*dp,e.palette.card,5);
                    if(lanes[i]==-3)text(c,"Empty row "+r,10*dp,y+h/2,e.palette.muted,12);
                    for(int j=0;j<layers.length;j++)if(layers[j]!=null&&layers[j].row==r)lane(c,j,y,y+h-4*dp);
                    if(moving!=null&&targetRow==r)fill(c,x(moving.start),y,x(Math.min(getMax(),moving.end)),y+h-4*dp,Rows.fits(layers,moving,r)?0x6655dddd:0x99ff4444,4);
                }
            }
            y+=h;
        }
        if(count>1)c.restore();
        float lastLine=-100;
        if(e.draft.beatView==1||e.draft.beatView==0&&e.draft.mix.snap&&(moving!=null||audioDrag!=null||dragging&&e.seeking))
        for(int beat:e.draft.mix.beats.subSet(timeAt(0),true,timeAt(getWidth()),true)){
            float line=x(beat);if(line-lastLine<6*dp)continue;lastLine=line;
            float weight=e.draft.mix.downbeat(beat)?1.6f:.65f;
            fill(c,line-dp*weight,ruler,line+dp*weight,getHeight(),e.palette.light?0x99007372:0x9957e6d4,0);
        }
        if(maxScroll()>1){
            float h=getHeight()-ruler-mainH;
            float t=ruler+mainH+scroll/(maxScroll()+h)*h;
            fill(c,getWidth()-3*dp,t,getWidth(),t+h*h/(maxScroll()+h),e.palette.muted,2);
        }
        float center=getWidth()/2f;
        fill(c,center-1.8f*dp,ruler-3*dp,center+1.8f*dp,getHeight(),e.palette.light?0xe6ffffff:0x66000000,2);
        fill(c,center-dp,ruler-4*dp,center+dp,getHeight(),e.palette.marker,2);
        c.drawCircle(center,ruler-3*dp,2.6f*dp,p);
        if(audioDrag!=null || moving!=null || unit>=dp*.26f || dragging&&e.seeking&&!vertical&&!pinching&&source<0){
            int fps=e.gridFps();
            String hint=audioDrag!=null?"Length   "+e.time(audioDrag.ms):moving!=null?(edge==0?"Start   "+e.time(moving.start):"Length   "+e.time((moving.end==Integer.MAX_VALUE?getMax():moving.end)-moving.start)):
                "Frame "+QuickEdits.frame(getProgress(),fps)+"   /   "+fps+" fps";
            float left=Math.max(0,center-78*dp);
            fill(c,left,0,center+78*dp,ruler,e.palette.card,5);
            text(c,hint,left+10*dp,ruler/2,e.palette.text,12);
        }
    }
}
