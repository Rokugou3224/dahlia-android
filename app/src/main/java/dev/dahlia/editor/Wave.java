package dev.dahlia.editor;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import java.nio.*;

/** Peak envelope from the decoded soundtrack. No recording permission or audio output. */
final class Wave {
    final float[] peaks=new float[1024];
    volatile boolean stopped;
    int length;
    boolean analyze;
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
                        int bin=(int)Math.max(0,Math.min(peaks.length-1,info.presentationTimeUs*peaks.length/(length*1000L)));
                        for(int p=b.position();p+4<=b.limit();p+=floats?20:10){
                            float a=floats?b.getFloat(p):b.getShort(p)/32768f;
                            peaks[bin]=Math.max(peaks[bin],Math.abs(a));
                        }
                    }
                    codec.releaseOutputBuffer(k,false);
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                }
                return !stopped;
            }
        }catch(Exception ignored){}finally{
            try{if(codec!=null)codec.release();}catch(RuntimeException ignored){}
            try{extractor.release();}catch(RuntimeException ignored){}
        }
        return false;
    }
}
