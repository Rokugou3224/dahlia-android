package dev.dahlia.editor;
import android.graphics.Insets;
import android.view.WindowInsets;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class BorderTest {
    static WindowInsets window(int left,int right,Insets visible){
        return new WindowInsets.Builder()
            .setInsetsIgnoringVisibility(WindowInsets.Type.statusBars(),Insets.of(0,43,0,0))
            .setInsetsIgnoringVisibility(WindowInsets.Type.displayCutout(),Insets.of(left,0,right,0))
            .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(),Insets.of(0,0,69,0))
            .setInsets(WindowInsets.Type.navigationBars(),visible)
            .setVisible(WindowInsets.Type.navigationBars(),!visible.equals(Insets.NONE)).build();
    }
    @Test public void landscapeBothWays(){
        assertEquals(Insets.of(45,43,0,0),Editor.contentInsets(window(45,0,Insets.NONE),true));
        assertEquals(Insets.of(0,43,45,0),Editor.contentInsets(window(0,45,Insets.NONE),true));
        assertEquals(Insets.of(0,43,0,0),Editor.contentInsets(window(0,0,Insets.NONE),true));
    }
    @Test public void visibleBarsAndHome(){
        assertEquals(Insets.of(45,43,69,0),Editor.contentInsets(window(45,0,Insets.of(0,0,69,0)),true));
        assertEquals(Insets.of(0,43,0,66),Editor.contentInsets(window(0,0,Insets.of(0,0,0,66)),true));
        assertEquals(Insets.of(45,43,69,0),Editor.contentInsets(window(45,0,Insets.NONE),false));
    }
}
