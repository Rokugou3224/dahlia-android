package dev.dahlia.editor;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import android.view.*;
import android.widget.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={29,33,34,35},manifest=Config.NONE)
public class SpongeTest {
    ListView library(View v){
        if(v instanceof ListView)return (ListView)v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                ListView l=library(g.getChildAt(i));if(l!=null)return l;
            }
        }
        return null;
    }
    @Test public void recovery()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();
        e.drafts().live.put(d.id,"{broken");
        e.prefs().edit().putString("backup:"+d.id,d.encode()).apply();
        e.home();
        ListView list=library(e.root);
        View card=list.getAdapter().getView(list.getHeaderViewsCount(),null,list);
        assertTrue(card.performClick());
        assertEquals("{broken",e.drafts().getString(d.id,null));
        assertEquals(2,e.drafts().getAll().size());
    }
    @Test public void repeatedFootage(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();
        Timeline.Clip c=d.timeline.clips.get(0).with(1,0,true,false,0,0);
        d.timeline=new Timeline(Arrays.asList(c,c));
        e.open(d);
        Sound a=new Sound(c.uri,0,0,c.length),b=new Sound(c.uri,c.length,0,c.length);
        a.extracted=b.extracted=true;d.sounds.add(a);d.sounds.add(b);
        e.removeTrack(a);
        assertFalse(d.timeline.clips.get(0).mute);assertTrue(d.timeline.clips.get(1).mute);
        e.closePlayers();
    }
    @Test public void splitSource(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();
        Timeline.Clip c=d.timeline.clips.get(0).with(1,0,true,false,0,0);
        d.timeline=new Timeline(Collections.singletonList(c)).split(2000);
        e.open(d);
        Sound a=new Sound(c.uri,0,0,c.length);a.extracted=true;d.sounds.add(a);
        e.removeTrack(a);
        for(Timeline.Clip piece:d.timeline.clips)assertFalse(piece.mute);
        e.closePlayers();
    }
    @Test public void invalidCanvas()throws Exception{
        Draft d=Benchmark.project();d.width=0;
        try{Draft.read(d.id,d.encode());fail("Zero-width canvas");}
        catch(IllegalArgumentException|org.json.JSONException expected){}
    }
    @Test public void overflowAudio()throws Exception{
        Draft d=Benchmark.project();d.sounds.add(new Sound("content://a",Integer.MAX_VALUE-1,0,4000));
        try{Draft.read(d.id,d.encode());fail("Track wraps below zero");}
        catch(IllegalArgumentException|org.json.JSONException expected){}
    }
    @Test public void holdWithoutMove(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();d.timeline=d.timeline.duplicate(0);
        e.open(d);e.seek(5900);
        Filmstrip f=e.strip;
        f.measure(View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY));
        f.layout(0,0,800,600);f.rows();
        float y=f.ruler+f.mainH/2,x=f.x(6200);
        f.onTouchEvent(MotionEvent.obtain(0,0,0,x,y,0));f.beginLayerDrag();
        f.onTouchEvent(MotionEvent.obtain(0,700,1,x,y,0));
        assertEquals(1,f.selectedClip);
        assertEquals(1,d.timeline.index(f.getProgress()));
        e.closePlayers();
    }
    @Test public void retainOtherHalf(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();
        Timeline.Clip c=d.timeline.clips.get(0).with(1,0,true,false,0,0);
        d.timeline=new Timeline(Collections.singletonList(c));
        e.open(d);
        Sound a=new Sound(c.uri,0,0,3000),b=new Sound(c.uri,3000,3000,3000);
        a.extracted=b.extracted=true;d.sounds.add(a);d.sounds.add(b);
        e.removeTrack(a);assertTrue(d.timeline.clips.get(0).mute);
        e.removeTrack(b);assertFalse(d.timeline.clips.get(0).mute);
        e.closePlayers();
    }
    @Test public void cancelledBenchmarkOnPause(){
        org.robolectric.android.controller.ActivityController<Editor> controller=Robolectric.buildActivity(Editor.class).setup();
        Editor e=controller.get();PreferencesPage p=new PreferencesPage(e);
        Benchmark b=new Benchmark(p);b.show();b.start(3);
        assertSame(b,e.benchmark);
        controller.pause();assertNull(e.benchmark);assertFalse(p.frame.getKeepScreenOn());
        controller.stop().destroy();
    }
    @Test public void firstFrameAppliesOnlyToDecodedVideo(){
        Draft d=Benchmark.project();
        Timeline.Clip video=d.timeline.clips.get(0);
        d.timeline=new Timeline(Arrays.asList(new Timeline.Clip("content://photo",0,1500,"image/jpeg"),
            video,video.with(50,0,false,false,0,0)));
        assertFalse(Editor.startsOnVideo(d));
        d.cursor=1500;assertTrue(Editor.startsOnVideo(d));
        d.cursor=7500;assertFalse(Editor.startsOnVideo(d));
        d.timeline=new Timeline(Collections.singletonList(video));
        d.musicSpan=9000;assertFalse(Editor.startsOnVideo(d));
    }
    @Test public void rotateAndReopen()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();d.title="Sample title";e.open(d);
        for(int i=0;i<16;i++){
            int w=e.dp(i%2==0?320:720),h=e.dp(i%2==0?720:320);
            e.root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            e.root.layout(0,0,w,h);e.seek(i*300);
            assertTrue(e.strip.getWidth()>0);assertTrue(e.strip.getHeight()>0);
        }
        e.leave();RecoveryTest.drain(e);assertNull(e.player);
        Draft saved=Draft.read(d.id,e.drafts().getString(d.id,""));
        assertEquals(4500,saved.cursor);assertEquals(d.title,saved.title);
        e.open(saved);assertEquals(4500,e.strip.getProgress());e.leave();RecoveryTest.drain(e);
    }
    @Test public void closingProjectDropsHistory(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();e.open(d);
        for(int i=0;i<60;i++){d.name="History "+i;e.persist();}
        assertEquals(50,e.journal.past.size());
        e.leave();RecoveryTest.drain(e);
        assertNull(e.journal);assertNull(e.history);assertNull(e.draft);
        assertNull(e.stage);assertNull(e.strip);assertNull(e.player);
        assertTrue(e.missing.isEmpty());
    }
}
