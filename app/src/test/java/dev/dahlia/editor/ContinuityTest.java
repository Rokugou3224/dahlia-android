package dev.dahlia.editor;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class ContinuityTest {
    @Test public void splitInsideCurveSurvivesSharingAndReverse()throws Exception{
        Keys original=Keys.preset(7);
        Keys part=original.slice(Keys.END/5,Keys.END*4/5);
        assertEquals(3,part.points.size());
        Keys copy=KeyPanel.parse(KeyPanel.encode(part));
        Keys reverse=copy.reversed();
        Keys cropped=copy.slice(Keys.END/4,Keys.END*3/4);
        for(long t=0;t<=Keys.END;t+=Keys.END/100){
            float expected=original.get(Keys.END/5+t*3/5).scale;
            assertEquals(expected,copy.get(t).scale,.0001);
            assertEquals(expected,reverse.get(Keys.END-t).scale,.0001);
            assertEquals(copy.get(Keys.END/4+t/2).scale,cropped.get(t).scale,.0001);
        }
        assertEquals(3,KeyPanel.parse(KeyPanel.encode(part,true)).points.size());
    }
}
