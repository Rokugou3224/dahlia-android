package dev.dahlia.editor;

import android.graphics.*;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.net.Uri;
import androidx.media3.common.*;
import androidx.media3.effect.*;
import androidx.media3.transformer.*;
import java.io.*;
import java.util.Arrays;
import java.util.Collections;

final class BloomQuality {
    static final int[] HEIGHT={480,720,1080,1440,2160};
    static final int[] WIDTH={848,1280,1920,2560,3840};
    static final int[] RATE={24,30,60};
    static final int BASE=4;
    final int width,height,fps;
    BloomQuality(int i){
        width=WIDTH[i/3];height=HEIGHT[i/3];fps=RATE[i%3];
    }
    String label(){return (height==2160?"4K":height+"p")+" · "+fps+" fps";}
    static boolean[] supported(){
        boolean[] result=new boolean[15];
        try{
            MediaCodecInfo[] list=new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
            java.util.List<MediaCodecInfo> avc=new java.util.ArrayList<>();
            for(MediaCodecInfo info:list){
                if(info.isHardwareAccelerated()&&!info.isAlias()&&Arrays.asList(info.getSupportedTypes()).contains("video/avc"))avc.add(info);
            }
            for(int i=0;i<result.length;i++){
                BloomQuality q=new BloomQuality(i);
                boolean encoder=false,decoder=false;
                for(MediaCodecInfo info:avc){
                    try{
                        MediaCodecInfo.CodecCapabilities caps=info.getCapabilitiesForType("video/avc");
                        if(!caps.getVideoCapabilities().areSizeAndRateSupported(q.width,q.height,q.fps))continue;
                        if(info.isEncoder()){
                            for(int color:caps.colorFormats)
                                if(color==MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)encoder=true;
                        }else decoder=true;
                        if(encoder&&decoder){result[i]=true;break;}
                    }catch(RuntimeException ignored){}
                }
            }
        }catch(RuntimeException ignored){}
        return result;
    }
    static int next(boolean[] supported,int from,int rate){
        for(int i=rate;i<supported.length;i+=3)if(i>from&&supported[i])return i;
        return -1;
    }
    boolean smooth(double preview,double drops,double exportMs,int heat){
        return preview>=fps*.9&&drops<=fps*.06&&exportMs<=6000&&heat<android.os.PowerManager.THERMAL_STATUS_MODERATE;
    }
    boolean matches(ExportResult r){
        return matches(r.width,r.height,r.videoFrameCount,r.durationMs);
    }
    boolean matches(int w,int h,int frames,long duration){
        return w==width&&h==height&&Math.abs(frames-6*fps)<=2&&duration>=5800&&duration<=6200;
    }
    // Rasterize a small deterministic pattern once. Media3 creates the full-size moving AVC clip.
    EditedMediaItem sample(File png)throws IOException{
        Bitmap bmp=Bitmap.createBitmap(960,540,Bitmap.Config.ARGB_8888);
        try(FileOutputStream out=new FileOutputStream(png)){
            Canvas c=new Canvas(bmp);
            c.drawColor(0xff221730);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            for(int i=0;i<240;i++){
                p.setColor(Color.HSVToColor(new float[]{245+i%95,.54f,.95f}));
                c.drawCircle(i*179%960,i*113%540,3+i%19,p);
            }
            if(!bmp.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();
        }finally{bmp.recycle();}
        MediaItem image=new MediaItem.Builder().setUri(Uri.fromFile(png)).setMimeType("image/png").setImageDurationMs(6000).build();
        MatrixTransformation motion=us->{
            Matrix m=new Matrix();
            m.setScale(1.5f,1.5f);
            m.postRotate(us*.00006f);
            return m;
        };
        Effect size=Presentation.createForWidthAndHeight(width,height,Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP);
        return new EditedMediaItem.Builder(image).setFrameRate(fps).setRemoveAudio(true)
            .setEffects(new Effects(Collections.emptyList(),Arrays.asList(motion,size))).build();
    }
}
