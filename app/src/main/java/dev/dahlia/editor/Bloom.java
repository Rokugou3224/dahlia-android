package dev.dahlia.editor;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Dahlia artwork, drawn at the actual size of the project button. */
final class Bloom extends View {
    static final int PINK=0xffffb2d2,LILAC=0xffd6b6ff;
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean small;
    private Bitmap cached;

    Bloom(Context context,boolean small){
        super(context);
        this.small=small;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        cached=null;
        if(w==0 || h==0)return;
        cached=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(cached);
        if(small){
            c.translate(w/2f,h/2f);
            float unit=Math.min(w,h)/66f;
            c.scale(unit,unit);
            ring(c,10,32,10,0,0xffad79f6,0xff8350cb);
            ring(c,10,25,8,18,0xffff8ac2,0xffdb53a3);
            ring(c,8,17,6.6f,0,0xffffd2de,0xffff91b8);
            ring(c,6,10.3f,4.7f,30,0xfffff1d7,0xffffb485);
            ink.setColor(0xffffda84);c.drawCircle(0,0,4,ink);
            return;
        }
        float corner=24*getResources().getDisplayMetrics().density;
        Path boundary=new Path();
        boundary.addRoundRect(0,0,w,h,corner,corner,Path.Direction.CW);
        c.clipPath(boundary);
        ink.setShader(new RadialGradient(w*.77f,-h*.15f,w*.81f,
            new int[]{0xff86476a,0xff36203d,0xff150f19},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,ink);
        c.save();
        c.translate(w*.86f,h*.59f);
        float radius=Math.min(w*.46f,h*.88f);
        c.scale(radius/100,radius/100);
        c.rotate(-14);
        for(int ring=0;ring<8;ring++){
            int count=26-ring*2;
            float r=100*(float)Math.pow(.754,ring);
            float side=r*3.14f/count*1.32f;
            Path petal=new Path();
            petal.moveTo(0,-r*.30f);
            petal.cubicTo(-side,-r*.53f,-side*1.18f,-r*.85f,side*.32f,-r);
            petal.cubicTo(side*1.38f,-r*.78f,side,-r*.55f,0,-r*.30f);
            Path fold=new Path();
            fold.moveTo(0,-r*.30f);
            fold.cubicTo(-side*.08f,-r*.63f,-side*.48f,-r*.78f,side*.32f,-r);
            fold.cubicTo(side*1.38f,-r*.78f,side,-r*.55f,0,-r*.30f);
            Shader silk=new LinearGradient(-side*.55f,-r*.45f,0,-r,
                new int[]{0xff210e29,0xff803968,0xfff091be,0xffffd9e8},
                new float[]{0,.54f,.91f,1},Shader.TileMode.CLAMP);
            Shader shade=new LinearGradient(-side*.35f,-r*.55f,side*.54f,-r,
                new int[]{0xff210f32,0xff673672,0xffda9cff},null,Shader.TileMode.CLAMP);
            for(int i=0;i<count;i++){
                c.rotate(360f/count);
                ink.setShader(silk);c.drawPath(petal,ink);
                ink.setShader(shade);c.drawPath(fold,ink);
            }
            c.rotate(137.5f);
        }
        c.restore();
        ink.setShader(new LinearGradient(0,0,w,0,new int[]{0xff160f19,0xed211422,0x00211422},
            new float[]{0,.39f,.7f},Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,ink);
        ink.setShader(null);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(getResources().getDisplayMetrics().density);
        ink.setColor(0x38ffffff);
        c.drawRoundRect(0,0,w,h,corner,corner,ink);
        ink.setStyle(Paint.Style.FILL);
    }
    private void ring(Canvas c,int count,float radius,float width,float angle,int light,int dark){
        c.save();c.rotate(angle);
        Path petal=new Path(),fold=new Path();
        petal.moveTo(0,-.18f);petal.cubicTo(-.85f,-.47f,-1.11f,-.89f,0,-1);
        fold.moveTo(0,-.18f);fold.quadTo(.18f,-.69f,0,-1);
        for(Path p:new Path[]{petal,fold})p.cubicTo(.94f,-.87f,.93f,-.56f,0,-.18f);
        for(int i=0;i<count;i++){
            c.save();c.scale(width,radius);ink.setColor(light);c.drawPath(petal,ink);
            ink.setColor(dark);c.drawPath(fold,ink);c.restore();c.rotate(360f/count);
        }
        c.restore();
    }
    private float phase=1;
    void bloom(float t){phase=t;invalidate();}
    private float spread(float delay){
        float u=Math.max(0,Math.min(1,(phase-delay)*2.6f));
        return .08f+.92f*u*u*(3-2*u);
    }
    @Override protected void onDraw(Canvas canvas){
        if(phase<.65f){
            canvas.save();canvas.translate(getWidth()/2f,getHeight()/2f);
            float scale=Math.min(getWidth(),getHeight())/66f;
            canvas.scale(scale,scale);
            ring(canvas,10,32*spread(.23f),10,0,0xffad79f6,0xff8350cb);
            ring(canvas,10,25*spread(.15f),8,18,0xffff8ac2,0xffdb53a3);
            ring(canvas,8,17*spread(.07f),6.6f,0,0xffffd2de,0xffff91b8);
            ring(canvas,6,10.3f*spread(0),4.7f,30,0xfffff1d7,0xffffb485);
            ink.setColor(0xffffda84);canvas.drawCircle(0,0,4,ink);canvas.restore();return;
        }
        if(cached!=null)canvas.drawBitmap(cached,0,0,null);
    }
}
