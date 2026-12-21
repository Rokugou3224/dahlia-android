package dev.dahlia.editor;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class ReliabilityTest {
    @Test public void frameAccuracy()throws Exception{
        for(int fps:new int[]{24,30,60})for(int length:new int[]{5000,15000,30000,60000,300000,600000}){
            long last=-1;
            for(int f=0;f<length*fps/1000;f++){
                int ms=Math.round(f*1000f/fps);
                long tick=Keys.tick(ms,length);
                assertTrue(tick>last);assertEquals(ms,Keys.ms(tick,length));last=tick;
            }
        }
        TreeMap<Long,Keys.Pose> p=new TreeMap<>();
        p.put(Keys.tick(17,600000),Keys.ID);p.put(Keys.tick(33,600000),new Keys.Pose(1,0,1,0,1));
        Keys k=new Keys(p,Easing.LINEAR);
        assertEquals(2,KeyPanel.parse(KeyPanel.encode(k)).points.size());
        assertEquals(1,KeyPanel.parse(KeyPanel.encode(k,true)).points.size());
        assertEquals(2,k.points.size());
        assertEquals(1,k.reversed().reversed().at(33,600000).x,0);
    }
    @Test public void generationsAndDelete()throws Exception{
        ProjectStore store=ProjectStore.get(RuntimeEnvironment.getApplication());
        Draft d=Benchmark.project();
        for(int i=0;i<6;i++){d.name="Edit "+i;store.save(d.id,d.encode(),true,null);}
        d.cursor=24;store.save(d.id,d.encode(),false,null);
        store.disk.submit(()->{}).get();
        assertFalse(store.dirty(d.id));assertEquals(3,store.history(d.id).size());
        assertEquals("Edit 4",Draft.read(d.id,store.backup(d.id)).name);
        store.save(d.id,"broken",true,null);
        store.disk.submit(()->{}).get();assertTrue(store.dirty(d.id));
        assertEquals(4,ProjectStore.generations(new java.io.File(store.root,d.id)).length);
        store.save(d.id,d.encode(),true,null);store.delete(d.id,ok->{});
        store.disk.submit(()->{}).get();assertNull(store.getString(d.id,null));
        assertFalse(new java.io.File(store.root,d.id).exists());
    }
    @Test public void syntheticTempoRange()throws Exception{
        for(int bpm=30;bpm<=300;bpm++){
            Rhythm r=new Rhythm(30000);
            for(double i=5;i<2999.5;i+=6000./bpm)r.power[1][(int)Math.round(i)]=1;
            r.detect(0,50,30000,30000);assertEquals(bpm,r.bpm,1);
        }
        MusicMix m=new MusicMix();m.beats.add(300);m.manual.add(300);m.bpm=220;
        MusicMix copy=new MusicMix();copy.read(m.data());assertEquals(m.manual,copy.manual);assertEquals(220,copy.bpm,0);
    }
    @Test public void pendingRenderIsRecoverable()throws Exception{
        android.content.Context c=RuntimeEnvironment.getApplication();
        java.io.File tmp=ExportRecovery.begin(c);
        assertEquals(0,ExportRecovery.pending(c).length);
        java.nio.file.Files.write(tmp.toPath(),new byte[]{1,2,3});
        java.io.File ready=ExportRecovery.complete(tmp);
        assertEquals(ready,ExportRecovery.pending(c)[0]);assertFalse(Workspace.scratch(ready));
        assertTrue(ExportRecovery.guidance("ERROR_CODE_ENCODING_FAILED",new Exception()).contains("720p"));
        assertTrue(ready.delete());
    }
    @Test public void motionSectionsAndFreeze(){
        Timeline.Clip clip=new Timeline.Clip("test",0,6000);
        clip=clip.styled(clip.look.withKeys(Keys.preset(0)));
        Timeline t=new Timeline(Collections.singletonList(clip));
        assertEquals(1.2,clip.region(3000,6000).look.keys.at(0,3000).scale,.001);
        assertEquals(1.2,t.trim(3000,true).clips.get(0).look.keys.at(0,3000).scale,.001);
        Timeline frozen=MotionTools.freeze(t,3000,"freeze");
        assertEquals(1.2,frozen.clips.get(1).look.keys.at(1830,2000).scale,.001);
        assertEquals(1.2,frozen.clips.get(2).look.keys.at(0,3000).scale,.001);
    }
    @Test public void migrateAndRestart()throws Exception{
        android.content.Context context=RuntimeEnvironment.getApplication();
        Draft draft=Benchmark.project();
        draft.name="Backup";
        context.getSharedPreferences("preferences",0).edit().putString("backup:"+draft.id,draft.encode()).commit();
        draft.name="Current";
        context.getSharedPreferences("projects",0).edit().putString(draft.id,draft.encode()).commit();
        ProjectStore store=new ProjectStore(context);
        store.disk.submit(()->{}).get();
        assertFalse(store.old.contains(draft.id));
        ProjectStore reopened=new ProjectStore(context);
        assertEquals("Current",Draft.read(draft.id,reopened.getString(draft.id,"")).name);
        assertEquals("Backup",Draft.read(draft.id,reopened.backup(draft.id)).name);
        store.disk.shutdown();reopened.disk.shutdown();
    }
    @Test public void preserveManualCorrections()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=Benchmark.project();e.open(d);
            d.mix.beats.add(123);d.mix.manual.add(123);
            e.applyBeats(Rhythm.grid(6000,200,0),200,0,false);
            assertTrue(d.mix.beats.contains(123));
            e.applyBeats(Rhythm.grid(6000,100,0),100,0,true);
            assertFalse(d.mix.beats.contains(123));assertTrue(d.mix.manual.isEmpty());
        }finally{e.home();}
    }
    @Test public void portableAndLegacyAnimation()throws Exception{
        Draft d=Benchmark.project();
        Timeline.Clip c=d.timeline.clips.get(0);
        TreeMap<Long,Keys.Pose> keys=new TreeMap<>();
        keys.put(1L,Keys.ID);keys.put(2L,new Keys.Pose(.5f,0,1,0,1));
        d.timeline=new Timeline(Collections.singletonList(c.styled(c.look.withKeys(new Keys(keys,Easing.LINEAR)))));
        JSONObject copy=new JSONObject(d.encode());
        Legacy conversion=new Legacy();conversion.convert(copy);
        assertEquals(2,conversion.shifted);assertEquals(1,conversion.merged);
        assertEquals(1,Draft.read(d.id,copy.toString()).timeline.clips.get(0).look.keys.points.size());
        assertEquals(2,Draft.read(d.id,d.encode()).timeline.clips.get(0).look.keys.points.size());
    }
    @Test public void damagedLayerStopsBeforeOpening()throws Exception{
        Draft d=Benchmark.project();
        JSONArray bad=new JSONArray().put(Easing.LINEAR.data()).put(Keys.TAG).put(new JSONArray().put(-1));
        d.layers[0]=new JSONObject().put("keys",bad);
        assertFalse(ProjectStore.valid(d.id,d.encode()));
    }
}
