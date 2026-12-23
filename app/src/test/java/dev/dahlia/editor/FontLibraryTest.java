package dev.dahlia.editor;

import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={29,33,34,35},manifest=Config.NONE)
public class FontLibraryTest {
    String install(Editor e,String path,String name)throws Exception{
        try(InputStream in=new FileInputStream(path)){return e.fonts.install(in,name);}
    }
    String nunito(Editor e)throws Exception{
        String path=new File("src/main/res/font/nunito.ttf").isFile()?"src/main/res/font/nunito.ttf":
            new File("app/src/main/res/font/nunito.ttf").isFile()?"app/src/main/res/font/nunito.ttf":"../../Dahlia/app/src/main/res/font/nunito.ttf";
        return install(e,path,"Regular.TTF");
    }
    @Test public void importEditRestore()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        String id=nunito(e);assertEquals(id,nunito(e));
        assertEquals(1,e.fonts.entries().size());
        assertNotNull(new FontLibrary(e).get(id));
        Draft d=Benchmark.project();d.title="Dahlia";e.open(d);
        e.enterText();e.studio.typography.choose(id);
        assertEquals(id,e.stage.preview.custom);
        e.studio.finishText(false);assertEquals("",e.stage.layers[1].custom);
        e.enterText();e.studio.typography.choose(id);e.studio.finishText(true);
        e.leave();RecoveryTest.drain(e);
        assertTrue(e.fonts.remove(id));assertTrue(e.fonts.entries().isEmpty());
        assertNotNull(new FontLibrary(e).get(id));
        e.open(Draft.read(d.id,e.drafts().getString(d.id,"")));
        assertEquals(id,e.stage.layers[1].custom);
        e.leave();RecoveryTest.drain(e);
    }
    @Test public void unusedFontRemoval()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        String id=nunito(e);
        assertTrue(e.fonts.remove(id));assertNull(e.fonts.get(id));
        assertNull(e.fonts.get("../sample"));assertFalse(e.fonts.remove("../sample"));
    }
    @Test public void rejectInvalidFont()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        for(String name:new String[]{"broken.ttf","broken.otf","bad.txt"}){
            try{e.fonts.install(new ByteArrayInputStream(new byte[32]),name);fail();}
            catch(IOException expected){}
        }
        assertTrue(e.fonts.entries().isEmpty());
    }
    @Test public void settingsNavigation(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        PreferencesPage p=new PreferencesPage(e);p.main();p.community();p.back.run();
        e.fonts.manage(p);p.back.run();p.back.run();assertFalse(p.d.isShowing());
    }
    @Test public void allBuiltIns()throws Exception{
        for(int i=0;i<Layer.FONTS.length;i++){
            Layer l=Layer.title("Sample");l.font=i;
            assertEquals(i,Layer.styled("Test",l.data()).font);
            assertNotNull(Layer.face(i,true));
        }
    }
}
