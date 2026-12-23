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
    // Share one transparent surface across bitmap layers to keep stacking order
    // and cap memory use on high-resolution timelines.
    static BitmapOverlay composite(Layer[] layers,int span){
        return new BitmapOverlay(){
            Bitmap surface;
            Canvas canvas;
            OverlaySettings placement;
            @Override public void configure(androidx.media3.common.util.Size frame){
                int w=frame.getWidth(),h=frame.getHeight();
                float k=Math.min(1f,1920f/Math.max(w,h));
                surface=Bitmap.createBitmap(Math.max(1,Math.round(w*k)),Math.max(1,Math.round(h*k)),Bitmap.Config.ARGB_8888);
                canvas=new Canvas(surface);
                placement=new StaticOverlaySettings.Builder().setScale(w/(float)surface.getWidth(),h/(float)surface.getHeight()).build();
            }
            @Override public OverlaySettings getOverlaySettings(long us){return placement;}
            @Override public Bitmap getBitmap(long us){
                surface.eraseColor(Color.TRANSPARENT);
                StackTools.draw(canvas,layers,surface.getWidth(),surface.getHeight(),(int)(us/1000),span,-1);
                return surface;
            }
        };
    }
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

    static float[] fadeMatrix(Timeline.Clip clip,int time){
        float a=clip.opacity(time);
        a*=a;
        return new float[]{a,0,0,0,0,a,0,0,0,0,a,0,0,0,0,1};
    }

    // Keep the overlay sequence aligned without repeating footage or adding an audio gap.
    static Layer[] scene(Layer[] layers,Layer[] art){
        Layer[] scene=layers.clone();
        for(int j=0;j<scene.length;j++)if(art[j]==null&&scene[j]!=null){
            // Keep parents available for matrix evaluation without painting them twice.
            Layer source=scene[j];
            Layer proxy=new Layer(source.iw,source.ih);
            try{proxy.restore(source.data());}catch(org.json.JSONException bad){throw new IllegalArgumentException(bad);}
            proxy.hidden=true;scene[j]=proxy;
        }
        return scene;
    }
    static EditedMediaItem spacer(int ms,Draft d){
        Timeline.Clip blank=new Timeline.Clip("android.resource://dev.dahlia.editor/raw/timeline_black",0,ms,"image/png");
        return new EditedMediaItem.Builder(item(blank)).setRemoveAudio(true).setFrameRate(d.fps==0?30:d.fps).build();
    }
    static Composition project(Draft d,Layer[] layers,Uri song,int original,int music) {
        return project(d,layers,song,original,music,0);
    }

    static Composition project(Draft d,Layer[] layers,Uri song,int original,int music,long overlayMs) {
        List<TextureOverlay> images=new ArrayList<>();
        int span=d.span(layers);
        // Non-video artwork between two video inputs gets a transparent timed input.
        Map<Integer,Layer[]> bands=new HashMap<>();
        List<Integer> videos=new ArrayList<>();
        int key=-1;
        for(int slot:Rows.order(layers)){
            if(layers[slot].hidden)continue;
            if(Layer.video(slot)){videos.add(0,slot);key=slot;}
            else bands.computeIfAbsent(key,k->new Layer[layers.length])[slot]=layers[slot];
        }
        Layer[] front=bands.remove(key);
        if(front==null)front=new Layer[layers.length];
        boolean compositeNeeded=false;
        for(Layer l:front)if(l!=null&&l.needsCanvas())compositeNeeded=true;
        if(compositeNeeded)images.add(composite(scene(layers,front),span));
        else for(int i:Rows.order(front))images.add(front[i].effect(span));
        List<Effect> effects=new ArrayList<>();
        if(d.fps>0)effects.add(FrameDropEffect.createDefaultFrameDropEffect(d.fps));
        else for(Timeline.Clip c:d.timeline.clips)if(c.fast()){effects.add(FrameDropEffect.createDefaultFrameDropEffect(60));break;}
        for(int i=videos.size();i>0;i--){
            int below=i==videos.size()?-1:videos.get(i);
            if(bands.containsKey(below))videos.add(i,-100-below);
        }
        // A composition-wide fade would also darken a video overlay.
        if(videos.isEmpty())for(Timeline.Clip clip:d.timeline.clips)if(clip.look.keys.active()||clip.fadeIn>0||clip.fadeOut>0){
            effects.add((RgbMatrix)(us,hdr)->{
                int t=(int)(us/1000),i=d.timeline.index(t);
                return fadeMatrix(d.timeline.clips.get(i),t-d.timeline.offsets[i]);
            });break;
        }
        // Reserve a sampler for video on GPUs with eight texture units.
        for(int i=0;i<images.size();i+=7)
            effects.add(new OverlayEffect(new ArrayList<>(images.subList(i,Math.min(i+7,images.size())))));
        Layer adjustment=StackTools.adjustment(layers);
        if(adjustment!=null && !adjustment.hidden){
            float[] filtered=StackTools.grade(adjustment,adjustment.start).rgb(),identity=Look.DEFAULT.rgb();
            effects.add((RgbMatrix)(us,hdr)->adjustment.visible((int)(us/1000))?filtered:identity);
        }
        if(d.resolution>0 && d.resolution<Math.min(d.width,d.height)){
            float ratio=d.resolution/(float)Math.min(d.width,d.height);
            effects.add(Presentation.createForWidthAndHeight(Math.round(d.width*ratio/2)*2,
                Math.round(d.height*ratio/2)*2,Presentation.LAYOUT_SCALE_TO_FIT));
        }
        List<EditedMediaItem> main=new ArrayList<>();
        for(Timeline.Clip c:d.timeline.clips){
            Effect fit=Presentation.createForWidthAndHeight(d.width,d.height,c.fill?Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP:Presentation.LAYOUT_SCALE_TO_FIT);
            List<Effect> perClip=new ArrayList<>();
            if(!c.photo() && c.look.blur.enabled())perClip.add(new VideoBlur.Feed(c));
            if(c.speed!=1)perClip.add(new SpeedChangeEffect(c.speed));
            if(c.look.mirror!=0)perClip.add(new ScaleAndRotateTransformation.Builder().setScale((c.look.mirror&1)!=0?-1:1,(c.look.mirror&2)!=0?-1:1).build());
            if(c.rotation!=0)perClip.add(new ScaleAndRotateTransformation.Builder().setRotationDegrees(-c.rotation).build());
            perClip.add(fit);
            if(c.look.graded()){
                float[] rgb=c.look.rgb();
                perClip.add((RgbMatrix)(us,hdr)->rgb);
            }
            if(c.look.keys.active()||c.look.entrance!=0 || c.look.zoom!=1||c.shiftX!=0||c.shiftY!=0){
                Matrix offset=new Matrix();
                // Media3 uses normalized coordinates with positive Y pointing up.
                perClip.add((MatrixTransformation)us->{
                    float r=c.look.remaining(us/1000,c.length),z=c.look.scale(r);
                    Keys.Pose k=c.look.keys.at(us/1000,c.length);
                    // Rotate in pixel space before returning to normalized coordinates.
                    offset.setScale(z*k.scale*d.width,z*k.scale*d.height);
                    offset.postRotate(-k.angle);
                    offset.postScale(1f/d.width,1f/d.height);
                    offset.postTranslate(2*(k.x+c.look.x(c.shiftX,r)),-2*(k.y+c.look.y(c.shiftY,r)));
                    return offset;
                });
            }
            if(!videos.isEmpty() && (c.look.keys.active()||c.fadeIn>0||c.fadeOut>0))
                perClip.add((RgbMatrix)(us,hdr)->fadeMatrix(c,(int)(us/1000)));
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
        // A silent tail cannot introduce audio. We only need forced silence if
        // a later real clip may introduce audio after an image or silent video.
        boolean force=false;
        for(int i=1;i<d.timeline.clips.size();i++)if(!main.get(i).removeAudio)force=true;
        for(int slot:videos){
            if(slot<0){
                Layer[] art=bands.get(-100-slot);
                Layer[] scene=scene(layers,art);
                List<Effect> fx=Arrays.asList(Presentation.createForWidthAndHeight(d.width,d.height,Presentation.LAYOUT_SCALE_TO_FIT),
                    new AlphaScale(0f),new OverlayEffect(Collections.singletonList(composite(scene,span))));
                EditedMediaItem band=spacer(span,d).buildUpon().setEffects(new Effects(Collections.emptyList(),fx)).build();
                sequences.add(new EditedMediaItemSequence.Builder(band).build());continue;
            }
            Layer pip=layers[slot];
            MediaItem source=MediaItem.fromUri(Uri.parse(slot==2?d.pip:d.pip2));
            EditedMediaItem.Builder overlayItem=new EditedMediaItem.Builder(source).setRemoveAudio(true);
            if(pip.fx.key!=0)overlayItem.setEffects(new Effects(Collections.emptyList(),Collections.singletonList(new VideoKey(pip.fx,false))));
            EditedMediaItem top=overlayItem.build();
            if(pip.videoMs>0){
                EditedMediaItemSequence.Builder once=new EditedMediaItemSequence.Builder();
                if(pip.start>0)once.addItem(spacer(pip.start,d));
                MediaItem part=source.buildUpon().setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(pip.sourceIn).setEndPositionMs((long)pip.sourceIn+pip.end-pip.start).build()).build();
                once.addItem(new EditedMediaItem.Builder(part).setRemoveAudio(true).setEffects(top.effects).build());
                if(span>pip.end)once.addItem(spacer(span-pip.end,d));
                sequences.add(once.build());
            }else if(!force)sequences.add(new EditedMediaItemSequence.Builder(top).setIsLooping(true).build());
            else{
                // Media3 1.6.1 applies forceAudioTrack to every sequence. For
                // looping video-only input it passes TIME_UNSET to the silence
                // generator. Bound each repetition and clip the last one.
                if(overlayMs<=0)throw new IllegalStateException("Overlay duration unavailable");
                long copies=(span-1L)/overlayMs+1;
                if(copies>100000)throw new IllegalArgumentException("Too many overlay repeats");
                EditedMediaItemSequence.Builder bounded=new EditedMediaItemSequence.Builder();
                for(long j=1;j<copies;j++)bounded.addItem(top);
                long rest=span-(copies-1)*overlayMs;
                if(rest==overlayMs)bounded.addItem(top);
                else{
                    MediaItem last=source.buildUpon().setClippingConfiguration(
                        new MediaItem.ClippingConfiguration.Builder().setEndPositionMs(rest).build()).build();
                    bounded.addItem(new EditedMediaItem.Builder(last).setRemoveAudio(true).setEffects(top.effects).build());
                }
                sequences.add(bounded.build());
            }
        }
        sequences.add(new EditedMediaItemSequence.Builder(main).build());
        if(song!=null && music>0){
            List<AudioProcessor> audioFx=Tone.chain(gain(music),d.musicFilter);
            if(d.mix.eq()||d.mix.duck!=0||!d.mix.volume.isEmpty())audioFx.add(new MusicMix.Processor(d.mix,d.sounds));
            EditedMediaItem track=new EditedMediaItem.Builder(MediaItem.fromUri(song))
                .setRemoveVideo(true).setEffects(new Effects(audioFx,Collections.emptyList())).build();
            sequences.add(new EditedMediaItemSequence.Builder(track).setIsLooping(true).build());
        }
        for(Sound s:d.sounds)if(!s.muted && s.at<span && s.volume>0)sequences.add(s.sequence(span));
        Composition.Builder builder=new Composition.Builder(sequences)
            .experimentalSetForceAudioTrack(force)
            .setEffects(new Effects(Collections.emptyList(),effects))
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL);
        if(!videos.isEmpty())builder.setVideoCompositorSettings(new VideoCompositorSettings(){
            final OverlaySettings normal=new StaticOverlaySettings.Builder().build();
            final OverlaySettings[] shown=new OverlaySettings[videos.size()],hidden=new OverlaySettings[videos.size()];
            {
                for(int i=0;i<videos.size();i++){
                    if(videos.get(i)<0)continue;
                    Layer l=layers[videos.get(i)];
                    shown[i]=l.settings(d.width,d.height,l.iw,true);
                    hidden[i]=l.settings(d.width,d.height,l.iw,false);
                }
            }
            @Override public androidx.media3.common.util.Size getOutputSize(List<androidx.media3.common.util.Size> sizes){
                return new androidx.media3.common.util.Size(d.width,d.height);
            }
            @Override public OverlaySettings getOverlaySettings(int id,long us){
                if(id<0||id>=videos.size()||videos.get(id)<0)return normal;
                Layer pip=layers[videos.get(id)];
                int ms=(int)(us/1000);
                if(!pip.visible(ms))return hidden[id];
                if(!pip.keys.active()&&pip.fadeIn==0&&pip.fadeOut==0)return shown[id];
                int total=d.span(layers);
                return pip.settings(d.width,d.height,pip.iw,pip.opacity(ms,total),pip.pose(ms,total));
            }
        });
        return builder.build();
    }

    static void publish(Context context,File file,boolean photo) throws IOException {
        ContentResolver resolver=context.getContentResolver();
        android.content.SharedPreferences log=ExportRecovery.journal(context);
        String key="uri:"+file.getName();
        String prior=photo?null:log.getString(key,null);
        Uri target=prior==null?null:Uri.parse(prior);
        if(target!=null){
            try(android.database.Cursor cursor=resolver.query(target,new String[]{MediaStore.MediaColumns.IS_PENDING},null,null,null)){
                if(cursor==null)throw new IOException("Gallery unavailable");
                if(!cursor.moveToFirst())target=null;
                else if(cursor.getInt(0)==0)return;
            }
        }
        ContentValues row=new ContentValues();
        row.put(MediaStore.MediaColumns.DISPLAY_NAME,"Dahlia-"+System.currentTimeMillis()+(photo?".jpg":".mp4"));
        row.put(MediaStore.MediaColumns.RELATIVE_PATH,(photo?"Pictures":"Movies")+"/Dahlia");
        row.put(MediaStore.MediaColumns.MIME_TYPE,photo?"image/jpeg":"video/mp4");
        row.put(MediaStore.MediaColumns.IS_PENDING,1);
        if(target==null)target=resolver.insert(photo?MediaStore.Images.Media.EXTERNAL_CONTENT_URI:
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,row);
        if(target==null) throw new IOException("No output file");
        boolean saved=false;
        try {
            if(!photo&&!log.edit().putString(key,target.toString()).commit())throw new IOException("Cannot record gallery destination");
            try(InputStream in=new BufferedInputStream(new FileInputStream(file));
                OutputStream out=resolver.openOutputStream(target,"wt")){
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
            if(!saved && photo)resolver.delete(target,null,null);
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
            Keys.Pose key=clip.look.keys.at(ms-t.offsets[index],clip.length);
            m.postScale((clip.look.mirror&1)!=0?-1:1,(clip.look.mirror&2)!=0?-1:1);m.postRotate(clip.rotation+key.angle);m.postScale(z*key.scale,z*key.scale);
            m.postTranslate(w*(.5f+key.x+clip.look.x(clip.shiftX,phase)),h*(.5f+key.y+clip.look.y(clip.shiftY,phase)));
            Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);
            if(clip.look.graded())p.setColorFilter(new ColorMatrixColorFilter(clip.look.matrix()));
            p.setAlpha(Math.round(255*clip.opacity(ms-t.offsets[index])));
            c.save();
            
            if(ms<t.total)c.drawBitmap(b,m,p);c.restore();
            int low=-1;
            for(int slot:Rows.order(layers))if(Layer.video(slot)&&!layers[slot].hidden){
            int high=Rows.rank(layers,slot);
            StackTools.band(c,layers,w,h,ms,draft.span(layers),-1,low,high);
            low=high;
            Layer pip=slot<layers.length?layers[slot]:null;
            if(pip!=null && pip.visible(ms)){
                try(MediaMetadataRetriever v=new MediaMetadataRetriever()){
                    v.setDataSource(context,Uri.parse(slot==2?draft.pip:draft.pip2));
                    long length=Long.parseLong(v.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                    if(length<=0)throw new IOException("Invalid overlay duration");
                    Bitmap frame=v.getScaledFrameAtTime(pip.mediaTime(ms,length)*1000L,MediaMetadataRetriever.OPTION_CLOSEST,1600,1600);
                    if(frame==null)throw new IOException("Overlay frame unavailable");
                    Paint overlay=new Paint(Paint.FILTER_BITMAP_FLAG);
                    Keys.Pose pose=pip.pose(ms,draft.span(layers));
                    overlay.setAlpha(Math.round(255*pip.opacity(ms,draft.span(layers))));
                    RectF rect=pip.bounds(w,h,pose);
                    c.save();c.rotate(pip.angle+pose.angle,rect.centerX(),rect.centerY());
                    StackTools matte=new StackTools();matte.key=pip.fx.key;matte.tolerance=pip.fx.tolerance;
                    c.scale(pip.flipX?-1:1,pip.flipY?-1:1,rect.centerX(),rect.centerY());c.drawBitmap(matte.keyed(frame),null,rect,overlay);c.restore();
                }
            }
            }
            StackTools.band(c,layers,w,h,ms,draft.span(layers),-1,low,Integer.MAX_VALUE);
            Layer adj=StackTools.adjustment(layers);
            if(adj!=null && adj.visible(ms)){
                Bitmap filtered=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                new Canvas(filtered).drawBitmap(result,0,0,StackTools.filter(adj,ms));
                c.drawBitmap(filtered,0,0,null);filtered.recycle();
            }
            try(FileOutputStream out=new FileOutputStream(file)){
                if(!result.compress(Bitmap.CompressFormat.JPEG,95,out)) throw new IOException("JPEG failed");
            }
        }
    }
}
