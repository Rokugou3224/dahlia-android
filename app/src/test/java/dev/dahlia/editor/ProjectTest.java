package dev.dahlia.editor;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import android.net.Uri;
import android.view.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={33,34,35},manifest=Config.NONE)
public class ProjectTest {
    Draft make(){
        Draft d=new Draft();
        d.timeline=new Timeline(Arrays.asList(new Timeline.Clip("content://test/a",500,1600),
            new Timeline.Clip("content://test/b",0,3300)));
        d.width=1080;d.height=1920;
        d.title="Dahlia";
        d.cursor=36;
        return d;
    }
    @Test public void saveAndCompose() throws Exception {
        Draft d=make();
        d.pip="content://test/pip";
        Layer l=new Layer(1080,720);
        l.start=10;l.end=600;
        d.layers[2]=l.data();
        Draft saved=Draft.read(d.id,d.encode());
        assertEquals(4400,saved.timeline.total);
        assertEquals(500,saved.timeline.clips.get(0).from);
        assertEquals(36,saved.cursor);
        Layer loaded=new Layer(1080,720);
        loaded.restore(saved.layers[2]);
        assertTrue(loaded.visible(10));assertFalse(loaded.visible(600));
        androidx.media3.transformer.Composition c=Render.project(saved,new Layer[]{null,Layer.title("Text"),loaded},Uri.parse("content://test/music"),90,60,1500);
        assertFalse(c.sequences.get(0).isLooping);
        assertEquals(3,c.sequences.get(0).editedMediaItems.size());
        assertEquals(3,c.sequences.size());
        assertEquals(2,c.sequences.get(1).editedMediaItems.size());
        assertEquals(0f,c.videoCompositorSettings.getOverlaySettings(0,700000).getAlphaScale(),0f);
        assertEquals(1f,c.videoCompositorSettings.getOverlaySettings(0,400000).getAlphaScale(),0f);
    }
    @Test public void stereoMix() throws Exception {
        Draft d=make();
        androidx.media3.transformer.Composition c=Render.project(d,new Layer[3],Uri.parse("content://test/music"),90,55);
        for(int channels:new int[]{1,2}){
            androidx.media3.common.audio.AudioProcessor.AudioFormat f=
                new androidx.media3.common.audio.AudioProcessor.AudioFormat(48000,channels,androidx.media3.common.C.ENCODING_PCM_16BIT);
            for(androidx.media3.common.audio.AudioProcessor processor:c.sequences.get(channels-1).editedMediaItems.get(0).effects.audioProcessors){
                androidx.media3.common.audio.AudioProcessor.AudioFormat changed=processor.configure(f);
                if(processor.isActive())f=changed;
                processor.flush();
            }
            assertEquals(2,f.channelCount);
        }
    }
    @Test public void photoTitle() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=make();
            d.timeline=d.timeline.append(Collections.singletonList(new Timeline.Clip("content://test/photo",0,3000,"image/jpeg"))).split(5400);
            e.open(d);
            e.seek(5500);
            assertTrue(e.draft.timeline.clips.get(3).photo());
            assertEquals(View.VISIBLE,e.stage.still.getVisibility());
            e.enterText();e.studio.input.setText("Changed");
            assertNotNull(e.stage.preview);
            e.studio.finishText(false);assertEquals("Dahlia",e.title);
            e.enterText();e.studio.input.setText("New");e.studio.finishText(true);
            Draft saved=Draft.read(d.id,e.drafts().getString(d.id,""));
            assertEquals("New",saved.title);
            assertEquals(2000000L,Render.project(saved,e.stage.layers,null,100,100).sequences.get(0).editedMediaItems.get(3).durationUs);
        }finally{e.home();}
    }
    @Test public void workstation() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=make();
            e.open(d);
            int width=e.dp(360),height=e.dp(780);
            e.root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
            e.root.layout(0,0,width,height);
            e.seek(900);
            Filmstrip tracks=e.strip;
            float center=tracks.getWidth()/2f;
            assertEquals(900,tracks.timeAt(center));
            assertEquals(1100,tracks.timeAt(tracks.x(1100)),1);
            float y=e.dp(45);
            for(int i=0;i<3;i++){
                MotionEvent ev=MotionEvent.obtain(1,i*50+1,new int[]{0,2,1}[i],center-(i==0?0:e.dp(64)),y,0);
                tracks.onTouchEvent(ev);ev.recycle();
            }
            assertEquals(1900,tracks.getProgress(),1);
            e.toggleMarker();
            int marker=tracks.getProgress();
            assertTrue(d.markers.contains(marker));
            e.setSticker("Star");
            e.stage.layers[3].start=300;
            e.stage.layers[3].end=3000;
            tracks.rows();
            int stickerRow=0;
            while(stickerRow<tracks.count && tracks.lanes[stickerRow]!=3)stickerRow++;
            assertTrue(stickerRow<tracks.count);
            float rowY=tracks.ruler+tracks.mainH+(stickerRow-.5f)*tracks.rowH;
            float right=tracks.x(3000);
            tracks.onTouchEvent(MotionEvent.obtain(100,100,MotionEvent.ACTION_DOWN,right,rowY,0));
            tracks.beginLayerDrag();
            tracks.onTouchEvent(MotionEvent.obtain(100,900,MotionEvent.ACTION_MOVE,right-e.dp(32),rowY,0));
            tracks.onTouchEvent(MotionEvent.obtain(100,910,MotionEvent.ACTION_UP,right-e.dp(32),rowY,0));
            assertEquals(2500,e.stage.layers[3].end,1);
            assertEquals(marker,tracks.getProgress());
            e.draft.resolution=720;
            e.persist();
            Draft saved=Draft.read(d.id,e.drafts().getString(d.id,""));
            assertEquals("Star",saved.sticker);
            assertEquals(300,saved.layers[3].getInt("start"));
            assertTrue(saved.markers.contains(marker));
            assertEquals(720,saved.resolution);
            assertEquals(2,Render.project(saved,e.stage.layers,null,100,100).effects.videoEffects.size());
            e.studio.toggleFull();
            assertEquals(View.GONE,tracks.getVisibility());
            e.onBackPressed();
            assertEquals(View.VISIBLE,tracks.getVisibility());
            e.toggleMarker();
            assertTrue(d.markers.isEmpty());
        }finally{e.home();}
    }
    @Test public void layoutAndEdit() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try {
            e.open(make());
            for(int[] size:new int[][]{{360,780},{780,360},{320,540}}){
                int w=e.dp(size[0]),h=e.dp(size[1]);
                e.root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                e.root.layout(0,0,w,h);
                assertTrue(e.stage.getHeight()>0);
                assertTrue(e.strip.getWidth()>0);
                assertTrue(e.stage.canvas.getWidth()<=e.stage.getWidth());
                assertTrue(e.stage.canvas.getHeight()<=e.stage.getHeight());
                assertTrue(e.studio.transport.getBottom()<=e.strip.getTop());
                assertTrue(e.strip.getBottom()<=e.studio.toolbar.getTop());
                assertTrue(e.stage.getRight()<=e.strip.getLeft() || e.stage.getBottom()<=e.studio.transport.getTop());
                assertTrue(e.clock.getRight()<=e.play.getLeft());
            }
            e.seek(600);e.edit("Split");
            assertEquals(3,e.draft.timeline.clips.size());
            e.edit("Duplicate");assertEquals(4900,e.duration);
            e.edit("Later");e.edit("Earlier");e.edit("Delete");
            assertEquals(4400,e.duration);
            e.step(false);assertEquals(4900,e.duration);
            e.step(true);assertEquals(4400,e.duration);
            String id=e.draft.id;
            e.leave();RecoveryTest.drain(e);
            e.open(Draft.read(id,e.drafts().getString(id,"")));
            assertEquals(3,e.draft.timeline.clips.size());
            assertEquals("Dahlia",e.title);
        } finally {e.home();}
    }
}
