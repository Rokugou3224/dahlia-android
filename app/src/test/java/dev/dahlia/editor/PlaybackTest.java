package dev.dahlia.editor;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.exoplayer.audio.AudioSink;
import java.nio.ByteBuffer;
import java.lang.reflect.Proxy;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class PlaybackTest {
    @Test public void earlyAudioAndDrift(){
        assertEquals(0,StartAudioSink.padding(-500000,48000,4));
        assertEquals(0,StartAudioSink.padding(21000,48000,4));
        assertEquals(0,StartAudioSink.padding(3000000,48000,4));
        assertEquals(26658,StartAudioSink.padding(604500,44100,4));
        assertEquals(0,StartAudioSink.padding(604500,48000,0));
        assertTrue(AudioSync.realign(-500,2000));
        assertFalse(AudioSync.realign(500,1000));
        assertFalse(AudioSync.realign(AudioSync.difference(10,990,1000),2000));
    }
    @Test public void lateFirstAudioAndPartialWrites() throws Exception {
        long base=1000000000000L;
        ByteBuffer pcm=ByteBuffer.allocateDirect(128);
        int[] bytes={0},real={0};
        ByteBuffer[] pending={null};
        AudioSink inner=(AudioSink)Proxy.newProxyInstance(AudioSink.class.getClassLoader(),new Class[]{AudioSink.class},
            (proxy,method,args)->{
                if(!method.getName().equals("handleBuffer"))return null;
                ByteBuffer b=(ByteBuffer)args[0];
                if(b==pcm){real[0]++;return true;}
                if(pending[0]==null){
                    assertEquals(base+bytes[0]/4*1000000L/48000,(long)args[1]);
                    pending[0]=b;
                    b.getInt();bytes[0]+=4;
                    return false;
                }
                assertSame(pending[0],b);pending[0]=null;
                bytes[0]+=b.remaining();
                while(b.hasRemaining())assertEquals(0,b.getInt());
                return true;
            });
        StartAudioSink sink=new StartAudioSink(inner);
        sink.configure(new Format.Builder().setPcmEncoding(C.ENCODING_PCM_16BIT).setSampleRate(48000).setChannelCount(2).build(),0,null);
        sink.anchor(base);
        for(int i=0;i<20 && !sink.handleBuffer(pcm,base+750000,1);i++)assertEquals(0,pcm.position());
        assertEquals(1,real[0]);assertEquals(36000*4,bytes[0]);
        assertTrue(sink.handleBuffer(pcm,base+780000,1));
        sink.flush();sink.anchor(base+750000);
        assertTrue(sink.handleBuffer(pcm,base+750000,1));
        assertEquals(3,real[0]);assertEquals(36000*4,bytes[0]);
    }
}
