package dev.dahlia.editor;
import java.nio.*;
import androidx.media3.common.audio.AudioProcessor.AudioFormat;
import androidx.media3.common.C;

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk=35,manifest=org.robolectric.annotation.Config.NONE)
public class EditorTest {
    @org.junit.Test public void geometryTimingAndAudio() throws Exception {
        int n=0;
        for(int w:new int[]{360,1080,1920,3840})for(int h:new int[]{240,1080,1920,2160})
        for(int iw:new int[]{24,2048,768})for(int ih:new int[]{64,1024,2048})
        for(float s:new float[]{.05f,.4f,1})for(float x:new float[]{0,.33f,.5f,.99f,1}){
            float f=LayoutMath.scale(w,h,iw,ih,s),sw=f*iw/w,sh=f*ih/h;
            assert Math.abs(Math.max(sw,sh)-s)<1e-5;
            for(float span:new float[]{sw,sh}){
                float c=LayoutMath.center(x,span);
                assert c-span/2>=-1e-5 && c+span/2<=1.00001;
                n++;
            }
        }
        System.out.println(n+" layer placement checks passed");
        assert LayoutMath.musicTime(99,100,23)==0;
        assert LayoutMath.musicTime(100,100,23)==0;
        assert LayoutMath.musicTime(1000,100,300)==0;
        assert LayoutMath.musicTime(1140,100,300)==140;
        assert LayoutMath.musicTime(2000,200,-1)==1800;
        System.out.println("Music timing checks passed");
        for(int encoding:new int[]{C.ENCODING_PCM_16BIT,C.ENCODING_PCM_FLOAT}){
            Render.Gain gain=new Render.Gain(.5f);
            gain.configure(new AudioFormat(48000,2,encoding));
            gain.flush();
            ByteBuffer b=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder());
            if(encoding==C.ENCODING_PCM_16BIT)b.putShort((short)-32000).putShort((short)8000);
            else b.putFloat(-.5f).putFloat(.25f);
            b.flip();
            gain.queueInput(b);
            ByteBuffer out=gain.getOutput();
            if(encoding==C.ENCODING_PCM_16BIT)assert out.getShort()==-16000 && out.getShort()==4000;
            else assert out.getFloat()==-.25f && out.getFloat()==.125f;
            assert !out.hasRemaining();
        }
        System.out.println("PCM gain tests passed");
    }
}
