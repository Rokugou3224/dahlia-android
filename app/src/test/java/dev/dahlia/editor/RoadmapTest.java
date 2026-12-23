package dev.dahlia.editor;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class RoadmapTest {
    @Test public void beatCorrectionsSurviveReload()throws Exception{
        MusicMix mix=new MusicMix();mix.bpm=82.5;mix.divisions=2;
        mix.beats.addAll(BeatEdit.pulses(30000,mix.bpm,0,2));
        assertEquals(Rhythm.grid(30000,165,0),mix.beats);
        mix.erase(364);mix.beats.add(380);mix.manual.add(380);
        MusicMix copy=new MusicMix();copy.read(mix.data());
        assertTrue(copy.suppressed(365));assertFalse(copy.suppressed(380));
        assertEquals(380,BeatEdit.snap(copy,385,30));
        assertEquals(2,copy.divisions);assertTrue(copy.downbeat(2909));
    }
    @Test public void roughCutPreservesOriginal(){
        Timeline base=new Timeline(Arrays.asList(new Timeline.Clip("one",0,3000),new Timeline.Clip("two",0,3000)));
        Timeline copy=BeatEdit.rough(base,Rhythm.grid(6000,120,0),2);
        assertEquals(2000,copy.total);assertEquals(6000,base.total);
        assertEquals("two",copy.clips.get(1).uri);
    }
    @Test public void accented165(){
        Rhythm rhythm=new Rhythm(30000);
        for(int beat=0;beat<82;beat++){
            int i=(int)Math.round(beat*6000.0/165)+3;
            rhythm.power[1][i]=(beat%2==0?1:.5f);
        }
        rhythm.detect(0,50,30000,30000);assertEquals(165,rhythm.bpm,1);
        assertEquals(3000,rhythm.section(0,30000,30000).power[1].length);
    }
    @Test public void adaptiveAnalysis(){
        assertEquals(320,VideoBlur.analysisSize(3840,3840,true));
        assertEquals(360,VideoBlur.analysisSize(2160,3840,false));
        assertEquals(144,VideoBlur.analysisSize(144,256,true));
    }
    @Test public void workspaceRotation(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        e.prefs().edit().putBoolean("studio",true).apply();e.open(Benchmark.project());
        Studio s=e.studio;assertTrue(s.alternate);
        for(int w:new int[]{400,900}){
            int h=w==400?900:450;
            s.measure(android.view.View.MeasureSpec.makeMeasureSpec(e.dp(w),1073741824),android.view.View.MeasureSpec.makeMeasureSpec(e.dp(h),1073741824));
            s.layout(0,0,e.dp(w),e.dp(h));
            assertTrue(e.strip.getHeight()>0);assertTrue(s.shortcuts.getHeight()>0);
            assertTrue(s.shortcuts.getRight()<=s.getWidth());
            assertTrue(w==400?s.shortcuts.getTop()>=e.stage.getBottom():s.shortcuts.getLeft()>=e.strip.getRight());
        }
        e.home();
    }
}
