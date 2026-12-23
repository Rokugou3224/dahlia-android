package dev.dahlia.editor;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.FrameLayout;

final class Stage extends FrameLayout {
    final android.widget.ImageView still;
    final TextureView texture, inset, upper;
    Runnable changed=()->{};
    int position,total=Integer.MAX_VALUE;
    float videoAspect=16f/9;
    final Layer[] layers=new Layer[Layer.COUNT];
    final View canvas;
    private float aspect=16f/9;
    int composingIndex=1;
    private final FrameLayout frameBox;
    Timeline.Clip clip;
    private float span,turn,baseAngle,baseScale;
    private static float angle(MotionEvent e){return (float)Math.toDegrees(Math.atan2(e.getY(1)-e.getY(0),e.getX(1)-e.getX(0)));}
    private static float distance(MotionEvent e){return (float)Math.hypot(e.getY(1)-e.getY(0),e.getX(1)-e.getX(0));}
    boolean composing;
    Layer preview;
    private Layer drag;
    boolean guides=true;
    int tolerance=5;
    float aligned(float value,boolean horizontal){
        float extent=horizontal?getWidth():getHeight();
        float radius=tolerance*getResources().getDisplayMetrics().density/extent;
        float best=value;
        RectF box=drag.bounds(getWidth(),getHeight());
        float half=(horizontal?box.width():box.height())/(2*extent);
        for(Layer l:layers)if(l!=null&&l!=drag&&l.visible(position)&&l!=StackTools.adjustment(layers)){
            RectF target=l.bounds(getWidth(),getHeight(),l.pose(position,total));
            float center=(horizontal?target.centerX():target.centerY())/extent;
            float size=(horizontal?target.width():target.height())/(2*extent);
            for(float t:new float[]{center,center-size+half,center+size-half,center-size-half,center+size+half})
                if(t>=0&&t<=1&&Math.abs(value-t)<radius){best=t;radius=Math.abs(value-t);}
        }
        return Math.abs(value-.5f)<radius?.5f:best;
    }
    private final Paint guide=new Paint(Paint.ANTI_ALIAS_FLAG);
    private void drawGuides(Canvas c){
        float w=c.getWidth(),h=c.getHeight();
        guide.setStyle(Paint.Style.STROKE);
        guide.setStrokeWidth(getResources().getDisplayMetrics().density);
        guide.setColor(0x99ffffff);
        c.drawRect(.05f*w,.05f*h,.95f*w,.95f*h,guide);
        guide.setColor(drag.x==.5f?0xff88efff:0x99ffffff);
        c.drawLine(w/2,0,w/2,h,guide);
        guide.setColor(drag.y==.5f?0xff88efff:0x99ffffff);
        c.drawLine(0,h/2,w,h/2,guide);
    }
    private float dx,dy;
    private Matrix inverse;
    @Override protected void dispatchDraw(Canvas c){
        Layer adj=StackTools.adjustment(layers);
        boolean apply=!before&&adj!=null && adj.visible(position);
        if(apply)c.saveLayer(0,0,getWidth(),getHeight(),StackTools.filter(adj,position));
        long time=getDrawingTime();
        if(frameBox.getVisibility()==VISIBLE)drawChild(c,frameBox,time);
        if(!before){
            c.save();c.clipRect(canvas.getLeft(),canvas.getTop(),canvas.getRight(),canvas.getBottom());
            int low=-1;
            for(int slot:Rows.order(layers))if(Layer.video(slot)&&!layers[slot].hidden){
                int high=Rows.rank(layers,slot);
                artwork(c,low,high);
                TextureView child=slot==2?inset:upper;
                if(child.getVisibility()==VISIBLE)drawChild(c,child,time);
                low=high;
            }
            artwork(c,low,Integer.MAX_VALUE);
            c.restore();
            if(canvas.getVisibility()==VISIBLE)drawChild(c,canvas,time);
        }
        if(apply)c.restore();
    }

    void mainVisible(boolean visible){frameBox.setVisibility(visible?VISIBLE:INVISIBLE);}
    void artwork(Canvas c,int low,int high){
        c.save();c.translate(canvas.getLeft(),canvas.getTop());
        StackTools.band(c,layers,canvas.getWidth(),canvas.getHeight(),position,total,composing?composingIndex:-1,low,high);c.restore();
    }
    boolean before;
    void compare(boolean on){
        before=on;clip=null;canvas.setVisibility(on?INVISIBLE:VISIBLE);refresh();requestLayout();invalidate();
    }
    void grade(Look look){
        if(before||!look.graded()){frameBox.setLayerType(View.LAYER_TYPE_NONE,null);return;}
        Paint paint=new Paint();paint.setColorFilter(new ColorMatrixColorFilter(look.matrix()));
        frameBox.setLayerType(View.LAYER_TYPE_HARDWARE,paint);
    }
    private float remaining;
    Keys trial;
    Keys.Pose pose=Keys.ID;
    void entrance(Look look,long time,int length){
        if(clip==null)return;
        if(before){
            pose=Keys.ID;frameBox.setRotation(0);transform(0,0,1,canvas.getWidth(),canvas.getHeight());return;
        }
        pose=(trial==null?look.keys:trial).at(time,length);
        frameBox.setRotation(pose.angle);
        remaining=look.remaining(time,length);
        transform(look.x(clip.shiftX,remaining),look.y(clip.shiftY,remaining),look.scale(remaining),canvas.getWidth(),canvas.getHeight());
    }
    void offset(float x,float y,int w,int h){
        Look l=clip.look;
        transform(l.x(x,remaining),l.y(y,remaining),l.scale(remaining),w,h);
    }
    void transform(float x,float y,float z,int w,int h){
        x+=pose.x;y+=pose.y;z*=pose.scale;
        frameBox.setScaleX(z);frameBox.setScaleY(z);
        frameBox.setTranslationX(x*w);frameBox.setTranslationY(y*h);
        frameBox.setClipBounds(new Rect(Math.round(w*(.5f-(.5f+x)/z)),Math.round(h*(.5f-(.5f+y)/z)),
            Math.round(w*(.5f+(.5f-x)/z)),Math.round(h*(.5f+(.5f-y)/z))));
    }
    Stage(Context context){
        super(context);
        texture=new TextureView(context);
        setBackgroundColor(Color.BLACK);
        frameBox=new FrameLayout(context);
        addView(frameBox);frameBox.addView(texture);
        still=new android.widget.ImageView(context);
        still.setBackgroundColor(Color.BLACK);
        still.setVisibility(GONE);
        frameBox.addView(still);
        inset=new TextureView(context);
        inset.setOpaque(false);
        inset.setVisibility(INVISIBLE);
        addView(inset);
        upper=new TextureView(context);upper.setOpaque(false);upper.setVisibility(INVISIBLE);addView(upper);
        canvas=new View(context){
            @Override protected void onDraw(Canvas c){
                
                if(drag!=null && guides)drawGuides(c);
                if(composing && preview!=null)preview.draw(c,getWidth(),getHeight());
            }
            @Override public boolean onTouchEvent(MotionEvent e){
                if(composing)return false;
                float x=e.getX(),y=e.getY();
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        java.util.List<Integer> order=Rows.order(layers);
                        for(int rank=order.size()-1;rank>=0;rank--){
                            int i=order.get(rank);
                            Layer l=layers[i];
                            if(i==StackTools.ADJ || l==null || l.locked || !l.visible(position))continue;
                            RectF b=l.bounds(getWidth(),getHeight(),l.pose(position,total));
                            Matrix transform=StackTools.transform(layers,i,position,total,getWidth(),getHeight());
                            float[] point={x,y};inverse=null;
                            if(transform!=null){
                                inverse=new Matrix();
                                if(!transform.invert(inverse))continue;
                                inverse.mapPoints(point);
                            }
                            if(!b.contains(point[0],point[1])) continue;
                            x=point[0];y=point[1];
                            drag=l;invalidate();
                            RectF base=l.bounds(getWidth(),getHeight());dx=x-base.centerX(); dy=y-base.centerY();
                            getParent().requestDisallowInterceptTouchEvent(true);
                            return true;
                        }
                        return false;
                    case MotionEvent.ACTION_POINTER_DOWN:
                        if(drag!=null && e.getPointerCount()==2){
                            span=Math.max(1,distance(e));turn=angle(e);baseScale=drag.size;baseAngle=drag.angle;
                        }
                        return true;
                    case MotionEvent.ACTION_POINTER_UP:
                        if(drag!=null){
                            int i=e.getActionIndex()==0?1:0;
                            RectF r=drag.bounds(getWidth(),getHeight());float[] t={e.getX(i),e.getY(i)};if(inverse!=null)inverse.mapPoints(t);dx=t[0]-r.centerX();dy=t[1]-r.centerY();
                        }
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if(drag!=null && e.getPointerCount()>=2){
                            drag.size=LayoutMath.clamp(baseScale*distance(e)/span,.05f,1);
                            drag.angle=(baseAngle+angle(e)-turn)%360;refresh();return true;
                        }
                        if(drag!=null){
                            if(inverse!=null){float[] pt={x,y};inverse.mapPoints(pt);x=pt[0];y=pt[1];}
                            drag.x=LayoutMath.clamp((x-dx)/getWidth(),0,1);
                            drag.y=LayoutMath.clamp((y-dy)/getHeight(),0,1);
                            if(guides){
                                drag.x=aligned(drag.x,true);drag.y=aligned(drag.y,false);
                            }
                            refresh();
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if(drag!=null)changed.run();
                        drag=null;invalidate();
                        getParent().requestDisallowInterceptTouchEvent(false);
                        break;
                }
                return true;
            }
        };
        addView(canvas);
    }
    void time(int ms){
        int old=position;
        position=ms;
        for(Layer l:layers)if(l!=null && (l.cues!=null||l.animatedMask()||l.motion().active()||l.opacity(old,total)!=l.opacity(ms,total) || l.visible(old)!=l.visible(ms))){refresh();break;}
    }
    void refresh(){
        invalidate();
        canvas.invalidate();
        showVideo(inset,layers[2]);showVideo(upper,layers[Layer.SECOND]);
    }
    void showVideo(TextureView inset,Layer pip){
        inset.setVisibility(!before&&pip!=null && pip.visible(position)?VISIBLE:INVISIBLE);
        if(pip!=null){inset.setScaleX(pip.flipX?-1:1);inset.setScaleY(pip.flipY?-1:1);inset.setRotation(pip.angle+pip.pose(position,total).angle);inset.setAlpha(pip.opacity(position,total));requestLayout();}
    }
    void setAspect(float value){ if(value>0){aspect=value; requestLayout();} }
    @Override protected void onMeasure(int width,int height){
        int w=MeasureSpec.getSize(width),h=MeasureSpec.getSize(height);
        int cw=Math.min(w,Math.round(h*aspect)),ch=Math.min(h,Math.round(w/aspect));
        FrameLayout.LayoutParams frame=(FrameLayout.LayoutParams)canvas.getLayoutParams();
        frame.width=cw;frame.height=ch;frame.gravity=Gravity.CENTER;
        FrameLayout.LayoutParams photo=(FrameLayout.LayoutParams)still.getLayoutParams();
        FrameLayout.LayoutParams box=(FrameLayout.LayoutParams)frameBox.getLayoutParams();
        box.width=cw;box.height=ch;box.gravity=Gravity.CENTER;
        if(before)transform(0,0,1,cw,ch);else if(clip!=null)offset(clip.shiftX,clip.shiftY,cw,ch);
        int degrees=before||clip==null?0:clip.rotation;
        boolean fill=!before&&clip!=null && clip.fill;
        if(degrees%180!=0){int tmp=cw;cw=ch;ch=tmp;}
        int flags=before||clip==null?0:clip.look.mirror;
        for(View v:new View[]{texture,still}){
            v.setScaleX((flags&1)!=0?-1:1);v.setScaleY((flags&2)!=0?-1:1);
        }
        texture.setRotation(degrees);still.setRotation(degrees);
        still.setScaleType(fill?android.widget.ImageView.ScaleType.CENTER_CROP:android.widget.ImageView.ScaleType.FIT_CENTER);
        photo.width=cw;photo.height=ch;photo.gravity=Gravity.CENTER;
        FrameLayout.LayoutParams main=(FrameLayout.LayoutParams)texture.getLayoutParams();
        main.width=fill?Math.max(cw,Math.round(ch*videoAspect)):Math.min(cw,Math.round(ch*videoAspect));
        main.height=fill?Math.max(ch,Math.round(cw/videoAspect)):Math.min(ch,Math.round(cw/videoAspect));
        main.gravity=Gravity.CENTER;
        // The canvas can stay the same size when the decoder reports a new aspect.
        // Re-measure its nested children even if Android cached the box dimensions.
        frameBox.forceLayout();
        cw=frame.width;ch=frame.height;
        sizeVideo(inset,layers[2],w,h,cw,ch);
        sizeVideo(upper,layers[Layer.SECOND],w,h,cw,ch);
        super.onMeasure(width,height);
    }
    void sizeVideo(TextureView inset,Layer l,int w,int h,int cw,int ch){
        if(l!=null && cw>0 && ch>0){
            RectF r=l.bounds(cw,ch,l.pose(position,total));
            FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)inset.getLayoutParams();
            p.gravity=Gravity.LEFT|Gravity.TOP;
            p.width=Math.max(1,Math.round(r.width()));p.height=Math.max(1,Math.round(r.height()));
            p.leftMargin=(w-cw)/2+Math.round(r.left);p.topMargin=(h-ch)/2+Math.round(r.top);
        }
    }
}
