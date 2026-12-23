package dev.dahlia.editor;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import java.nio.*;

/** Peak envelope from the decoded soundtrack. No recording permission or audio output. */
final class Wave {
    float[] peaks=new float[1024];
    volatile boolean stopped;
    int length;
    boolean analyze,measuring;
    double energy,peak;
    long samples;
    int level(){
        if(samples==0||energy<=0||peak<=0)return 0;
        return (int)Math.floor(100*Math.min(8,Math.min(.89/peak,.126/Math.sqrt(energy/samples))));
    }
    static void normalize(Editor e){
        Uri song=e.song;Draft project=e.draft;
        if(song==null)return;
        Wave task=new Wave();task.measuring=true;int span=e.duration;
        e.toast("Measuring soundtrack…");
        e.io.execute(()->{
            boolean ok=task.decode(e,song,span);
            e.main.post(()->{
                if(e.draft!=project||!song.equals(e.song)||e.stage==null)return;
                if(!ok||task.level()==0){e.toast("Unable to measure soundtrack");return;}
                if(e.imagePending){e.toast("Wait for media and retry");return;}
                LayerPanel.apply(e,d->{d.music=Math.min(100,task.level());d.mix.boost=Math.max(100,task.level());});
                e.toast("Music "+task.level()+"% · −18 dB RMS target, −1 dB peak limit before effects");
            });
        });
    }
    Rhythm rhythm;
    boolean decode(Context context,Uri uri,int projectMs){
        MediaExtractor extractor=new MediaExtractor();
        MediaCodec codec=null;
        try{
            extractor.setDataSource(context,uri,null);
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat f=extractor.getTrackFormat(i);
                String type=f.getString(MediaFormat.KEY_MIME);
                if(!type.startsWith("audio/"))continue;
                length=(int)Math.min(projectMs,f.getLong(MediaFormat.KEY_DURATION,projectMs*1000L)/1000);
                if(length<1)return false;
                if(analyze)rhythm=new Rhythm(length);
                else peaks=new float[Math.max(1024,Math.min(32768,length/10))];
                int rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                extractor.selectTrack(i);
                codec=MediaCodec.createDecoderByType(type);
                codec.configure(f,null,null,0);
                codec.start();
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
                boolean eos=false,floats=false;
                int idle=0;
                while(!stopped && idle++<500){
                    int index=eos?-1:codec.dequeueInputBuffer(3000);
                    if(index>=0){
                        int n=extractor.readSampleData(codec.getInputBuffer(index),0);
                        eos=n<0 || extractor.getSampleTime()>=length*1000L;
                        codec.queueInputBuffer(index,0,eos?0:n,eos?0:extractor.getSampleTime(),
                            eos?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0);
                        if(!eos)extractor.advance();
                    }
                    int k=codec.dequeueOutputBuffer(info,6000);
                    if(k==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                        rate=codec.getOutputFormat().getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        channels=codec.getOutputFormat().getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                        floats=codec.getOutputFormat().getInteger(MediaFormat.KEY_PCM_ENCODING,2)==AudioFormat.ENCODING_PCM_FLOAT;
                    }
                    if(k<0)continue;
                    idle=0;
                    if(info.size>0){
                        ByteBuffer b=codec.getOutputBuffer(k).order(ByteOrder.nativeOrder());
                        if(analyze&&rate>0&&channels>0){
                            rhythm.rate(rate);
                            int bytes=floats?4:2,stride=bytes*channels;
                            for(int p=b.position();p+stride<=b.limit();p+=stride){
                                int idx=(int)((info.presentationTimeUs+(p-b.position())/stride*1000000L/rate)/10000);
                                float v=0;
                                for(int c=0;c<channels;c++)v+=floats?b.getFloat(p+c*bytes):b.getShort(p+c*bytes)/32768f;
                                rhythm.sample(v/channels,idx);
                            }
                        }
                        if(!analyze&&channels>0&&rate>0){
                            int bytes=floats?4:2,stride=bytes*channels;
                            for(int p=b.position();p+stride<=b.limit();p+=measuring?stride:stride*2){
                                long us=info.presentationTimeUs+(p-b.position())/stride*1000000L/rate;
                                int bin=(int)Math.max(0,Math.min(peaks.length-1,us*peaks.length/(length*1000L)));
                                for(int ch=0;ch<channels;ch++){
                                    float sample=floats?b.getFloat(p+ch*bytes):b.getShort(p+ch*bytes)/32768f;
                                    if(measuring){energy+=sample*sample;peak=Math.max(peak,Math.abs(sample));samples++;}
                                    peaks[bin]=Math.max(peaks[bin],Math.abs(sample));
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(k,false);
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                }
                return !stopped&&idle<500;
            }
        }catch(Exception ignored){}finally{
            try{if(codec!=null)codec.release();}catch(RuntimeException ignored){}
            try{extractor.release();}catch(RuntimeException ignored){}
        }
        return false;
    }
}
