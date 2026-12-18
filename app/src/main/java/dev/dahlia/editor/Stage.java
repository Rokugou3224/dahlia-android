package dev.dahlia.editor;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.FrameLayout;

final class Stage extends FrameLayout {
    final android.widget.ImageView still;
    final TextureView texture, inset;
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

    void mainVisible(boolean visible){frameBox.setVisibility(visible?VISIBLE:INVISIBLE);}
    void grade(Look look){
        if(!look.graded()){frameBox.setLayerType(View.LAYER_TYPE_NONE,null);return;}
        Paint paint=new Paint();paint.setColorFilter(new ColorMatrixColorFilter(look.matrix()));
        frameBox.setLayerType(View.LAYER_TYPE_HARDWARE,paint);
    }
    private float remaining;
    void entrance(Look look,long time,int length){
        if(clip==null)return;
        remaining=look.remaining(time,length);
        transform(look.x(clip.shiftX,remaining),look.y(clip.shiftY,remaining),look.scale(remaining),canvas.getWidth(),canvas.getHeight());
    }
    void offset(float x,float y,int w,int h){
        Look l=clip.look;
        transform(l.x(x,remaining),l.y(y,remaining),l.scale(remaining),w,h);
    }
    void transform(float x,float y,float z,int w,int h){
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
        canvas=new View(context){
            @Override protected void onDraw(Canvas c){
                for(int i=0;i<layers.length;i++){
                    if(i==composingIndex && composing)continue;
                    if(i!=2 && layers[i]!=null && layers[i].visible(position))layers[i].draw(c,getWidth(),getHeight(),layers[i].opacity(position,total));
                }
                if(drag!=null && guides)drawGuides(c);
                if(composing && preview!=null)preview.draw(c,getWidth(),getHeight());
            }
            @Override public boolean onTouchEvent(MotionEvent e){
                if(composing)return false;
                float x=e.getX(),y=e.getY();
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        // The video overlay is drawn below every bitmap.
                        for(int rank=layers.length-1;rank>=0;rank--){
                            int i=rank>2?rank:rank==0?2:rank-1;
                            Layer l=layers[i];
                            if(l==null || l.locked || !l.visible(position))continue;
                            RectF b=l.bounds(getWidth(),getHeight());
                            if(!b.contains(x,y)) continue;
                            drag=l;invalidate();
                            dx=x-b.centerX(); dy=y-b.centerY();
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
                            RectF r=drag.bounds(getWidth(),getHeight());dx=e.getX(i)-r.centerX();dy=e.getY(i)-r.centerY();
                        }
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if(drag!=null && e.getPointerCount()>=2){
                            drag.size=LayoutMath.clamp(baseScale*distance(e)/span,.05f,1);
                            drag.angle=(baseAngle+angle(e)-turn)%360;refresh();return true;
                        }
                        if(drag!=null){
                            drag.x=LayoutMath.clamp((x-dx)/getWidth(),0,1);
                            drag.y=LayoutMath.clamp((y-dy)/getHeight(),0,1);
                            if(guides){
                                float radius=5*getResources().getDisplayMetrics().density;
                                if(Math.abs(drag.x-.5f)*getWidth()<radius)drag.x=.5f;
                                if(Math.abs(drag.y-.5f)*getHeight()<radius)drag.y=.5f;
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
        for(Layer l:layers)if(l!=null && (l.opacity(old,total)!=l.opacity(ms,total) || l.visible(old)!=l.visible(ms))){refresh();break;}
    }
    void refresh(){
        canvas.invalidate();
        Layer pip=layers[2];
        inset.setVisibility(pip!=null && pip.visible(position)?VISIBLE:INVISIBLE);
        if(pip!=null){inset.setRotation(pip.angle);inset.setAlpha(pip.alpha);requestLayout();}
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
        if(clip!=null)offset(clip.shiftX,clip.shiftY,cw,ch);
        int degrees=clip==null?0:clip.rotation;
        boolean fill=clip!=null && clip.fill;
        if(degrees%180!=0){int tmp=cw;cw=ch;ch=tmp;}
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
        Layer l=layers[2];
        if(l!=null && cw>0 && ch>0){
            RectF r=l.bounds(cw,ch);
            FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)inset.getLayoutParams();
            p.gravity=Gravity.LEFT|Gravity.TOP;
            p.width=Math.max(1,Math.round(r.width()));p.height=Math.max(1,Math.round(r.height()));
            p.leftMargin=(w-cw)/2+Math.round(r.left);p.topMargin=(h-ch)/2+Math.round(r.top);
        }
        super.onMeasure(width,height);
    }
}
