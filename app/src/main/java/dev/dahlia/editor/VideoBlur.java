package dev.dahlia.editor;

import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.*;
import androidx.media3.effect.*;
import org.json.JSONArray;
import static android.opengl.GLES20.*;

final class VideoBlur {
    static final VideoBlur OFF=new VideoBlur(0,0,0);
    final int mode,strength,angle;
    VideoBlur(int m,int s,int a){
        mode=m==1||m==2?m:0;
        strength=Math.min(100,Math.max(0,s));
        angle=Math.min(180,Math.max(0,a));
    }
    boolean enabled(){return mode!=0 && strength>0;}
    JSONArray data(){return new JSONArray().put(mode).put(strength).put(angle);}
    static VideoBlur read(JSONArray a){return a==null?OFF:new VideoBlur(a.optInt(0),a.optInt(1),a.optInt(2));}
    static boolean consecutive(long prev,long now){return now>prev && now-prev<=125000 && prev!=Long.MIN_VALUE;}
    static final class Feed implements GlEffect {
        volatile Timeline.Clip clip;
        final boolean preview;
        volatile int revision;
        Feed(Timeline.Clip c){clip=c;preview=c==null;}
        @Override public GlShaderProgram toGlShaderProgram(android.content.Context context,boolean hdr)throws VideoFrameProcessingException{
            try{return new Program(this,hdr);}
            catch(GlUtil.GlException ex){throw new VideoFrameProcessingException(ex);}
        }
    }
    static final String VERT="attribute vec4 pos; varying highp vec2 uv; void main(){gl_Position=pos;uv=pos.xy*.5+.5;}";
    // Auto estimates local movement by comparing a small patch with the prior source frame.
    // Sample along the best displacement only where the patch actually changed.
    static final String FRAG=
        "precision highp float; varying highp vec2 uv; uniform sampler2D src,prev; uniform float amount; uniform vec2 stepUV,axis; uniform int mode;"+
        "float sq(vec3 c){return dot(c,c);}"+
        "void main(){vec4 c=texture2D(src,uv);vec2 delta=axis;"+
        "if(mode==0){gl_FragColor=c;return;}"+
        "if(mode==3){vec3 diff=c.rgb-texture2D(prev,uv).rgb;float base=sq(diff);"+
        "if(base<.00012){gl_FragColor=vec4(.5,.5,0.,1.);return;}"+
        // Only compare neighboring pixels when a candidate improves the center.
        "vec2 spread=stepUV*max(1.,.002/max(stepUV.x,stepUV.y));"+
        "vec2 dx=vec2(spread.x,0.),dy=vec2(0.,spread.y);"+
        "vec3 x=texture2D(src,uv+dx).rgb,y=texture2D(src,uv+dy).rgb;"+
        "float best=base+.25*(sq(x-texture2D(prev,uv+dx).rgb)+sq(y-texture2D(prev,uv+dy).rgb));"+
        "float initial=best;vec2 v=vec2(0.);"+
        "float unit=clamp(.0014/max(stepUV.x,stepUV.y),1.,4.);"+
        "for(int i=0;i<7;i++){float r=unit*exp2(float(i));"+
        "for(int j=0;j<8;j++){vec2 dir=j==0?vec2(1.,0.):j==1?vec2(-1.,0.):j==2?vec2(0.,1.):j==3?vec2(0.,-1.):"+
        "j==4?vec2(1.,1.):j==5?vec2(-1.,1.):j==6?vec2(1.,-1.):vec2(-1.,-1.);"+
        "vec2 q=dir*r;vec2 pos=uv+q*stepUV;float score=sq(c.rgb-texture2D(prev,pos).rgb);"+
        "if(score<best){score+=.25*(sq(x-texture2D(prev,pos+dx).rgb)+sq(y-texture2D(prev,pos+dy).rgb));"+
        "if(score<best){best=score;v=q;}}if(best<.00002)break;}if(best<.00002)break;}"+
        "float confidence=smoothstep(.12,.75,1.-best/initial)*(1.-smoothstep(.04,.5,best));"+
        "float gate=smoothstep(.00012,.0007,base)*confidence;"+
        "gl_FragColor=vec4((128.+127.*v*stepUV/.25)/255.,gate,1.);return;}"+
        "if(mode==1){vec3 flow=texture2D(prev,uv).rgb;"+
        "vec2 offset=(flow.rg*255.-128.)/127.;delta=offset*.25*flow.b*2.5;"+
        "if(dot(delta,delta)<.00000001){gl_FragColor=c;return;}}"+
        "vec2 d=(mode==1?delta:stepUV*delta)*amount;vec4 sum=vec4(0.);"+
        "for(int i=0;i<17;i++){float t=float(i)/16.;sum+=texture2D(src,clamp(uv+d*(t-.5),vec2(0.),vec2(1.)));}"+
        "gl_FragColor=sum/17.;}";
    static int analysisSize(int side, int longest, boolean preview){
        int cap=preview?320:640;
        return Math.max(1,Math.round(side*Math.min(1f,cap/(float)Math.max(1,longest))));
    }
    static final class Program extends BaseGlShaderProgram {
        final Feed feed;
        final GlProgram shader;
        final boolean hdr;
        int w,h,previous,current,flow,aw,ah,revision;
        final int[] viewport=new int[4];
        long last=Long.MIN_VALUE;
        Timeline.Clip prior;
        final int[] framebuffer=new int[1],temp=new int[1];
        Program(Feed feed,boolean hdr)throws GlUtil.GlException{
            super(hdr,1);
            this.feed=feed;this.hdr=hdr;
            String code=feed.preview?FRAG.replace("i<17","i<7").replace("/16.","/6.").replace("sum/17.","sum/7."):FRAG;
            shader=new GlProgram(VERT,code);
            shader.setBufferAttribute("pos",GlUtil.getNormalizedCoordinateBounds(),4);
        }
        @Override public Size configure(int width,int height)throws VideoFrameProcessingException{
            try{clearHistory();}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}
            w=width;h=height;
            aw=analysisSize(w,Math.max(w,h),feed.preview);
            ah=analysisSize(h,Math.max(w,h),feed.preview);
            return new Size(w,h);
        }
        void clearHistory()throws GlUtil.GlException{
            last=Long.MIN_VALUE;prior=null;
            if(temp[0]!=0){glDeleteFramebuffers(1,temp,0);temp[0]=0;}
            if(previous!=0){GlUtil.deleteTexture(previous);previous=0;}
            if(current!=0){GlUtil.deleteTexture(current);current=0;}
            if(flow!=0){GlUtil.deleteTexture(flow);flow=0;}
        }
        @Override public void flush(){last=Long.MIN_VALUE;super.flush();}
        @Override public void release()throws VideoFrameProcessingException{
            try{try{clearHistory();}finally{shader.delete();}}
            catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}
            finally{super.release();}
        }
        void target(int tex)throws GlUtil.GlException{
            glBindFramebuffer(GL_FRAMEBUFFER,temp[0]);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,tex,0);
            glViewport(0,0,aw,ah);
            GlUtil.checkGlError();
        }
        void draw(int source,int second,int mode,float amount,double radians)throws GlUtil.GlException{
            shader.use();
            shader.setSamplerTexIdUniform("src",source,0);
            shader.setSamplerTexIdUniform("prev",second,1);
            shader.setIntUniform("mode",mode);
            shader.setFloatUniform("amount",amount);
            shader.setFloatsUniform("stepUV",new float[]{1f/(mode==3?aw:w),1f/(mode==3?ah:h)});
            float span=Math.min(w,h)*.12f;
            shader.setFloatsUniform("axis",new float[]{span*(float)Math.cos(radians),-span*(float)Math.sin(radians)});
            shader.bindAttributesAndUniforms();
            glDrawArrays(GL_TRIANGLE_STRIP,0,4);
            GlUtil.checkGlError();
        }
        @Override public void drawFrame(int texture,long us)throws VideoFrameProcessingException{
            Timeline.Clip clip=feed.clip;
            VideoBlur b=clip==null?OFF:clip.look.blur;
            boolean auto=b.enabled()&&b.mode==1;
            int stamp=feed.revision;
            try{
                int mode=!b.enabled()?0:auto&&(prior!=clip||revision!=stamp||!consecutive(last,us))?0:b.mode;
                if(auto){
                    glGetIntegerv(GL_FRAMEBUFFER_BINDING,framebuffer,0);
                    glGetIntegerv(GL_VIEWPORT,viewport,0);
                    try{
                        if(temp[0]==0)glGenFramebuffers(1,temp,0);
                        if(previous==0)previous=GlUtil.createTexture(aw,ah,false);
                        if(current==0)current=GlUtil.createTexture(aw,ah,false);
                        if(flow==0)flow=GlUtil.createTexture(aw,ah,false);
                        target(current);draw(texture,texture,0,0,0);
                        if(mode==1){target(flow);draw(current,previous,3,1,0);}
                        int swap=previous;previous=current;current=swap;
                    }finally{
                        glBindFramebuffer(GL_FRAMEBUFFER,framebuffer[0]);
                        glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
                    }
                }else if(previous!=0)clearHistory();
                draw(texture,mode==1?flow:texture,mode,b.strength*.01f,Math.toRadians(b.angle-clipRotation(clip)));
                prior=clip;last=auto?us:Long.MIN_VALUE;revision=stamp;
            }catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}
        }
        static int clipRotation(Timeline.Clip c){return c==null?0:c.rotation;}
    }
}
