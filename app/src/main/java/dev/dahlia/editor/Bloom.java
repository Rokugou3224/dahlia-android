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
    final Palette palette;
    final int[] petal=new int[9];
    int shade(float shift,float factor,float value){
        float[] hsv=new float[3];
        Color.colorToHSV(palette.raw,hsv);
        hsv[0]=(hsv[0]+shift+360)%360;
        hsv[1]=Math.min(.95f,hsv[1]*factor);
        hsv[2]=value;
        return Color.HSVToColor(hsv);
    }

    Bloom(Context context,boolean small){
        super(context);
        this.small=small;
        palette=((Editor)context).palette;
        petal[0]=shade(-22,1.8f,.83f);petal[1]=shade(-22,2,.60f);
        petal[2]=shade(0,1.4f,.98f);petal[3]=shade(0,1.9f,.78f);
        petal[4]=shade(5,.7f,1);petal[5]=shade(4,1.2f,.96f);
        petal[6]=shade(18,.21f,1);petal[7]=shade(18,.8f,1);petal[8]=shade(31,1.3f,1);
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
            ring(c,10,32,10,0,this.petal[0],this.petal[1]);
            ring(c,10,25,8,18,this.petal[2],this.petal[3]);
            ring(c,8,17,6.6f,0,this.petal[4],this.petal[5]);
            ring(c,6,10.3f,4.7f,30,this.petal[6],this.petal[7]);
            ink.setColor(this.petal[8]);c.drawCircle(0,0,4,ink);
            return;
        }
        float corner=24*getResources().getDisplayMetrics().density;
        Path boundary=new Path();
        boundary.addRoundRect(0,0,w,h,corner,corner,Path.Direction.CW);
        c.clipPath(boundary);
        ink.setShader(new RadialGradient(w*.77f,-h*.15f,w*.81f,
            new int[]{Palette.mix(palette.base,palette.raw,.60f),Palette.mix(palette.base,palette.raw,.25f),palette.base},null,Shader.TileMode.CLAMP));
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
                new int[]{shade(-8,2,.26f),shade(0,1.9f,.62f),this.petal[2],this.petal[4]},
                new float[]{0,.54f,.91f,1},Shader.TileMode.CLAMP);
            Shader shade=new LinearGradient(-side*.35f,-r*.55f,side*.54f,-r,
                new int[]{shade(-24,2,.25f),this.petal[1],this.petal[0]},null,Shader.TileMode.CLAMP);
            for(int i=0;i<count;i++){
                c.rotate(360f/count);
                ink.setShader(silk);c.drawPath(petal,ink);
                ink.setShader(shade);c.drawPath(fold,ink);
            }
            c.rotate(137.5f);
        }
        c.restore();
        ink.setShader(new LinearGradient(0,0,w,0,new int[]{palette.card,Palette.mix(palette.base,palette.raw,.13f),palette.base&0xffffff},
            new float[]{0,.42f,.74f},Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,ink);
        ink.setShader(null);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(getResources().getDisplayMetrics().density);
        ink.setColor((palette.accent&0xffffff)|0x38000000);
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
            ring(canvas,10,32*spread(.23f),10,0,this.petal[0],this.petal[1]);
            ring(canvas,10,25*spread(.15f),8,18,this.petal[2],this.petal[3]);
            ring(canvas,8,17*spread(.07f),6.6f,0,this.petal[4],this.petal[5]);
            ring(canvas,6,10.3f*spread(0),4.7f,30,this.petal[6],this.petal[7]);
            ink.setColor(this.petal[8]);canvas.drawCircle(0,0,4,ink);canvas.restore();return;
        }
        if(cached!=null)canvas.drawBitmap(cached,0,0,null);
    }
}
