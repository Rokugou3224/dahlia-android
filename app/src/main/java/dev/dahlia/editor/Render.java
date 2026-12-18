package dev.dahlia.editor;

import android.content.*;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.MediaStore;
import androidx.media3.common.*;
import androidx.media3.common.audio.*;
import androidx.media3.effect.*;
import androidx.media3.transformer.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

final class Render {
    /** Media3 supplies decoded PCM before the sequence mixer. */
    static final class Gain extends BaseAudioProcessor {
        final float value;
        int ms,in,out;
        long samples;
        @Override protected void onFlush(){samples=0;}
        float next(){
            if(in==0 && out==0)return value;
            return value*Sound.level((int)(samples++*1000L/inputAudioFormat.channelCount/inputAudioFormat.sampleRate),ms,in,out);
        }
        Gain(float value){ this.value=value; }
        @Override protected AudioFormat onConfigure(AudioFormat format)
                throws AudioProcessor.UnhandledAudioFormatException {
            if(format.encoding!=C.ENCODING_PCM_16BIT && format.encoding!=C.ENCODING_PCM_FLOAT)
                throw new AudioProcessor.UnhandledAudioFormatException(format);
            return format;
        }
        @Override public void queueInput(ByteBuffer input) {
            ByteBuffer out=replaceOutputBuffer(input.remaining());
            if(inputAudioFormat.encoding==C.ENCODING_PCM_FLOAT){
                while(input.hasRemaining()) out.putFloat(input.getFloat()*next());
            } else {
                while(input.hasRemaining()) out.putShort((short)Math.round(input.getShort()*next()));
            }
            out.flip();
        }
    }

    private static List<AudioProcessor> gain(int percent){
        return audio(percent,1,0,0,0);
    }
    static List<AudioProcessor> audio(int percent,float speed,int ms,int fadeIn,int fadeOut){
        return audio(percent,speed,ms,fadeIn,fadeOut,1f);
    }
    static List<AudioProcessor> audio(int percent,float speed,int ms,int fadeIn,int fadeOut,float pitch){
        // Media3 mixes PCM with a shared channel count, including across cuts.
        ChannelMixingAudioProcessor stereo=new ChannelMixingAudioProcessor();
        for(int channels=1;channels<=6;channels++)
            stereo.putChannelMixingMatrix(ChannelMixingMatrix.createForConstantPower(channels,2));
        List<AudioProcessor> processors=new ArrayList<>();
        processors.add(new ToInt16PcmAudioProcessor());
        processors.add(stereo);
        if(speed!=1){
            SonicAudioProcessor sonic=new SonicAudioProcessor();
            sonic.setSpeed(speed);sonic.setPitch(pitch);processors.add(sonic);
        }
        if(percent!=100 || fadeIn+fadeOut>0){
            Gain g=new Gain(percent/100f);
            g.ms=ms;g.in=fadeIn;g.out=fadeOut;processors.add(g);
        }
        return processors;
    }

    static MediaItem item(Timeline.Clip c){
        if(c.photo())return new MediaItem.Builder().setUri(Uri.parse(c.uri)).setMimeType(c.mime)
            .setImageDurationMs(c.length).build();
        MediaItem.ClippingConfiguration trim=new MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(c.from).setEndPositionMs(c.to).build();
        return new MediaItem.Builder().setUri(Uri.parse(c.uri)).setClippingConfiguration(trim).build();
    }

    static Composition project(Draft d,Layer[] layers,Uri song,int original,int music) {
        List<TextureOverlay> images=new ArrayList<>();
        int span=d.span(layers);
        for(int i=0;i<layers.length;i++)if(i!=2 && layers[i]!=null && !layers[i].hidden)images.add(layers[i].effect(span));
        List<Effect> effects=new ArrayList<>();
        if(d.fps>0)effects.add(FrameDropEffect.createDefaultFrameDropEffect(d.fps));
        else for(Timeline.Clip c:d.timeline.clips)if(c.fast()){effects.add(FrameDropEffect.createDefaultFrameDropEffect(60));break;}
        for(Timeline.Clip clip:d.timeline.clips)if(clip.fadeIn+clip.fadeOut>0){
            effects.add((RgbMatrix)(us,hdr)->{
                int t=(int)(us/1000),i=d.timeline.index(t);
                float a=d.timeline.clips.get(i).opacity(t-d.timeline.offsets[i]);
                a*=a;
                return new float[]{a,0,0,0,0,a,0,0,0,0,a,0,0,0,0,1};
            });break;
        }
        // Reserve a sampler for video on GPUs with eight texture units.
        for(int i=0;i<images.size();i+=7)
            effects.add(new OverlayEffect(new ArrayList<>(images.subList(i,Math.min(i+7,images.size())))));
        if(d.resolution>0 && d.resolution<Math.min(d.width,d.height)){
            float ratio=d.resolution/(float)Math.min(d.width,d.height);
            effects.add(Presentation.createForWidthAndHeight(Math.round(d.width*ratio/2)*2,
                Math.round(d.height*ratio/2)*2,Presentation.LAYOUT_SCALE_TO_FIT));
        }
        List<EditedMediaItem> main=new ArrayList<>();
        for(Timeline.Clip c:d.timeline.clips){
            Effect fit=Presentation.createForWidthAndHeight(d.width,d.height,c.fill?Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP:Presentation.LAYOUT_SCALE_TO_FIT);
            List<Effect> perClip=new ArrayList<>();
            if(c.speed!=1)perClip.add(new SpeedChangeEffect(c.speed));
            if(c.rotation!=0)perClip.add(new ScaleAndRotateTransformation.Builder().setRotationDegrees(-c.rotation).build());
            perClip.add(fit);
            if(c.look.graded()){
                float[] rgb=c.look.rgb();
                perClip.add((RgbMatrix)(us,hdr)->rgb);
            }
            if(c.look.entrance!=0 || c.look.zoom!=1||c.shiftX!=0||c.shiftY!=0){
                Matrix offset=new Matrix();
                // Media3 uses normalized coordinates with positive Y pointing up.
                perClip.add((MatrixTransformation)us->{
                    float r=c.look.remaining(us/1000,c.length),z=c.look.scale(r);
                    offset.setScale(z,z);
                    offset.postTranslate(2*c.look.x(c.shiftX,r),-2*c.look.y(c.shiftY,r));
                    return offset;
                });
            }
            EditedMediaItem.Builder builderItem=new EditedMediaItem.Builder(item(c));
            if(c.photo())builderItem.setFrameRate(d.fps==0?30:d.fps);
            main.add(builderItem.setRemoveAudio(original==0 || c.photo() || c.fast())
                .setEffects(new Effects(original==0 || c.photo() || c.fast()?Collections.emptyList():Tone.chain(audio(c.mute?0:original,c.speed,c.length,c.fadeIn,c.fadeOut,c.pitch()),d.originalFilter),perClip)).build());
        }
        if(span>d.timeline.total){
            Timeline.Clip black=new Timeline.Clip("android.resource://dev.dahlia.editor/raw/timeline_black",0,span-d.timeline.total,"image/png");
            main.add(new EditedMediaItem.Builder(item(black)).setFrameRate(d.fps==0?30:d.fps).setRemoveAudio(true)
                .setEffects(new Effects(Collections.emptyList(),Collections.singletonList(Presentation.createForWidthAndHeight(d.width,d.height,Presentation.LAYOUT_SCALE_TO_FIT)))).build());
        }
        List<EditedMediaItemSequence> sequences=new ArrayList<>();
        Layer pip=layers[2]!=null && !layers[2].hidden?layers[2]:null;
        // Media3 draws the primary sequence on top. The non-looping edit fixes the end.
        if(pip!=null){
            EditedMediaItem top=new EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(d.pip)))
                .setRemoveAudio(true).build();
            sequences.add(new EditedMediaItemSequence.Builder(top).setIsLooping(true).build());
        }
        sequences.add(new EditedMediaItemSequence.Builder(main).build());
        if(song!=null && music>0){
            EditedMediaItem track=new EditedMediaItem.Builder(MediaItem.fromUri(song))
                .setRemoveVideo(true).setEffects(new Effects(Tone.chain(gain(music),d.musicFilter),Collections.emptyList())).build();
            sequences.add(new EditedMediaItemSequence.Builder(track).setIsLooping(true).build());
        }
        for(Sound s:d.sounds)if(!s.muted && s.at<span && s.volume>0)sequences.add(s.sequence(span));
        Composition.Builder builder=new Composition.Builder(sequences)
            .experimentalSetForceAudioTrack(original>0 && main.size()>1)
            .setEffects(new Effects(Collections.emptyList(),effects))
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL);
        if(pip!=null)builder.setVideoCompositorSettings(new VideoCompositorSettings(){
            final OverlaySettings normal=new StaticOverlaySettings.Builder().build();
            final OverlaySettings shown=pip.settings(d.width,d.height,pip.iw,true);
            final OverlaySettings hidden=pip.settings(d.width,d.height,pip.iw,false);
            @Override public androidx.media3.common.util.Size getOutputSize(List<androidx.media3.common.util.Size> sizes){
                return new androidx.media3.common.util.Size(d.width,d.height);
            }
            @Override public OverlaySettings getOverlaySettings(int id,long us){
                return id==0?(pip.visible((int)(us/1000))?shown:hidden):normal;
            }
        });
        return builder.build();
    }

    static void publish(Context context,File file,boolean photo) throws IOException {
        ContentResolver resolver=context.getContentResolver();
        ContentValues row=new ContentValues();
        row.put(MediaStore.MediaColumns.DISPLAY_NAME,"Dahlia-"+System.currentTimeMillis()+(photo?".jpg":".mp4"));
        row.put(MediaStore.MediaColumns.RELATIVE_PATH,(photo?"Pictures":"Movies")+"/Dahlia");
        row.put(MediaStore.MediaColumns.MIME_TYPE,photo?"image/jpeg":"video/mp4");
        row.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri target=resolver.insert(photo?MediaStore.Images.Media.EXTERNAL_CONTENT_URI:
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,row);
        if(target==null) throw new IOException("No output file");
        boolean saved=false;
        try {
            try(InputStream in=new BufferedInputStream(new FileInputStream(file));
                OutputStream out=resolver.openOutputStream(target,"w")){
                if(out==null) throw new IOException("No output stream");
                byte[] block=new byte[65536];
                int n;
                while((n=in.read(block))!=-1) out.write(block,0,n);
            }
            row.clear();
            row.put(MediaStore.MediaColumns.IS_PENDING,0);
            saved=resolver.update(target,row,null,null)==1;
            if(!saved) throw new IOException("Could not publish");
        } finally {
            if(!saved) resolver.delete(target,null,null);
        }
    }

    static void cover(Context context,Draft draft,int ms,Layer[] layers,File file) throws IOException {
        Timeline t=draft.timeline;
        Uri source=Uri.parse(t.clips.get(t.index(ms)).uri);
        int position=t.sourceTime(ms);
        try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
            Bitmap b;
            if(ms>=t.total)b=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888);
            else if(t.clips.get(t.index(ms)).photo())b=Photos.read(context,source,2160);
            else{
                r.setDataSource(context,source);
                b=r.getScaledFrameAtTime(position*1000L,MediaMetadataRetriever.OPTION_CLOSEST,2160,2160);
            }
            if(b==null) throw new IOException("No video frame");
            float scale=Math.min(1,2160f/Math.max(draft.width,draft.height));
            int w=Math.max(1,Math.round(scale*draft.width)),h=Math.max(1,Math.round(scale*draft.height));
            Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(result);
            c.drawColor(Color.BLACK);
            Matrix m=new Matrix();
            int index=t.index(ms);
            Timeline.Clip clip=t.clips.get(index);
            boolean swap=clip.rotation%180!=0;
            float sx=w/(float)(swap?b.getHeight():b.getWidth()),sy=h/(float)(swap?b.getWidth():b.getHeight());
            float zoom=clip.fill?Math.max(sx,sy):Math.min(sx,sy);
            m.postTranslate(-b.getWidth()/2f,-b.getHeight()/2f);
            float phase=clip.look.remaining(ms-t.offsets[index],clip.length),z=zoom*clip.look.scale(phase);
            m.postRotate(clip.rotation);m.postScale(z,z);
            m.postTranslate(w*(.5f+clip.look.x(clip.shiftX,phase)),h*(.5f+clip.look.y(clip.shiftY,phase)));
            Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);
            if(clip.look.graded())p.setColorFilter(new ColorMatrixColorFilter(clip.look.matrix()));
            p.setAlpha(Math.round(255*clip.opacity(ms-t.offsets[index])));
            c.save();
            
            if(ms<t.total)c.drawBitmap(b,m,p);c.restore();
            Layer pip=layers[2]!=null && !layers[2].hidden?layers[2]:null;
            if(pip!=null && pip.visible(ms)){
                try(MediaMetadataRetriever v=new MediaMetadataRetriever()){
                    v.setDataSource(context,Uri.parse(draft.pip));
                    long length=Long.parseLong(v.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                    Bitmap frame=v.getScaledFrameAtTime((ms%length)*1000L,MediaMetadataRetriever.OPTION_CLOSEST,1600,1600);
                    if(frame==null)throw new IOException("Overlay frame unavailable");
                    p.setAlpha(Math.round(255*pip.alpha));
                    RectF rect=pip.bounds(w,h);
                    c.save();c.rotate(pip.angle,rect.centerX(),rect.centerY());
                    c.drawBitmap(frame,null,rect,p);c.restore();
                }
            }
            for(int i=0;i<layers.length;i++)if(i!=2 && layers[i]!=null && layers[i].visible(ms))layers[i].draw(c,w,h,layers[i].opacity(ms,draft.span(layers)));
            try(FileOutputStream out=new FileOutputStream(file)){
                if(!result.compress(Bitmap.CompressFormat.JPEG,95,out)) throw new IOException("JPEG failed");
            }
        }
    }
}
