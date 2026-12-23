package dev.dahlia.editor;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.ForwardingAudioSink;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Preserve the video time before the first PCM packet, including after a seek.
 * Renderer reset and buffer times are both in renderer microseconds. */
final class StartAudioSink extends ForwardingAudioSink {
    private long start=C.TIME_UNSET;
    private int rate,stride,frames,sent,chunk;
    private ByteBuffer silence;

    StartAudioSink(AudioSink sink){super(sink);}
    void anchor(long positionUs){
        start=positionUs;
        frames=sent=chunk=0;
    }
    @Override public void flush(){
        super.flush();
        anchor(C.TIME_UNSET);
    }
    @Override public void configure(Format format,int size,int[] channels) throws AudioSink.ConfigurationException {
        super.configure(format,size,channels);
        rate=format.sampleRate;
        stride=format.pcmEncoding==C.ENCODING_PCM_16BIT ? 2*format.channelCount : 0;
    }
    static int padding(long gap,int rate,int stride){
        // Ignore codec priming jitter and implausible timestamps. Never allocate per gap.
        if(gap<40000 || gap>2000000 || rate<=0 || rate>384000 || stride<=0 || stride>64)return 0;
        return (int)((gap*rate+500000)/1000000);
    }
    @Override public boolean handleBuffer(ByteBuffer input,long time,int count)
            throws AudioSink.InitializationException,AudioSink.WriteException {
        if(start!=C.TIME_UNSET && input.hasRemaining()){
            if(frames==0)frames=padding(time-start,rate,stride);
            while(sent<frames){
                if(chunk==0){
                    if(silence==null)silence=ByteBuffer.allocateDirect(8192).order(ByteOrder.nativeOrder());
                    chunk=Math.min(frames-sent,silence.capacity()/stride);
                    silence.clear();
                    silence.limit(chunk*stride);
                }
                // Back pressure requires retrying the identical buffer and timestamp.
                if(!super.handleBuffer(silence,start+sent*1000000L/rate,1))return false;
                sent+=chunk;
                chunk=0;
            }
            start=C.TIME_UNSET;
        }
        return super.handleBuffer(input,time,count);
    }
}
