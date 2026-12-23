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
public class LayersTest {
    @Test public void rowsSurviveDeletion()throws Exception{
        Draft d=Demos.create(3,"file:///a","","");
        d.rows=6;
        LayerPanel.delete(d,1);
        d=Draft.read(d.id,d.encode());Rows.migrate(d);
        assertEquals(6,d.rows);assertEquals(3,d.layers[Layer.SECOND].getInt("row"));
        assertEquals(4,Rows.reorder(3,5,2));assertEquals(2,Rows.reorder(5,5,2));
        assertEquals(1,Rows.reorder(1,5,2));
    }
    @Test public void copyAndGaps()throws Exception{
        Draft d=Demos.create(0,"file:///a","","");
        LayerPanel.duplicate(d,Collections.singleton(1));
        JSONObject a=d.layers[1],b=d.layers[5];
        assertNotEquals(a.getString("uid"),b.getString("uid"));
        b.put("row",1);
        assertThrows(IllegalArgumentException.class,()->LayerPanel.check(d));
        LayerPanel.shift(b,5000);LayerPanel.check(d);LayerPanel.compact(d);
        assertEquals(0,a.getInt("start"));assertEquals(4000,b.getInt("start"));
    }
    @Test public void cues()throws Exception{
        JSONArray a=Captions.parse("\ufeff1\r\n00:00:01,000 --> 00:00:02,100\r\nhello\r\nworld\r\n\r\n2\n00:00:03.200 --> 00:00:04,300\nbye",5000);
        assertEquals(2,a.length());assertEquals(-1,Captions.find(a,2100));assertEquals(1,Captions.find(a,3200));
        JSONArray b=Captions.parse("[00:01.25][00:04.50]same\n[00:05.700]next",6000);
        assertEquals(3,b.length());assertEquals(1250,b.getJSONArray(0).getInt(0));
        Draft d=Benchmark.project();Captions.add(d,b);
        d=Draft.read(d.id,d.encode());assertEquals(1250,d.layers[1].getInt("start"));
        assertEquals(0,d.layers[1].getJSONArray("cues").getJSONArray(0).getInt(0));
    }
    @Test public void mixedOrder()throws Exception{
        Draft d=Demos.create(3,"content://sample/a","","");
        Layer[] ls=new Layer[Layer.COUNT];
        for(int i:new int[]{1,2,Layer.SECOND}){ls[i]=new Layer(640,360);ls[i].restore(d.layers[i]);}
        assertEquals(Arrays.asList(2,1,Layer.SECOND),Rows.order(ls));
        assertEquals(4,Render.project(d,ls,null,100,50).sequences.size());
        ls[1].row=4;
        assertEquals(3,Render.project(d,ls,null,100,50).sequences.size());
    }
    @Test public void offlineTemplates()throws Exception{
        for(int i=0;i<Demos.names.length;i++){
            Draft d=Demos.create(i,"file:///demo","file:///beat","file:///key");
            Draft copy=Draft.read(d.id,d.encode());Dah.validate(copy);LayerPanel.check(copy);
            assertEquals(d.span(null),copy.span(null));assertEquals(d.name,copy.name);
            if(i==2)assertEquals(165,d.mix.bpm,0);
        }
    }
    @Test public void mirrorRoundTrip()throws Exception{
        Look l=Look.DEFAULT.mirrored(3).zoom(2).withKeys(Keys.preset(7));
        assertEquals(3,Look.read(l.data()).mirror);
        assertEquals(0,Look.DEFAULT.mirror);
        Wave w=new Wave();w.samples=100;w.energy=.01;w.peak=1;
        assertEquals(89,w.level());
    }
    @Test public void sharedLaneAndUndo()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=Demos.create(0,Benchmark.SAMPLE,"","");
            d.rows=4;e.open(d);e.strip.rows();assertEquals(6,e.strip.count);
            new LayerPanel(e).reorder(1,4);
            assertEquals(4,e.stage.layers[1].row);
            e.step(false);assertEquals(1,e.stage.layers[1].row);
        }finally{e.home();}
    }
    @Test public void portableManualRows()throws Exception{
        android.content.Context app=RuntimeEnvironment.getApplication();
        java.io.File file=java.io.File.createTempFile("sample",".mp4",app.getCacheDir());
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(file)){out.write(123);}
        Draft d=Demos.create(3,android.net.Uri.fromFile(file).toString(),"","");
        d.rows=8;d.beatView=2;
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        Dah.write(app,d,true,bytes);
        Draft copy=Dah.read(app,new java.io.ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(8,copy.rows);assertEquals(2,copy.beatView);
        assertEquals(d.layers[1].getString("uid"),copy.layers[1].getString("uid"));
        assertThrows(java.io.IOException.class,()->Dah.write(app,d,true,bytes,true));
    }
    @Test public void groupedMovesAreAtomic()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=Benchmark.project();d.rows=5;e.open(d);
            Filmstrip f=e.strip;Layer a=Layer.title("a"),b=Layer.title("b"),c=Layer.title("c");
            f.layers[1]=a;f.layers[5]=b;f.layers[7]=c;a.group=b.group="one";
            a.row=1;b.row=2;c.row=4;
            a.place(1000,0);b.place(1500,0);c.place(500,0);
            f.moving=a;f.targetRow=3;f.prevStart=500;
            assertFalse(f.commitMove());assertEquals(1500,b.start);assertEquals(2,b.row);
            f.targetRow=2;assertTrue(f.commitMove());assertEquals(2000,b.start);assertEquals(3,b.row);
        }finally{e.home();}
    }
    @Test public void normalizationRespectsPeak()throws Exception{
        Wave w=new Wave();w.samples=100;w.energy=.01;w.peak=.25;
        assertEquals(356,w.level());
        MusicMix mix=new MusicMix();mix.boost=w.level();MusicMix copy=new MusicMix();copy.read(mix.data());
        assertTrue(copy.eq());assertEquals(356,copy.boost);
    }
    @Test public void migratedVisualsKeepStacking()throws Exception{
        Draft d=Benchmark.project();
        for(int i:new int[]{0,1,2,3,4,Layer.SECOND})d.layers[i]=new Layer(1,1).data();
        Rows.migrate(d);
        int last=0;
        for(int i:new int[]{2,Layer.SECOND,0,1,3,4}){
            int row=d.layers[i].getInt("row");assertTrue(row>last);last=row;
        }
        Rows.migrate(d);assertEquals(6,d.rows);
    }
}
