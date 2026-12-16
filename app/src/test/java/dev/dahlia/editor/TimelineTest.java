package dev.dahlia.editor;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TimelineTest {
    @Test public void boundariesAndTrims(){
        Timeline t=new Timeline(Arrays.asList(new Timeline.Clip("a",200,800),new Timeline.Clip("b",70,130)));
        assertEquals(0,t.index(-1));
        assertEquals(799,t.sourceTime(599));
        assertEquals(70,t.sourceTime(600));
        assertEquals(129,t.sourceTime(660));
        assertThrows(IllegalArgumentException.class,()->t.split(600));
        assertThrows(IllegalArgumentException.class,()->t.split(660));
        assertEquals(210,t.trim(10,true).sourceTime(0));
        assertEquals(620,t.trim(620,false).total);
        assertEquals(70,t.trim(500,false).sourceTime(500));
        assertThrows(IllegalArgumentException.class,()->t.delete(1).delete(0));
    }
    @Test public void historyBranchesAndLimit(){
        Timeline t=new Timeline(Collections.singletonList(new Timeline.Clip("a",0,80)));
        Timeline.History h=new Timeline.History(t);
        for(int i=1;i<64;i++)h.change(h.current.split(i));
        assertEquals(50,h.undo.size());
        h.step(false);h.step(false);
        assertEquals(62,h.current.clips.size());
        h.step(true);assertEquals(63,h.current.clips.size());
        h.change(h.current.delete(0));
        assertTrue(h.redo.isEmpty());
        assertEquals(79,h.current.total);
    }
    @Test public void randomizedCutsPreserveSources(){
        Random random=new Random(300);
        for(int test=0;test<100;test++){
            Timeline t=new Timeline(Collections.singletonList(new Timeline.Clip("a",90,190)));
            for(int cut=0;cut<10;cut++){
                int at=1+random.nextInt(99);
                if(Arrays.binarySearch(t.offsets,at)<0)t=t.split(at);
            }
            for(int ms=0;ms<100;ms++)assertEquals(90+ms,t.sourceTime(ms));
            Timeline joined=t.append(Collections.singletonList(new Timeline.Clip("b",300,500)));
            Timeline reordered=joined.move(joined.clips.size()-1,0);
            assertEquals(300,reordered.total);
            assertEquals(300,reordered.sourceTime(0));
            assertEquals(90,reordered.sourceTime(200));
            assertEquals(500,reordered.duplicate(0).total);
            assertEquals(100,reordered.delete(0).total);
        }
    }
}
