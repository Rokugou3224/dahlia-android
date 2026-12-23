package dev.dahlia.editor;

import android.content.Context;
import androidx.media3.common.C;
import androidx.media3.common.audio.*;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DefaultAudioSink;
import java.nio.ByteBuffer;
import java.util.List;

/** Identical per-channel PCM filters for playback and MP4 rendering. */
final class Tone extends BaseAudioProcessor {
    static final String[] names={"Clean","Bass boost","Voice","Underwater","Telephone","Echo"};
    final int mode;
    private float[] low,high,delay;
    private float a,b;
    private int cursor,channel;
    Tone(int mode){this.mode=mode;}
    static int valid(int mode){return mode>=0 && mode<names.length?mode:0;}
    static ExoPlayer player(Context context,int mode){
        return player(context,mode,null);
    }
    static ExoPlayer player(Context context,int mode,MusicMix mix){

        return new ExoPlayer.Builder(context,new DefaultRenderersFactory(context){
            @Override protected void buildAudioRenderers(Context c,int extensions,
                    androidx.media3.exoplayer.mediacodec.MediaCodecSelector selector,boolean fallback,
                    AudioSink sink,android.os.Handler handler,androidx.media3.exoplayer.audio.AudioRendererEventListener events,
                    java.util.ArrayList<Renderer> out){
                StartAudioSink timed=new StartAudioSink(sink);
                out.add(new androidx.media3.exoplayer.audio.MediaCodecAudioRenderer(c,getCodecAdapterFactory(),
                        selector,fallback,handler,events,timed){
                    @Override protected void onPositionReset(long positionUs,boolean joining) throws ExoPlaybackException {
                        super.onPositionReset(positionUs,joining);
                        timed.anchor(positionUs);
                    }
                });
            }
            @Override protected AudioSink buildAudioSink(Context c,boolean floats,boolean params){
                if(mode==0&&(mix==null||!mix.eq()))return super.buildAudioSink(c,floats,params);
                List<AudioProcessor> filters=chain(new java.util.ArrayList<>(),mode);
                if(mix!=null&&mix.eq())filters.add(new MusicMix.Processor(mix,null));
                return new DefaultAudioSink.Builder(c).setAudioProcessors(filters.toArray(new AudioProcessor[0])).build();
            }
        }).build();
    }
    static List<AudioProcessor> chain(List<AudioProcessor> processors,int mode){
        if(mode!=0)processors.add(new Tone(mode));
        return processors;
    }
    @Override protected AudioFormat onConfigure(AudioFormat f)throws AudioProcessor.UnhandledAudioFormatException{
        if(f.encoding!=C.ENCODING_PCM_16BIT)throw new AudioProcessor.UnhandledAudioFormatException(f);
        return f;
    }
    @Override protected void onFlush(){
        int channels=inputAudioFormat.channelCount, rate=inputAudioFormat.sampleRate;
        if(channels<=0 || rate<=0)return;
        low=new float[channels];high=new float[channels];cursor=channel=0;
        delay=mode==5?new float[Math.max(1,rate/4)*channels]:null;
        a=(float)(1-Math.exp(-2*Math.PI*(mode==3?520:mode==4?400:160)/rate));
        b=(float)(1-Math.exp(-2*Math.PI*(mode==4?2600:4300)/rate));
    }
    @Override public void queueInput(ByteBuffer in){
        ByteBuffer out=replaceOutputBuffer(in.remaining());
        while(in.remaining()>=2){
            float x=in.getShort(), y=x;
            int c=channel;
            low[c]+=a*(x-low[c]);high[c]+=b*(x-high[c]);
            switch(mode){
                case 1:y=.82f*x+.85f*low[c];break;
                case 2:y=.55f*x+.8f*(high[c]-low[c]);break;
                case 3:y=low[c];break;
                case 4:y=1.35f*(high[c]-low[c]);break;
                case 5:y=.78f*x+.36f*delay[cursor];delay[cursor]=y;
                    if(++cursor==delay.length)cursor=0;break;
            }
            if(++channel==low.length)channel=0;
            out.putShort((short)Math.max(-32768,Math.min(32767,Math.round(y))));
        }
        out.flip();
    }
}
