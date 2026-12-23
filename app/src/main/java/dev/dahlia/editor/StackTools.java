package dev.dahlia.editor;

import android.graphics.*;
import android.app.Dialog;
import android.widget.*;
import org.json.*;

final class StackTools {
    static final int FIRST=20,ADJ=23;
    static final String[] shapes={"Rectangle","Circle","Triangle","Diamond"};
    static final String[] modes={"Normal","Multiply","Screen","Overlay","Difference","Lighten","Darken"};
    static final BlendMode[] blends={BlendMode.SRC_OVER,BlendMode.MULTIPLY,BlendMode.SCREEN,BlendMode.OVERLAY,BlendMode.DIFFERENCE,BlendMode.LIGHTEN,BlendMode.DARKEN};
    int shape,gradient,from=0xffff75af,to=0xff785aff,blend,key,tolerance=35,parent=-1;
    float anchorX,anchorY,angle,scale=1;
    int brightness,contrast,saturation;
    private Bitmap cut;
    private int cached=-1;
    static int valid(int n,int count){return n>=0&&n<count?n:0;}
    static int signed(int n){return Math.max(-100,Math.min(n,100));}
    JSONObject data()throws JSONException{
        return new JSONObject().put("shape",shape).put("gradient",gradient).put("from",from).put("to",to)
            .put("blend",blend).put("key",key).put("tolerance",tolerance).put("parent",parent)
            .put("ax",anchorX).put("ay",anchorY).put("angle",angle).put("scale",scale)
            .put("brightness",brightness).put("contrast",contrast).put("saturation",saturation);
    }
    void read(JSONObject o){
        if(o==null)return;
        shape=valid(o.optInt("shape"),4);gradient=valid(o.optInt("gradient"),4);
        from=o.optInt("from",from);to=o.optInt("to",to);
        blend=valid(o.optInt("blend"),modes.length);key=valid(o.optInt("key"),3);
        tolerance=Layer.percent(o.optInt("tolerance",35));
        parent=o.optInt("parent",-1);
        if(parent<0||parent>=ADJ||parent==2)parent=-1;
        anchorX=(float)o.optDouble("ax");anchorY=(float)o.optDouble("ay");
        angle=(float)o.optDouble("angle");scale=(float)o.optDouble("scale",1);
        if(!(anchorX>=0&&anchorX<=1&&anchorY>=0&&anchorY<=1&&scale>0&&scale<=100&&Float.isFinite(angle)))parent=-1;
        brightness=signed(o.optInt("brightness"));contrast=signed(o.optInt("contrast"));saturation=signed(o.optInt("saturation"));
    }
    Bitmap graphic(){
        Bitmap b=Bitmap.createBitmap(768,768,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(from);
        if(gradient==3)p.setShader(new RadialGradient(384,384,384,from,to,Shader.TileMode.CLAMP));
        else if(gradient!=0)p.setShader(new LinearGradient(0,0,gradient==1?768:0,gradient==2?768:0,from,to,Shader.TileMode.CLAMP));
        if(shape==0)c.drawRect(0,144,768,624,p);
        else if(shape==1)c.drawCircle(384,384,384,p);
        else{
            Path path=new Path();path.moveTo(384,0);path.lineTo(768,shape==2?768:384);
            if(shape==3)path.lineTo(384,768);
            path.lineTo(0,shape==2?768:384);path.close();c.drawPath(path,p);
        }
        return b;
    }
    Bitmap keyed(Bitmap source){
        if(key==0)return source;
        int code=key*101+tolerance;
        if(cached==code)return cut;
        int w=source.getWidth(),h=source.getHeight();
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        int[] row=new int[w];
        for(int y=0;y<h;y++){
            source.getPixels(row,0,w,0,y,w,1);
            for(int i=0;i<w;i++){
                int pixel=row[i],g=Color.green(pixel),b=Color.blue(pixel);
                int diff=(key==1?g:b)-Math.max(Color.red(pixel),key==1?b:g);
                float keep=LayoutMath.clamp((186-1.7f*tolerance-diff)/32f,0,1);
                row[i]=(pixel&0xffffff)|(Math.round(Color.alpha(pixel)*keep)<<24);
            }
            out.setPixels(row,0,w,0,y,w,1);
        }
        cached=code;cut=out;return out;
    }
    static boolean allowed(Layer[] ls,int child,int p){
        for(int n=0;n<ls.length;n++){
            if(p<0)return true;
            if(p==child||p==2||p>=ADJ||p>=ls.length||ls[p]==null)return false;
            p=ls[p].fx.parent;
        }
        return false;
    }
    void bind(Layer p,int slot,int ms,int total,int w,int h){
        Keys.Pose k=p.pose(ms,total);RectF r=p.bounds(w,h,k);
        parent=slot;anchorX=r.centerX()/w;anchorY=r.centerY()/h;
        scale=r.width()/w;angle=p.angle+k.angle;
    }
    static Matrix transform(Layer[] ls,int child,int ms,int total,int w,int h){
        StackTools f=ls[child].fx;
        if(f.parent<0||!allowed(ls,child,f.parent))return null;
        Matrix m=new Matrix();
        while(f.parent>=0){
            Layer p=ls[f.parent];Keys.Pose k=p.pose(ms,total);
            RectF r=p.bounds(w,h,k);
            float z=LayoutMath.clamp(r.width()/w/f.scale,.02f,20);
            m.postTranslate(-f.anchorX*w,-f.anchorY*h);m.postScale(z,z);
            m.postRotate(p.angle+k.angle-f.angle);m.postTranslate(r.centerX(),r.centerY());
            f=p.fx;
        }
        return m;
    }
    static void draw(Canvas c,Layer[] ls,int w,int h,int ms,int total,int skip){
        band(c,ls,w,h,ms,total,skip,-1,Integer.MAX_VALUE);
    }
    static void band(Canvas c,Layer[] ls,int w,int h,int ms,int total,int skip,int low,int high){
        boolean isolate=false;
        for(Layer l:ls)if(l!=null&&l.fx.blend!=0)isolate=true;
        if(isolate)c.saveLayer(0,0,w,h,null);
        for(int i:Rows.order(ls)){
            if(Layer.video(i)||Rows.rank(ls,i)<=low||Rows.rank(ls,i)>=high)continue;
            Layer l=ls[i];
            if(i==skip||i==2||l==null||!l.visible(ms))continue;
            if(l.fx.blend!=0){
                Paint p=new Paint();p.setBlendMode(blends[l.fx.blend]);c.saveLayer(0,0,w,h,p);
            }else c.save();
            Matrix m=transform(ls,i,ms,total,w,h);if(m!=null)c.concat(m);
            l.drawAt(c,w,h,ms,total);c.restore();
        }
        if(isolate)c.restore();
    }
    static Layer adjustment(Layer[] ls){return ls.length>ADJ?ls[ADJ]:null;}
    static Look grade(Layer l,int ms){
        if(l==null||!l.visible(ms))return Look.DEFAULT;
        int[] v=new int[Look.labels.length];
        v[0]=l.fx.brightness;v[1]=l.fx.contrast;v[2]=l.fx.saturation;
        return Look.DEFAULT.colors(v);
    }
    static Paint filter(Layer l,int ms){
        Paint p=new Paint();p.setColorFilter(new ColorMatrixColorFilter(grade(l,ms).matrix()));return p;
    }
    static String name(int i){
        return i==ADJ?"Adjustment":i>=FIRST?"Shape "+(i-FIRST+1):i==3?"Sticker":Layer.picture(i)?"Image "+(i==0?1:i==4?2:3):"Text "+(java.util.Arrays.binarySearch(Layer.TEXT_SLOTS,i)+1);
    }
    static void restore(Editor e,int i,JSONObject json){
        StackTools settings=new StackTools();
        if(json!=null)settings.read(json.optJSONObject("fx"));
        Layer l=new Layer(i==ADJ?Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888):settings.graphic());
        if(i<ADJ&&!e.draft.content(i).isEmpty())l=Stickers.make(e.draft.content(i),768);
        if(json!=null)l.restore(json);
        else l.start=Math.min(e.duration-1,Math.max(0,e.strip.getProgress()));
        e.stage.layers[i]=l;
    }
    static void remove(Editor e,int i){
        for(Layer l:e.stage.layers)if(l!=null && l.fx.parent==i)l.fx.parent=-1;
        if(i>=FIRST&&i<ADJ)e.draft.content(i,"");
        e.stage.layers[i]=null;
    }
    static void menu(Editor e,LinearLayout page,Dialog sheet){
        int free=-1;
        for(int i=FIRST;i<=ADJ;i++){
            int id=i;
            if(e.stage.layers[i]==null&&i!=ADJ){if(free<0)free=i;continue;}
            if(i!=ADJ)continue;
            e.button(page,(e.stage.layers[i]==null?"＋   ":"")+name(i),false,()->{
                sheet.dismiss();
                if(e.stage.layers[id]==null){restore(e,id,null);e.update();}
                e.editLayer(id);
            });
        }
        int slot=free;
        if(slot>=0)e.button(page,"＋   Shape or gradient",false,()->{
            sheet.dismiss();restore(e,slot,null);e.update();shapeMenu(e,slot);
        });
    }
    static void shapeMenu(Editor e,int i){
        Layer l=e.stage.layers[i];StackTools f=l.fx;
        LinearLayout page=e.column();Dialog dialog=e.panel("Shape and fill",page);
        Runnable render=()->{e.draft.content(i,"");l.image=f.graphic();e.stage.refresh();};
        for(int group=0;group<2;group++){
            int g=group;
            String[] names=g==0?shapes:new String[]{"Solid","Horizontal","Vertical","Radial"};
            e.label(page,g==0?"Shape":"Fill",15,34);
            for(int pair=0;pair<4;pair+=2){
                LinearLayout row=e.row(page);
                for(int j=pair;j<pair+2;j++){
                    int id=j;
                    e.button(row,names[j],j==(g==0?f.shape:f.gradient),()->{
                        if(g==0)f.shape=id;else f.gradient=id;
                        render.run();dialog.dismiss();shapeMenu(e,i);
                    });
                }
            }
        }
        int[] colors={Color.WHITE,Color.BLACK,0xffff75af,0xff785aff,0xff43bdff,0xff35dba3,0xffffb634,0xffff4949};
        for(int n=0;n<2;n++){
            int stop=n;
            e.label(page,n==0?"Start color":"End color for gradients",15,38);
            for(int k=0;k<8;k+=4){
                LinearLayout row=e.row(page);
                for(int j=k;j<k+4;j++){
                    int color=colors[j];
                    TextView v=e.button(row,color==(stop==0?f.from:f.to)?"✓":"",false,()->{
                        if(stop==0)f.from=color;else f.to=color;
                        render.run();dialog.dismiss();shapeMenu(e,i);
                    });
                    v.setContentDescription(Appearance.hex(color));v.setBackgroundColor(color);
                    v.setTextColor(Color.luminance(color)>.18?Color.BLACK:Color.WHITE);
                }
            }
        }
        dialog.setOnDismissListener(x->e.update());dialog.show();
    }
    static void advanced(Editor e,int i){
        Layer[] ls=e.stage.layers;Layer l=ls[i];StackTools f=l.fx;
        LinearLayout page=e.column();Dialog box=e.panel("Layer tools",page);
        Runnable reopen=()->{box.dismiss();advanced(e,i);};
        if(Layer.picture(i)){
            e.label(page,"Chroma key",16,38);
            LinearLayout row=e.row(page);
            for(int n=0;n<3;n++){
                int id=n;
                e.button(row,new String[]{"Off","Green","Blue"}[n],n==f.key,()->{f.key=id;reopen.run();});
            }
            if(f.key!=0)e.slider(page,"Tolerance",f.tolerance,0,v->f.tolerance=v);
        }
        e.label(page,"Blend with lower artwork layers",15,40);
        for(int j=0;j<modes.length;j+=2){
            LinearLayout row=e.row(page);
            for(int k=j;k<Math.min(j+2,modes.length);k++){
                int id=k;e.button(row,modes[k],k==f.blend,()->{f.blend=id;reopen.run();});
            }
        }
        e.label(page,"Follow a parent’s position, scale and rotation from this frame",15,50);
        e.button(page,"No parent",f.parent<0,()->{f.parent=-1;reopen.run();});
        for(int j=0;j<ADJ;j++)if(allowed(ls,i,j)){
            int id=j;
            e.button(page,name(id),id==f.parent,()->{
                f.bind(ls[id],id,e.strip.getProgress(),e.duration,e.draft.width,e.draft.height);reopen.run();
            });
        }
        box.setOnDismissListener(x->e.update());box.show();
    }
    static void adjust(Editor e,Layer l){
        StackTools f=l.fx;
        LinearLayout page=e.column();Dialog d=e.panel("Adjustment layer",page);
        e.label(page,"Applies to the entire frame. 50% is neutral.",15,42);
        e.slider(page,"Brightness",50+f.brightness/2,0,v->{f.brightness=2*v-100;e.stage.refresh();});
        e.slider(page,"Contrast",50+f.contrast/2,0,v->{f.contrast=2*v-100;e.stage.refresh();});
        e.slider(page,"Saturation",50+f.saturation/2,0,v->{f.saturation=2*v-100;e.stage.refresh();});
        e.button(page,l.hidden?"Show":"Hide",false,()->{l.hidden=!l.hidden;d.dismiss();});
        int at=e.strip.getProgress();
        if(at<Math.min(e.duration,l.end))e.button(page,"Start here",false,()->{l.start=at;d.dismiss();});
        if(at>l.start)e.button(page,"End here",false,()->{l.end=at;d.dismiss();});
        e.button(page,"Entire project",false,()->{l.start=0;l.end=Integer.MAX_VALUE;d.dismiss();});
        e.button(page,"Remove",false,()->{remove(e,ADJ);d.dismiss();});
        d.setOnDismissListener(x->e.update());d.show();
    }
}
