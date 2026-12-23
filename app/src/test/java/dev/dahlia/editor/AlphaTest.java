package dev.dahlia.editor;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={29,33,34,35},manifest=Config.NONE)
public class AlphaTest {
    @Test public void lookRoundTrip() throws Exception {
        Look old=Look.read(new org.json.JSONArray("[2,10,0,0,0,0,0]"));
        assertEquals(0,old.entrance);assertEquals(10,old.value(0));
        int[] colors=new int[15];colors[13]=75;
        Look l=Look.read(old.colors(colors).tones(120,30).motion(5,700).zoom(3).data());
        assertEquals(120,l.shadowHue);assertEquals(700,l.ms);
        assertTrue(l.rgb()[13]>0);assertEquals(3,l.scale(0),0.001);
        for(int i=1;i<=5;i++){
            Look a=l.motion(i,500);
            assertEquals(1,a.remaining(0,100),0);
            assertEquals(0,a.remaining(99,100),0);
            assertEquals(0,a.remaining(500,3000),0);
        }
    }
    @Test public void exportEntrance() throws Exception {
        Draft d=Benchmark.project();Timeline.Clip c=d.timeline.clips.get(0);
        d.timeline=new Timeline(java.util.Collections.singletonList(c.styled(c.look.motion(2,500))));
        boolean moved=false;
        for(Object fx:Render.project(d,new Layer[Layer.COUNT],null,100,50).sequences.get(0).editedMediaItems.get(0).effects.videoEffects){
            if(fx instanceof androidx.media3.effect.MatrixTransformation){
                androidx.media3.effect.MatrixTransformation m=(androidx.media3.effect.MatrixTransformation)fx;
                float[] point={0,0};m.getMatrix(0).mapPoints(point);
                if(point[1]<-1){
                    moved=true;point[1]=0;m.getMatrix(500000).mapPoints(point);
                    assertEquals(0,point[1],.001f);
                }
            }
        }
        assertTrue(moved);
    }
    @Test public void rampEntrance(){
        Timeline.Clip c=Benchmark.project().timeline.clips.get(0);
        java.util.List<Timeline.Clip> parts=MotionTools.ramp(c.styled(c.look.motion(3,200)),new float[]{1,2,1,2,1});
        assertEquals(3,parts.get(0).look.entrance);
        for(int i=1;i<parts.size();i++)assertEquals(0,parts.get(i).look.entrance);
        assertEquals(c.to,parts.get(parts.size()-1).to);
    }
    @Test public void applyAndRestore() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();d.timeline=d.timeline.duplicate(0);e.open(d);
        Adjust a=new Adjust(e,0,true);a.show();a.select(2);a.duration=700;a.apply();
        Adjust b=new Adjust(e,0,false);b.show();b.select(13);b.color[13]=50;b.dark=240;b.all.setChecked(true);b.apply();
        Adjust cancel=new Adjust(e,0,true);cancel.show();cancel.select(4);cancel.dialog.dismiss();
        e.leave();RecoveryTest.drain(e);Draft saved=Draft.read(d.id,e.drafts().getString(d.id,""));
        assertEquals(2,saved.timeline.clips.get(0).look.entrance);
        assertEquals(0,saved.timeline.clips.get(1).look.entrance);
        for(Timeline.Clip c:saved.timeline.clips){assertEquals(50,c.look.value(13));assertEquals(240,c.look.shadowHue);}
    }
}
