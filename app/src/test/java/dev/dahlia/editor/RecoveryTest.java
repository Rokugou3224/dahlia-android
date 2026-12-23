package dev.dahlia.editor;
import java.util.*;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class RecoveryTest {
    static void drain(Editor e){
        try{e.drafts().disk.submit(()->{}).get(10,java.util.concurrent.TimeUnit.SECONDS);}
        catch(Exception ex){throw new AssertionError(ex);}
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }
    @Test public void leaveWaitsForLatestSave(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();e.open(d);
        d.name="Last change";e.leave();
        assertSame(d,e.draft);
        drain(e);
        assertNull(e.draft);
        assertTrue(new ProjectStore(e).getString(d.id,"").contains("Last change"));
    }
    @Test public void blockedStorageKeepsEditorOpen()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();
        File root=e.drafts().root;root.mkdirs();
        File block=new File(root,d.id);assertTrue(block.createNewFile());
        e.open(d);e.leave();drain(e);
        assertSame(d,e.draft);assertTrue(e.drafts().dirty(d.id));
        assertTrue(block.delete());e.leave();drain(e);assertNull(e.draft);
    }
    @Test public void finishedPartSurvivesCleanup()throws Exception{
        android.content.Context c=RuntimeEnvironment.getApplication();
        File f=ExportRecovery.begin(c);
        java.nio.file.Files.write(f.toPath(),new byte[]{1,2});
        ExportRecovery.remember(c,f);f.setLastModified(1);
        ExportRecovery.cleanupInterrupted(c);
        assertTrue(Arrays.asList(ExportRecovery.pending(c)).contains(f));
    }
    @Test public void checkOnlyInputsUsedByRender(){
        Draft d=Benchmark.project();d.audio="music";d.music=0;d.pip="video";d.image="still";
        Layer[] layers=new Layer[Layer.COUNT];layers[2]=new Layer(100,100);layers[2].hidden=true;
        Sound s=new Sound("voice",0,0,1000);s.muted=true;d.sounds.add(s);
        Set<String> refs=ExportRecovery.sources(d,layers,6000);
        assertFalse(refs.contains("voice"));assertFalse(refs.contains("video"));assertFalse(refs.contains("music"));assertTrue(refs.contains("still"));
        layers[2].hidden=false;assertTrue(ExportRecovery.sources(d,layers,6000).contains("video"));
    }
}
