package dev.dahlia.editor;

import android.view.MotionEvent;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={29,35},manifest=Config.NONE)
public class PlayheadTest {
    static void touch(Filmstrip f,int action,int t,float x){
        MotionEvent ev=MotionEvent.obtain(0,t,action,x,f.ruler/2,0);
        try{f.onTouchEvent(ev);}finally{ev.recycle();}
    }
    @Test public void firstFramesAndZoom(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=Benchmark.project();d.fps=60;e.open(d);
            Filmstrip f=e.strip;
            f.unit=.009f*f.dp;
            d.mix.beats.add(0);d.markers.add(1000);
            for(int p:new int[]{1,17,33,100,250,499,5999})assertEquals(p,f.snapPlayhead(p));
            assertEquals(1000,f.snapPlayhead(995));assertEquals(980,f.snapPlayhead(980));
            assertEquals(1000,f.snap(980));
            e.seek(250);assertTrue(e.clock.getText().toString().startsWith("00:00.25"));
            assertEquals(250,e.stage.position);
        }finally{e.home();}
    }
    @Test public void shortRulerDragAndBounce(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            e.open(Benchmark.project());Filmstrip f=e.strip;
            f.measure(View.MeasureSpec.makeMeasureSpec(900,1073741824),View.MeasureSpec.makeMeasureSpec(500,1073741824));
            f.layout(0,0,900,500);f.rows();
            touch(f,0,0,450);touch(f,2,15,450-250*f.unit);touch(f,1,25,450-250*f.unit);
            assertEquals(250,f.getProgress());assertEquals(250,e.draft.cursor);
            touch(f,0,0,450);touch(f,2,100,450+800*f.unit);
            assertEquals(0,f.getProgress());
            touch(f,2,200,450+767*f.unit);touch(f,1,300,450+767*f.unit);
            assertEquals(33,f.getProgress());assertEquals(33,e.stage.position);
            assertFalse(e.scrubQueue.active);
        }finally{e.home();}
    }
}
