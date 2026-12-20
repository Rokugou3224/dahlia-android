package dev.dahlia.editor;

import android.graphics.*;
import android.view.*;
import org.json.*;

final class Easing {
    static final Easing LINEAR=new Easing(1/3f,1/3f,2/3f,2/3f);
    static final Easing SMOOTH=new Easing(1/3f,0,2/3f,1);
    static final Easing IN=new Easing(.42f,0,1,1),OUT=new Easing(0,0,.58f,1);
    final float x,y,u,v;
    Easing(float x,float y,float u,float v){this.x=x;this.y=y;this.u=u;this.v=v;}
    static float cubic(float t,float a,float b){
        float s=1-t;
        return 3*s*s*t*a+3*s*t*t*b+t*t*t;
    }
    float map(float f){
        if(f<=0||f>=1||x==y&&u==v)return f;
        if(x==1/3f&&u==2/3f)return cubic(f,y,v);
        float lo=0,hi=1;
        for(int i=0;i<18;i++){
            float t=(lo+hi)*.5f;
            if(cubic(t,x,u)<f)lo=t;else hi=t;
        }
        return cubic((lo+hi)*.5f,y,v);
    }
    Easing reverse(){return new Easing(1-u,1-v,1-x,1-y);}
    String name(){
        if(x==y&&u==v)return "Linear";
        if(y==0&&v==1){
            if(Math.abs(x-1/3f)<.001f&&Math.abs(u-2/3f)<.001f)return "Smooth";
            if(x==0&&Math.abs(u-.58f)<.001f)return "Ease out";
            if(u==1&&Math.abs(x-.42f)<.001f)return "Ease in";
        }
        return "Custom";
    }
    JSONArray data()throws JSONException{return new JSONArray().put(x).put(y).put(u).put(v);}
    static Easing read(JSONArray a){
        if(a==null)return LINEAR;
        for(int i=0;i<4;i++)if(!(a.optDouble(i)>=0&&a.optDouble(i)<=1))return LINEAR;
        return new Easing((float)a.optDouble(0),(float)a.optDouble(1),(float)a.optDouble(2),(float)a.optDouble(3));
    }
    static final class Graph extends View {
        final Editor e;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        final float pad;
        Easing curve;
        int handle;
        Graph(Editor e,Easing c){
            super(e);this.e=e;pad=e.dp(22);
            setContentDescription("Easing curve. Drag the pink and purple handles.");
            setBackgroundColor(e.palette.card);set(c);
        }
        void set(Easing c){curve=c;invalidate();}
        float px(float t){return pad+(getWidth()-2*pad)*t;}
        float py(float t){return getHeight()-pad-(getHeight()-2*pad)*t;}
        @Override protected void onDraw(Canvas c){
            p.setStrokeWidth(e.dp(1));p.setColor(e.palette.muted);p.setAlpha(65);
            for(int i=0;i<=4;i++){
                float t=i/4f;
                c.drawLine(px(0),py(t),px(1),py(t),p);
                c.drawLine(px(t),py(0),px(t),py(1),p);
            }
            float ax=px(curve.x),ay=py(curve.y),bx=px(curve.u),by=py(curve.v);
            p.setColor(e.palette.text);p.setStrokeWidth(e.dp(2));
            c.drawLine(px(0),py(0),ax,ay,p);c.drawLine(px(1),py(1),bx,by,p);
            path.reset();path.moveTo(px(0),py(0));path.cubicTo(ax,ay,bx,by,px(1),py(1));
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(e.dp(3));p.setColor(e.palette.accent);c.drawPath(path,p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(e.palette.text);c.drawCircle(ax,ay,e.dp(10),p);c.drawCircle(bx,by,e.dp(10),p);
            p.setColor(e.palette.accent);c.drawCircle(ax,ay,e.dp(8),p);
            p.setColor(e.palette.fill);c.drawCircle(bx,by,e.dp(8),p);
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            float a=event.getX(),b=event.getY();
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                handle=Math.hypot(a-px(curve.x),b-py(curve.y))<=Math.hypot(a-px(curve.u),b-py(curve.v))?1:2;
                if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
            }
            if(event.getActionMasked()==MotionEvent.ACTION_CANCEL)return true;
            float x=LayoutMath.clamp((a-pad)/Math.max(1,getWidth()-2*pad),0,1);
            float y=LayoutMath.clamp((getHeight()-pad-b)/Math.max(1,getHeight()-2*pad),0,1);
            set(handle==1?new Easing(x,y,curve.u,curve.v):new Easing(curve.x,curve.y,x,y));
            return true;
        }
    }
}
