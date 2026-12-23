package dev.dahlia.editor;

import android.graphics.*;
import androidx.media3.common.OverlaySettings;
import androidx.media3.common.util.Size;
import androidx.media3.effect.BitmapOverlay;
import androidx.media3.effect.StaticOverlaySettings;

final class Layer {
    String uid=java.util.UUID.randomUUID().toString(),label="",group="";
    int row,link=-1,feather;
    boolean flipX,flipY,inverse;
    org.json.JSONArray cues;
    private int lastCue=-1;
    private FontLibrary library;
    int blur,mask,opening,closing=100;
    static final String[] MASKS={"Off","Circle","Box","Wipe right","Wipe up"};
    static int percent(int n){return Math.max(0,Math.min(100,n));}
    boolean animatedMask(){return mask!=0 && opening!=closing;}
    boolean needsCanvas(){return cues!=null||fx.parent>=0 || fx.blend!=0 || fx.key!=0 || mask!=0 || (blur>0 && motion().points.size()>1);}
    float aperture(int ms,int total){
        float t=Keys.tick((long)ms-start,Math.min(end,total)-start)/(float)Keys.END;
        return (opening+(closing-opening)*t)/100f;
    }
    int exposureStart(int ms){return Math.max(start,ms-Math.round(blur*.4f));}
    void drawAt(Canvas c,int width,int height,int ms,int total){
        if(cues!=null){
            int index=Captions.find(cues,ms-start);
            if(index<0)return;
            if(index!=lastCue){
                try{
                    org.json.JSONObject style=data();style.remove("cues");
                    image=styled(cues.optJSONArray(index).optString(2),style,library).image;
                    iw=image.getWidth();ih=image.getHeight();lastCue=index;
                }catch(org.json.JSONException invalid){return;}
            }
        }
        float a=opacity(ms,total);
        if(a<=0)return;
        Keys.Pose now=pose(ms,total);
        if(!needsCanvas()){draw(c,width,height,a,now);return;}
        int first=exposureStart(ms);
        Keys.Pose prev=pose(first,total);
        boolean moving=prev.x!=now.x || prev.y!=now.y || prev.angle!=now.angle || prev.scale!=now.scale;
        int count=moving?Math.min(8,ms-first+1):1;
        Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        // Sum premultiplied samples on a transparent layer so overlap keeps its opacity.
        if(count>1){
            c.saveLayer(0,0,width,height,null);
            brush.setBlendMode(BlendMode.PLUS);
        }
        for(int i=0;i<count;i++){
            int time=count==1?ms:first+Math.round((ms-first)*i/(float)(count-1));
            Keys.Pose p=count==1?now:pose(time,total);
            RectF r=bounds(width,height,p);
            float f=mask==0?1:aperture(time,total);
            if(mask!=0&&(inverse?f>=1:f<=0))continue;
            int weight=Math.round(255*a*(i+1)/count)-Math.round(255*a*i/count);
            brush.setAlpha(weight);
            c.save();
            c.rotate(angle+p.angle,r.centerX(),r.centerY());
            c.scale(flipX?-1:1,flipY?-1:1,r.centerX(),r.centerY());
            boolean soft=mask!=0&&f>0&&f<1&&feather>0;
            Path path=null;
            if(mask!=0&&f>0&&f<1){
                path=new Path();
                if(mask==1)path.addCircle(r.centerX(),r.centerY(),(float)Math.hypot(r.width(),r.height())*.5f*f,Path.Direction.CW);
                else{
                    RectF box=new RectF(r);
                    if(mask==2)box.inset(r.width()*(1-f)/2,r.height()*(1-f)/2);
                    if(mask==3)box.right=box.left+r.width()*f;
                    if(mask==4)box.top=box.bottom-r.height()*f;
                    path.addRect(box,Path.Direction.CW);
                }
                if(soft)c.saveLayer(r,null);
                else if(inverse)c.clipOutPath(path);else c.clipPath(path);
            }
            c.drawBitmap(fx.keyed(image),null,r,brush);
            if(soft){
                Paint erase=new Paint(Paint.ANTI_ALIAS_FLAG);
                erase.setBlendMode(BlendMode.DST_OUT);
                erase.setMaskFilter(new BlurMaskFilter(Math.max(.5f,Math.min(r.width(),r.height())*feather/400),BlurMaskFilter.Blur.NORMAL));
                if(!inverse)path.toggleInverseFillType();
                c.drawPath(path,erase);c.restore();
            }
            c.restore();
        }
        if(count>1)c.restore();
    }
    Keys keys=Keys.EMPTY,trial;
    Keys motion(){return trial==null?keys:trial;}
    Keys.Pose pose(int ms,int total){return motion().at(ms-start,Math.min(end,total)-start);}
    Bitmap image;
    float x=.5f,y=.5f,size=.4f,alpha=1;
    int iw,ih;
    float angle;
    static final String[] FONTS={"sans-serif","serif","monospace","cursive","sans-serif-condensed","sans-serif-rounded","sans-serif-light","sans-serif-black","nunito","sans-serif-thin","sans-serif-medium","serif-monospace","casual","nunito"};
    static Typeface nunito;
    static Typeface face(int index,boolean italic){
        int style=(index>=6?Typeface.NORMAL:Typeface.BOLD)|(italic?Typeface.ITALIC:0);
        if((index==8 || index==13) && nunito!=null)return Typeface.create(nunito,index==8?850:400,italic);
        return Typeface.create(FONTS[index],style);
    }
    int tracking,leading,fadeIn,fadeOut,stroke=10,edge=Color.BLACK;
    boolean glow;
    float opacity(int ms,int total){
        int stop=Math.min(total,end);
        if(!visible(ms)||ms>=stop)return 0;
        float scale=Math.max(1f,(fadeIn+fadeOut)/(float)(stop-start));
        float in=fadeIn==0?1:(ms-start)*scale/fadeIn;
        float out=fadeOut==0?1:(stop-ms)*scale/fadeOut;
        return pose(ms,total).alpha*alpha*Math.min(1,Math.min(in,out));
    }
    boolean italic,backplate,locked,hidden;
    String custom="";
    int font,ink=Color.WHITE;
    boolean outline,shadow=true;
    // Preserve legacy layer IDs so existing drafts keep their stacking order.
    static final int[] TEXT_SLOTS={1,5,7,8,9,10,11,12,13,14,15,16,17,18,19};
    static final int SECOND=StackTools.ADJ+1,COUNT=SECOND+1;
    static boolean video(int i){return i==2||i==SECOND;}
    final StackTools fx=new StackTools();
    static boolean text(int slot){return java.util.Arrays.binarySearch(TEXT_SLOTS,slot)>=0;}
    static boolean picture(int slot){return slot==0 || slot==4 || slot==6;}
    int start=0,end=Integer.MAX_VALUE;
    // Zero keeps the original project-clock behavior for older video layers.
    int videoMs,sourceIn;
    void place(int at,int videoLength){
        place(at,videoLength,3000);
    }
    void place(int at,int videoLength,int still){
        videoMs=videoLength;sourceIn=0;
        int length=videoMs>0?videoMs:still;
        start=Math.max(0,Math.min(at,Integer.MAX_VALUE-1-length));
        end=start+length;
    }
    long mediaTime(int time,long duration){
        return videoMs==0?LayoutMath.musicTime(time,0,duration):
            Math.min(videoMs-1L,sourceIn+Math.max(0L,(long)time-start));
    }
    void trimStart(int target){
        int prior=start;
        start=Math.max(Math.max(0,start-sourceIn),Math.min(end-1,target));
        sourceIn+=start-prior;
    }
    void trimEnd(int target){
        end=(int)Math.min(Integer.MAX_VALUE-1L,Math.min((long)start+videoMs-sourceIn,Math.max((long)start+1,target)));
    }
    Layer(Bitmap image){ this.image=image; iw=image.getWidth();ih=image.getHeight(); }
    Layer(int width,int height){image=null;iw=width;ih=height;x=.75f;y=.25f;}
    boolean visible(int ms){return !hidden && start<=ms && ms<end;}
    org.json.JSONObject data() throws org.json.JSONException {
        return new org.json.JSONObject().put("cues",cues).put("uid",uid).put("row",row).put("label",label).put("group",group)
            .put("link",link).put("flipX",flipX).put("flipY",flipY).put("inverse",inverse).put("feather",feather).put("fx",fx.data()).put("keys",keys.data()).put("blur",blur).put("mask",mask).put("opening",opening).put("closing",closing).put("x",x).put("y",y).put("size",size).put("alpha",alpha)
            .put("hidden",hidden).put("locked",locked).put("italic",italic).put("backplate",backplate).put("angle",angle).put("font",font).put("typeface",custom.isEmpty()?null:custom).put("ink",ink).put("outline",outline).put("shadow",shadow)
            .put("tracking",tracking).put("leading",leading).put("glow",glow)
            .put("fadeIn",fadeIn).put("fadeOut",fadeOut).put("stroke",stroke).put("edge",edge)
            .put("videoMs",videoMs==0?null:videoMs).put("sourceIn",videoMs==0?null:sourceIn).put("start",start).put("end",end).put("iw",iw).put("ih",ih);
    }
    void restore(org.json.JSONObject j){
        if(j==null)return;
        cues=j.optJSONArray("cues");lastCue=-1;
        uid=j.optString("uid",uid);row=Math.max(0,Math.min(Rows.MAX,j.optInt("row")));
        label=j.optString("label","");group=j.optString("group","");link=j.optInt("link",-1);
        flipX=j.optBoolean("flipX");flipY=j.optBoolean("flipY");inverse=j.optBoolean("inverse");feather=percent(j.optInt("feather"));
        keys=Keys.read(j.optJSONArray("keys"));
        fx.read(j.optJSONObject("fx"));
        blur=percent(j.optInt("blur"));mask=j.optInt("mask");if(mask<0||mask>=MASKS.length)mask=0;
        opening=percent(j.optInt("opening"));closing=percent(j.optInt("closing",100));
        tracking=j.optInt("tracking");leading=j.optInt("leading");glow=j.optBoolean("glow");
        fadeIn=j.optInt("fadeIn");fadeOut=j.optInt("fadeOut");
        edge=j.optInt("edge",Color.BLACK);stroke=j.optInt("stroke",10);
        angle=(float)j.optDouble("angle",0);font=j.optInt("font");ink=j.optInt("ink",Color.WHITE);
        hidden=j.optBoolean("hidden");locked=j.optBoolean("locked");italic=j.optBoolean("italic");backplate=j.optBoolean("backplate");
        String id=j.optString("typeface","");
        custom=FontLibrary.valid(id)?id:"";
        if(font<0 || font>=FONTS.length)font=0;
        outline=j.optBoolean("outline");shadow=j.optBoolean("shadow",true);
        x=(float)j.optDouble("x",x);y=(float)j.optDouble("y",y);
        size=(float)j.optDouble("size",size);alpha=(float)j.optDouble("alpha",alpha);
        start=j.optInt("start",0);end=j.optInt("end",Integer.MAX_VALUE);
        videoMs=Math.max(0,j.optInt("videoMs"));sourceIn=0;
        if(videoMs>0){
            sourceIn=Math.min(videoMs-1,Math.max(0,j.optInt("sourceIn")));
            start=Math.max(0,Math.min(Integer.MAX_VALUE-2,start));trimEnd(end);
        }
    }

    static Layer title(String text){return styled(text,null);}
    static Layer styled(String text,org.json.JSONObject style){
        return styled(text,style,null);
    }
    static Layer styled(String text,org.json.JSONObject style,FontLibrary library){
        Layer options=new Layer(1,1);options.restore(style);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Typeface imported=library==null?null:library.get(options.custom);
        paint.setTypeface(imported==null?face(options.font,options.italic):
            options.italic?Typeface.create(imported,imported.getWeight(),true):imported);
        paint.setLetterSpacing(options.tracking/100f);
        paint.setTextSize(112);
        String[] lines=text.split("\n");
        float width=1;
        for(String line:lines)width=Math.max(width,paint.measureText(line));
        float spacing=1+options.leading/100f;
        float height=(paint.descent()-paint.ascent())*(1+(lines.length-1)*spacing);
        paint.setTextSize(112*Math.min(1,Math.min(1820/width,1200/height)));
        float line=paint.descent()-paint.ascent();
        int pad=options.glow||options.italic?32:16;
        width=1;
        for(String value:lines)width=Math.max(width,paint.measureText(value));
        Bitmap b=Bitmap.createBitmap((int)Math.ceil(width)+2*pad,
            (int)Math.ceil(line*(1+(lines.length-1)*spacing))+2*pad,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(b);
        if(options.backplate){
            Paint bg=new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(Color.alpha(options.ink)>0 && Color.luminance(options.ink)<.3f?0xe6ffffff:0xcf000000);
            canvas.drawRoundRect(0,0,b.getWidth(),b.getHeight(),18,18,bg);
        }
        paint.setTextAlign(Paint.Align.CENTER);
        float baseline=pad-paint.ascent();
        for(String value:lines){
            if(options.glow)paint.setShadowLayer(16,0,0,options.ink);
            else if(options.shadow)paint.setShadowLayer(6,0,3,0xee000000);
            if(options.outline){
                paint.setColor(options.edge);paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(paint.getTextSize()*options.stroke/100f);
                paint.setStrokeJoin(Paint.Join.ROUND);
                canvas.drawText(value,b.getWidth()/2f,baseline,paint);
                paint.clearShadowLayer();
            }
            paint.setStyle(Paint.Style.FILL);paint.setColor(options.ink);
            canvas.drawText(value,b.getWidth()/2f,baseline,paint);
            baseline+=line*spacing;
        }
        Layer l=new Layer(b);l.library=library;
        l.size=.72f;
        l.y=.78f;l.restore(style);
        return l;
    }

    RectF bounds(int width,int height) {
        return bounds(width,height,Keys.ID);
    }
    RectF bounds(int width,int height,Keys.Pose p){
        float factor=LayoutMath.scale(width,height,iw,ih,size);
        float w=iw*factor,h=ih*factor;
        float cx=width*LayoutMath.center(x,w/width),cy=height*LayoutMath.center(y,h/height);
        cx=LayoutMath.clamp(cx+width*p.x,0,width);cy=LayoutMath.clamp(cy+height*p.y,0,height);w*=p.scale;h*=p.scale;
        return new RectF(cx-w/2,cy-h/2,cx+w/2,cy+h/2);
    }
    void draw(Canvas c){draw(c,c.getWidth(),c.getHeight());}
    void draw(Canvas c,int width,int height){ draw(c,width,height,alpha); }
    void draw(Canvas c,int width,int height,float opacity) {
        draw(c,width,height,opacity,Keys.ID);
    }
    void draw(Canvas c,int width,int height,float opacity,Keys.Pose p){
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        paint.setAlpha(Math.round(opacity*255));
        RectF r=bounds(width,height,p);
        c.save();c.rotate(angle+p.angle,r.centerX(),r.centerY());c.scale(flipX?-1:1,flipY?-1:1,r.centerX(),r.centerY());c.drawBitmap(fx.keyed(image),null,r,paint);c.restore();
    }
    StaticOverlaySettings settings(int w,int h,int inputWidth,boolean show){
        return settings(w,h,inputWidth,show?alpha:0);
    }
    StaticOverlaySettings settings(int w,int h,int inputWidth,float opacity){
        return settings(w,h,inputWidth,opacity,Keys.ID);
    }
    StaticOverlaySettings settings(int w,int h,int inputWidth,float opacity,Keys.Pose p){
        RectF r=bounds(w,h,p);
        float factor=r.width()/inputWidth;
        return new StaticOverlaySettings.Builder().setAlphaScale(opacity)
            .setBackgroundFrameAnchor(2*r.centerX()/w-1,1-2*r.centerY()/h)
            .setRotationDegrees(-angle-p.angle).setScale(flipX?-factor:factor,flipY?-factor:factor).build();
    }
    BitmapOverlay effect(int total) {
        return new BitmapOverlay(){
            int w,h;
            private OverlaySettings hidden=new StaticOverlaySettings.Builder().setAlphaScale(0).build();
            private OverlaySettings shown=new StaticOverlaySettings.Builder().build();
            @Override public Bitmap getBitmap(long us){ return image; }
            @Override public void configure(Size frame){
                w=frame.getWidth();h=frame.getHeight();
                shown=settings(w,h,iw,true);
            }
            @Override public OverlaySettings getOverlaySettings(long us){
                float a=opacity((int)(us/1000),total);
                return a<=0?hidden:a==alpha&&!keys.active()?shown:settings(w,h,iw,a,pose((int)(us/1000),total));
            }
        };
    }
}
