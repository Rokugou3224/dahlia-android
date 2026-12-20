package dev.dahlia.editor;

import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.*;
import androidx.media3.effect.*;
import static android.opengl.GLES20.*;

// TextureView consumes premultiplied pixels. Media3's export compositor applies
// SRC_ALPHA itself, so supply straight RGB there.
final class VideoKey implements GlEffect {
    final int color;
    final float limit;
    final boolean preview;
    VideoKey(StackTools fx,boolean preview){
        this.preview=preview;color=fx.key;limit=(186-1.7f*fx.tolerance)/255f;
    }
    static final String FRAG="precision highp float; varying highp vec2 uv; uniform sampler2D src; uniform float threshold,green,premul;"+
        "void main(){vec4 c=texture2D(src,uv);float d=mix(c.b-max(c.r,c.g),c.g-max(c.r,c.b),green);"+
        "float a=c.a*clamp((threshold-d)*7.96875,0.,1.);gl_FragColor=vec4(c.rgb*mix(1.,a,premul),a);}";
    public GlShaderProgram toGlShaderProgram(android.content.Context context,boolean hdr)throws VideoFrameProcessingException{
        try{return new Program(hdr);}catch(GlUtil.GlException x){throw new VideoFrameProcessingException(x);}
    }
    final class Program extends BaseGlShaderProgram {
        final GlProgram shader;
        Program(boolean hdr)throws GlUtil.GlException{
            super(hdr,1);
            shader=new GlProgram(VideoBlur.VERT,FRAG);
            shader.setBufferAttribute("pos",GlUtil.getNormalizedCoordinateBounds(),4);
        }
        public Size configure(int w,int h){return new Size(w,h);}
        public void drawFrame(int texture,long us)throws VideoFrameProcessingException{
            try{
                shader.use();
                shader.setSamplerTexIdUniform("src",texture,0);
                shader.setFloatUniform("threshold",limit);
                shader.setFloatUniform("green",color==1?1f:0f);
                shader.setFloatUniform("premul",preview?1f:0f);
                shader.bindAttributesAndUniforms();
                glDrawArrays(GL_TRIANGLE_STRIP,0,4);GlUtil.checkGlError();
            }catch(GlUtil.GlException x){throw new VideoFrameProcessingException(x);}
        }
        public void release()throws VideoFrameProcessingException{
            try{shader.delete();}catch(GlUtil.GlException x){throw new VideoFrameProcessingException(x);}
            finally{super.release();}
        }
    }
}
