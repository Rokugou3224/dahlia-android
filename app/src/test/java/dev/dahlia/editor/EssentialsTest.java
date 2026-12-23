package dev.dahlia.editor;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import androidx.media3.transformer.Composition;
import android.app.Dialog;
import android.view.View;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={33,34,35},manifest=Config.NONE)
public class EssentialsTest {
    @Test public void originalRestoresAfterExtractionAndSolo() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=old();
            Timeline.Clip c=d.timeline.clips.get(0);
            d.timeline=new Timeline(Collections.singletonList(c.with(1,0,true,false,0,0)));
            Sound s=new Sound(c.uri,0,c.from,c.length);s.extracted=true;d.sounds.add(s);
            d=Draft.read(d.id,d.encode());e.open(d);
            assertEquals(0,e.player.getVolume(),.001f);
            e.removeTrack(d.sounds.get(0));assertEquals(1,e.player.getVolume(),.001f);
            e.solo=s;e.seek(500);assertEquals(0,e.player.getVolume(),.001f);
            e.pause();assertEquals(1,e.player.getVolume(),.001f);
        }finally{e.home();}
    }
    @Test public void audioDriftWrapsAtLoopBoundary(){
        assertEquals(12,AudioSync.difference(5,993,1000));
        assertEquals(-12,AudioSync.difference(993,5,1000));
        assertEquals(1,AudioSync.rate(15,1.025f),.0001);
        assertEquals(1.025f,AudioSync.rate(175,1),.0001);
        assertEquals(.975f,AudioSync.rate(-175,1),.0001);
    }
    @Test public void pcmFadeAcrossBuffers() throws Exception {
        Render.Gain gain=new Render.Gain(1);gain.ms=1000;gain.in=250;gain.out=250;
        gain.configure(new androidx.media3.common.audio.AudioProcessor.AudioFormat(8000,2,androidx.media3.common.C.ENCODING_PCM_16BIT));
        gain.flush();
        for(int i=0;i<8;i++){
            java.nio.ByteBuffer input=java.nio.ByteBuffer.allocateDirect(4000).order(java.nio.ByteOrder.nativeOrder());
            while(input.hasRemaining())input.putShort((short)20000);
            input.flip();gain.queueInput(input);
            java.nio.ByteBuffer out=gain.getOutput();
            int expected=new int[]{0,10000,20000,20000,20000,20000,20000,10000}[i];
            assertEquals(expected,out.getShort());assertEquals(expected,out.getShort());
            if(i==7)assertTrue(out.getShort(3998)<100);
            out.position(out.limit());
        }
    }
    @Test public void heldTitleMovesAndUndoes() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=old();d.title="Move me";e.open(d);e.seek(2000);
            Filmstrip f=e.strip;
            f.measure(View.MeasureSpec.makeMeasureSpec(e.dp(400),View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(e.dp(300),View.MeasureSpec.EXACTLY));
            f.layout(0,0,e.dp(400),e.dp(300));f.rows();
            float y=f.ruler+f.mainH+1.5f*f.rowH;
            f.onTouchEvent(android.view.MotionEvent.obtain(0,0,0,f.x(2000),y,0));f.beginLayerDrag();
            for(int a:new int[]{2,1})f.onTouchEvent(android.view.MotionEvent.obtain(0,700,a,f.x(3000),y,0));
            assertEquals(1000,e.stage.layers[1].start,1);
            assertEquals(Integer.MAX_VALUE,e.stage.layers[1].end);
            e.step(false);assertEquals(0,e.stage.layers[1].start);
        }finally{e.home();}
    }
    @Test public void fadeLengthAndSourceLimit() throws Exception {
        Sound s=new Sound("content://samples/a",1000,0,800);
        s.in=600;s.out=400;s.fitFades();
        assertEquals(480,s.in);assertEquals(320,s.out);
        assertEquals(500,s.available(1500));
        assertEquals(0,s.available(900));
        Sound copy=new Sound(s.json());
        assertEquals(480,copy.in);assertEquals(320,copy.out);
        assertEquals(.5f,Sound.level(240,800,copy.in,copy.out),.001);
        assertEquals(.5f,Sound.level(640,800,copy.in,copy.out),.001);
    }
    @Test public void fadeSliderTouchAndAdjust() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            int[] result={0};
            FadeControl f=new FadeControl(e,e.column(),true,2000,0,v->result[0]=v);
            int w=e.dp(150),h=e.dp(64);
            f.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            f.layout(0,0,w,h);
            for(int a:new int[]{0,2,1})f.onTouchEvent(android.view.MotionEvent.obtain(0,10,a,w/2f,h/2f,0));
            assertEquals(1000,result[0]);
            f.setProgress(0);assertEquals(0,result[0]);
            f.setProgress(999);assertEquals(2000,result[0]);
        }finally{e.home();}
    }
    @Test public void previewGesturesWithoutExpansion() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            e.prefs().edit().putBoolean("gestures",true).commit();
            e.open(old());e.seek(2000);
            int w=e.dp(300),h=e.dp(200);
            e.stage.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            e.stage.layout(0,0,w,h);
            for(int i=0;i<3;i++)for(int a:new int[]{0,1})
                e.stage.dispatchTouchEvent(android.view.MotionEvent.obtain(i*100,i*100+a*25,a,w/2f,h/2f,0));
            assertEquals(2,e.draft.timeline.clips.size());
        }finally{e.home();}
    }
    @Test public void dragAudioLaneAndCancel() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=old();
            Sound sound=new Sound("content://samples/audio",500,0,1500);sound.sourceMs=4000;
            d.sounds.add(sound);e.open(d);e.seek(1500);
            Filmstrip f=e.strip;
            f.measure(View.MeasureSpec.makeMeasureSpec(e.dp(400),View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(e.dp(300),View.MeasureSpec.EXACTLY));
            f.layout(0,0,e.dp(400),e.dp(300));f.rows();
            float y=f.ruler+f.mainH+1.5f*f.rowH;
            for(int action:new int[]{0,2,1})
                f.onTouchEvent(android.view.MotionEvent.obtain(0,action==0?0:100,action,f.x(action==0?2000:3000),y,0));
            assertEquals(2500,sound.ms,1);assertEquals(500,sound.at);
            for(int action:new int[]{0,2,3})
                f.onTouchEvent(android.view.MotionEvent.obtain(200,action==0?200:300,action,f.x(action==0?1700:2200),y,0));
            assertEquals(500,sound.at);assertEquals(2500,sound.ms,1);
        }finally{e.home();}
    }
    @Test public void audioDragRetainsSourceAndBounds() throws Exception {
        Sound s=new Sound("content://audio",500,250,2000);
        s.sourceMs=7000;s.filter=5;
        s.drag(500,250,2000,-1,0,6000);
        assertEquals(250,s.at);assertEquals(0,s.offset);assertEquals(2250,s.ms);
        s.drag(250,0,2250,1,9000,6000);
        assertEquals(5750,s.ms);
        s.drag(250,0,5750,1,1900,6000);
        s.drag(250,0,1650,0,5800,6000);
        assertEquals(4350,s.at);assertEquals(1650,s.ms);
        s=new Sound(s.json());
        assertEquals(5,s.filter);assertEquals(7000,s.sourceMs);
        s.drag(4350,0,1650,1,12000,15000);assertEquals(7000,s.ms);
    }
    @Test public void filterPcmAndFlush() throws Exception {
        for(int i=1;i<Tone.names.length;i++){
            Tone tone=new Tone(i);
            tone.configure(new androidx.media3.common.audio.AudioProcessor.AudioFormat(8000,2,androidx.media3.common.C.ENCODING_PCM_16BIT));
            for(int pass=0;pass<2;pass++){
                tone.flush();
                java.nio.ByteBuffer b=java.nio.ByteBuffer.allocateDirect(8004).order(java.nio.ByteOrder.nativeOrder());
                b.putShort(0,(short)20000);
                tone.queueInput(b);
                java.nio.ByteBuffer out=tone.getOutput();
                assertEquals(8004,out.remaining());assertNotEquals(20000,out.getShort(0));
                for(int k=2;k<8004;k+=4)assertEquals(0,out.getShort(k));
                if(i==5)assertTrue(out.getShort(8000)>0);
            }
        }
    }
    @Test public void filtersSurviveProjectAndExport() throws Exception {
        Draft d=old();d.originalFilter=2;d.musicFilter=3;
        Sound s=new Sound("content://samples/audio",0,0,2000);s.filter=4;d.sounds.add(s);
        d=Draft.read(d.id,d.encode());
        Composition c=Render.project(d,new Layer[8],android.net.Uri.parse("content://samples/music"),90,60);
        int mode=2;
        for(androidx.media3.transformer.EditedMediaItemSequence seq:c.sequences){
            List<androidx.media3.common.audio.AudioProcessor> chain=seq.editedMediaItems.get(0).effects.audioProcessors;
            assertEquals(mode++,((Tone)chain.get(chain.size()-1)).mode);
        }
        assertEquals(5,mode);
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{e.open(d);e.filterMenu(0);e.soundPanel(0);e.audioPanel();e.settings();}
        finally{e.home();}
    }
    @Test public void frameGridDoesNotDrift(){
        for(int fps:new int[]{24,30,60}){
            int ms=0;
            for(int f=1;f<=fps*60;f++){
                ms=QuickEdits.step(ms,fps,1,70000);
                assertEquals(f,QuickEdits.frame(ms,fps));
            }
            assertEquals(60000,ms);
            assertEquals(0,QuickEdits.step(0,fps,-1,5));
            assertEquals(4,QuickEdits.step(4,fps,1,5));
        }
    }
    @Test public void multiClipActions(){
        Timeline.Clip a=new Timeline.Clip("a",0,2000).with(.5f,90,true,true,500,0);
        Timeline.Clip b=new Timeline.Clip("b",0,1000);
        Timeline.Clip c=new Timeline.Clip("a",2000,5000);
        Timeline t=new Timeline(Arrays.asList(a,b,c));
        BitSet bits=new BitSet();bits.set(0);bits.set(2);
        boolean[] flags={true,false,true,true};
        assertEquals(Arrays.asList(a,c,b),QuickEdits.apply(t,bits,"To start",0,flags).clips);
        assertEquals(Arrays.asList(b,a,c),QuickEdits.apply(t,bits,"To end",0,flags).clips);
        assertEquals(Arrays.asList(a,b,c,a,c),QuickEdits.apply(t,bits,"Duplicate",0,flags).clips);
        assertEquals(Arrays.asList(b),QuickEdits.apply(t,bits,"Delete",0,flags).clips);
        Timeline.Clip applied=QuickEdits.apply(t,bits,"Apply",0,flags).clips.get(2);
        assertEquals(90,applied.rotation);assertFalse(applied.fill);assertTrue(applied.mute);
        assertEquals(500,applied.fadeIn);assertEquals(3000,applied.length);
        bits.set(1);
        assertThrows(IllegalArgumentException.class,()->QuickEdits.apply(t,bits,"Delete",0,flags));
        Timeline fixed=QuickEdits.repair(t,"a",new Timeline.Clip("new",0,5000));
        assertEquals("new",fixed.clips.get(2).uri);assertEquals(t.total,fixed.total);
        assertEquals("new",fixed.clips.get(0).uri);assertSame(b,fixed.clips.get(1));
        assertThrows(IllegalArgumentException.class,()->QuickEdits.repair(t,"a",b));
    }
    @Test public void hiddenAndMutedSurviveReopen() throws Exception {
        Layer l=Layer.title("Notes");l.hidden=l.locked=true;
        Layer copy=Layer.styled("Notes",l.data());
        assertFalse(copy.visible(500));assertTrue(copy.locked);
        Draft d=old();Sound s=new Sound("content://samples/audio",0,0,800);
        s.muted=true;d.sounds.add(s);
        d=Draft.read(d.id,d.encode());
        assertTrue(d.sounds.get(0).muted);
        Layer[] layers=new Layer[8];layers[1]=copy;
        Composition result=Render.project(d,layers,null,90,60);
        assertEquals(1,result.sequences.size());assertTrue(result.effects.videoEffects.isEmpty());
    }
    @Test public void videoSizeArrivesAfterPortraitCanvasLayout(){
        Stage stage=new Stage(org.robolectric.RuntimeEnvironment.getApplication());
        stage.setAspect(9f/16);
        int w=View.MeasureSpec.makeMeasureSpec(592,View.MeasureSpec.EXACTLY);
        int h=View.MeasureSpec.makeMeasureSpec(568,View.MeasureSpec.EXACTLY);
        stage.measure(w,h);stage.layout(0,0,592,568);
        stage.videoAspect=9f/16;stage.requestLayout();
        stage.measure(w,h);stage.layout(0,0,592,568);
        assertEquals(320,stage.texture.getWidth());
        assertEquals(568,stage.texture.getHeight());
        stage.videoAspect=16f/9;stage.requestLayout();
        stage.measure(w,h);stage.layout(0,0,592,568);
        assertEquals(180,stage.texture.getHeight());
    }
    @Test public void glideAndCaptionStyle() throws Exception {
        assertEquals(0,Filmstrip.glideMs(300));
        assertEquals(240,Filmstrip.glideMs(-1000));
        assertEquals(440,Filmstrip.glideMs(4200));
        Layer l=Layer.title("Dahlia");l.italic=true;l.backplate=true;l.font=4;
        Layer restored=Layer.styled("Dahlia",l.data());
        assertTrue(restored.italic && restored.backplate);assertEquals(4,restored.font);
    }
    Draft old() throws Exception {
        return Draft.read("legacy","{\"name\":\"Legacy\",\"updated\":2,\"cursor\":200,\"width\":1920,\"height\":1080,\"music\":55,\"original\":100,\"clips\":[[\"content://samples/main\",1000,5000,\"\"]]}");
    }
    @Test public void oldDraftSpeedCutAndRender() throws Exception {
        Draft d=old();
        Timeline.Clip c=d.timeline.clips.get(0);
        assertEquals(1,c.speed,0);
        c=c.with(.5f,90,true,true,500,500);
        d.timeline=new Timeline(Collections.singletonList(c)).split(3000);
        assertEquals(8000,d.timeline.total);
        assertEquals(2500,d.timeline.sourceTime(3000));
        assertEquals(0,d.timeline.clips.get(0).fadeOut);
        assertEquals(0,d.timeline.clips.get(1).fadeIn);
        d.fps=24;d.bitrate=6;
        d=Draft.read(d.id,d.encode());
        assertTrue(d.timeline.clips.get(1).mute);
        assertEquals(90,d.timeline.clips.get(1).rotation);
        Composition result=Render.project(d,new Layer[8],null,100,50);
        assertEquals(2,result.effects.videoEffects.size());
        assertEquals(3,result.sequences.get(0).editedMediaItems.get(0).effects.videoEffects.size());
    }
    @Test public void estimateFollowsResolutionAndManualBitrate() throws Exception {
        Draft d=old();
        double original=Editor.estimatedMegabytes(d);
        d.resolution=480;
        assertTrue(Editor.estimatedMegabytes(d)<original);
        d.bitrate=10;
        assertEquals(5.08,Editor.estimatedMegabytes(d),.001);
        d.resolution=0;
        assertEquals(5.08,Editor.estimatedMegabytes(d),.001);
    }
    @Test public void audioMix() throws Exception {
        Draft d=old();
        Sound s=new Sound("content://samples/audio",500,1000,2500);
        s.in=500;s.out=1000;d.sounds.add(s);
        d.sounds.add(new Sound("content://samples/b",0,100,6000));
        d=Draft.read(d.id,d.encode());
        assertEquals(.5f,Sound.level(250,2500,500,1000),.001f);
        assertEquals(.25f,Sound.level(2250,2500,500,1000),.001f);
        Composition result=Render.project(d,new Layer[8],null,90,60);
        assertEquals(3,result.sequences.size());
        assertEquals(2,result.sequences.get(1).editedMediaItems.size());
        androidx.media3.common.MediaItem.ClippingConfiguration range=result.sequences.get(2).editedMediaItems.get(0).mediaItem.clippingConfiguration;
        assertEquals(100,range.startPositionMs);
        assertEquals(6100,range.endPositionMs);
        assertEquals(6000,d.span(null));
    }
    @Test public void independentTitlesHistoryAndBackup() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=old();
            e.open(d);
            e.enterText();e.studio.input.setText("First");e.studio.finishText(true);
            e.seek(1200);e.editLayer(5);e.studio.input.setText("Second");e.studio.finishText(true);
            assertEquals("First",e.title);assertEquals(1200,e.stage.layers[5].start);
            e.stage.layers[5].angle=27;e.stage.layers[5].font=2;e.persist();
            e.toggleMarker();
            e.step(false);assertTrue(e.draft.markers.isEmpty());
            assertEquals(27,e.stage.layers[5].angle,0);
            e.step(false);assertEquals(0,e.stage.layers[5].angle,0);
            e.step(false);assertNull(e.stage.layers[5]);
            e.step(true);assertEquals("Second",e.draft.content(5));
            e.drafts().disk.submit(()->{}).get();assertNotNull(e.drafts().backup(d.id));
            e.step(false);e.toggleMarker();assertTrue(e.journal.future.isEmpty());
            e.leave();RecoveryTest.drain(e);e.duplicate(d);assertTrue(e.drafts().getAll().size()>=2);
        }finally{e.home();}
    }
    @Test public void workspaceControls() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            e.open(old());
            e.replace(0,e.draft.timeline.clips.get(0).with(.5f,90,true,true,500,500));
            assertEquals(8000,e.duration);
            e.seek(4000);assertEquals(2000,e.player.getCurrentPosition());
            assertEquals(4000,e.position());assertEquals(0,e.player.getVolume(),.001f);
            e.toggleMarker();assertEquals(4000,e.strip.snap(4020));
            e.studio.clipTools();
            e.root.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(780,View.MeasureSpec.EXACTLY));
            e.root.layout(0,0,360,780);
            Dialog d=e.panel("Test",e.column());d.show();d.dismiss();
            e.settingsForClip(0,e.draft.timeline.clips.get(0));
            e.chooseQuality();e.audioPanel();e.frameMenu();
        }finally{e.home();}
    }

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test public void typographyCancelAndSave() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            e.open(old());e.enterText();
            e.studio.input.setText("First");
            e.studio.finishText(true);
            Layer initial=e.stage.layers[1];
            e.enterText();
            Typography panel=e.studio.typography;
            for(int i=0;i<5;i++)panel.tabs.getChildAt(i).performClick();
            panel.style.font=8;panel.style.tracking=12;
            e.studio.input.setText("A\nB");
            assertTrue(e.stage.preview.ih>initial.ih);
            e.studio.finishText(false);
            assertSame(initial,e.stage.layers[1]);assertEquals(0,initial.font);
            e.enterText();
            Layer l=e.studio.typography.style;
            l.font=8;l.glow=true;l.tracking=15;l.leading=20;l.fadeOut=400;l.edge=123;
            e.studio.input.setText("Line one\nLine two");e.studio.finishText(true);
            Layer restored=Layer.styled(e.title,e.stage.layers[1].data());
            assertEquals("Line one\nLine two",e.title);
            assertEquals(8,restored.font);assertEquals(15,restored.tracking);
            assertTrue(restored.glow);assertEquals(20,restored.leading);
            assertEquals(400,restored.fadeOut);assertEquals(123,restored.edge);
        }finally{e.leave();RecoveryTest.drain(e);}
    }
    @Test public void titleEnvelopeMatchesExport() throws Exception {
        Layer l=Layer.title("Title");l.start=100;l.fadeIn=400;l.fadeOut=600;l.alpha=.8f;
        androidx.media3.effect.BitmapOverlay fx=l.effect(2000);
        fx.configure(new androidx.media3.common.util.Size(720,1280));
        assertEquals(.4f,l.opacity(300,2000),.001);
        assertEquals(.4f,l.opacity(1700,2000),.001);
        for(int ms:new int[]{0,100,300,500,1200,1700,2000})
            assertEquals(l.opacity(ms,2000),fx.getOverlaySettings(ms*1000L).getAlphaScale(),.001);
        l.end=600;
        assertEquals(.8f,l.opacity(300,2000),.001);
        assertEquals(0,l.opacity(600,2000),.001);
    }
    @Test public void fifteenTitlesRoundTripAndExport() throws Exception {
        Draft d=old();
        assertEquals(15,Layer.TEXT_SLOTS.length);
        for(int i:Layer.TEXT_SLOTS){
            d.content(i,"Title "+i);
            Layer l=Layer.title(d.content(i));
            l.start=i*10;d.layers[i]=l.data();
        }
        Draft copy=Draft.read(d.id,d.encode());
        Layer[] layers=new Layer[Layer.COUNT];
        for(int i:Layer.TEXT_SLOTS){
            assertEquals("Title "+i,copy.content(i));
            layers[i]=Layer.styled(copy.content(i),copy.layers[i]);
            assertEquals(i*10,layers[i].start);
        }
        assertEquals(3,Render.project(copy,layers,null,100,50).effects.videoEffects.size());
    }
    @Test public void motionDraft() throws Exception {
        assertEquals(.1f,ClipControls.rate(0),0);
        assertEquals(8f,ClipControls.rate(98),0);
        for(int i=0;i<=140;i++)assertEquals(i,ClipControls.step(ClipControls.rate(i)));
        Draft d=old();
        Timeline.Clip c=d.timeline.clips.get(0).positioned(.15f,-.2f).with(.1f,90,false,false,300,700);
        d.timeline=new Timeline(java.util.Collections.singletonList(c));d.originalFilter=2;
        Draft copy=Draft.read("legacy",d.encode());
        assertEquals(40000,copy.timeline.total);
        Timeline.Clip saved=copy.timeline.clips.get(0);
        assertEquals(.15f,saved.shiftX,.0001);
        assertEquals(-.2f,saved.shiftY,.0001);
        assertEquals(300,saved.fadeIn);assertEquals(700,saved.fadeOut);
        assertEquals(2,copy.originalFilter);
        assertNotNull(Render.project(copy,new Layer[8],null,100,50));
    }
    @Test public void dragMainClip() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            e.open(old());e.seek(2000);
            int w=e.dp(300),h=e.dp(200);
            e.stage.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            e.stage.layout(0,0,w,h);
            for(int a:new int[]{0,2,1})e.stage.dispatchTouchEvent(android.view.MotionEvent.obtain(0,20,a,w*(a==0?.5f:.7f),h/2f,0));
            assertEquals(.2f,e.draft.timeline.clips.get(0).shiftX,.01);
        }finally{e.home();}
    }
    @Test public void pitchFollowsSpeedOnlyWhenEnabled() throws Exception {
        Draft d=old();
        Timeline.Clip normal=d.timeline.clips.get(0).with(2,0,false,false,0,0);
        assertEquals(1f,normal.pitch(),0);
        Timeline.Clip fast=new Timeline.Clip(normal.uri,0,4000,"",2,0,false,false,0,0,0,0,true);
        d.timeline=new Timeline(java.util.Arrays.asList(fast,normal));
        Draft saved=Draft.read("pitch",d.encode());
        Timeline.Clip first=saved.timeline.clips.get(0);
        assertEquals(2f,first.pitch(),0);
        assertEquals(.5f,first.positioned(.1f,0).with(.5f,0,false,false,0,0).pitch(),0);
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            e.open(saved);e.seek(1000);
            assertEquals(2f,e.player.getPlaybackParameters().pitch,0);
            e.seek(3000);
            assertEquals(1f,e.player.getPlaybackParameters().pitch,0);
        }finally{e.home();}
    }
    @Test public void rampAndFreezePreserveSourceAndLook() throws Exception {
        Draft d=old();
        Timeline.Clip c=d.timeline.clips.get(0).styled(new Look(2,new int[]{10,20,-30,40,0,0}));
        java.util.List<Timeline.Clip> ramp=MotionTools.ramp(c,new float[]{1,.5f,2});
        assertEquals(9,ramp.size());
        assertEquals(.5f,ramp.get(4).speed,0);
        int at=c.from;
        for(Timeline.Clip part:ramp){assertEquals(at,part.from);at=part.to;assertEquals(2,part.look.zoom,0);}
        assertEquals(c.to,at);
        d.timeline=MotionTools.freeze(new Timeline(java.util.Collections.singletonList(c)),1500,"file:///freeze.png");
        assertEquals(6000,d.timeline.total);
        assertEquals(2500,d.timeline.clips.get(0).to);
        assertEquals(2500,d.timeline.clips.get(2).from);
        Draft back=Draft.read("x",d.encode());
        Timeline.Clip hold=back.timeline.clips.get(1);
        assertTrue(hold.photo());assertEquals(2000,hold.length);
        assertEquals(2,hold.look.zoom,0);assertEquals(-30,hold.look.value(2));
        assertNotNull(Render.project(back,new Layer[8],null,100,50));
    }
    @Test public void timeLapseAtFifty() throws Exception {
        Draft d=old();
        Timeline.Clip c=d.timeline.clips.get(0).with(ClipControls.rate(140),0,false,false,0,0);
        assertEquals(50f,c.speed,0);assertEquals(80,c.length);
        d.timeline=new Timeline(java.util.Collections.singletonList(c));
        assertEquals(3000,d.timeline.sourceTime(40));
        assertTrue(Render.project(d,new Layer[8],null,100,50).sequences.get(0).editedMediaItems.get(0).removeAudio);
    }
    @Test public void extendTitleAndRestore() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=old();d.title="Outro";e.open(d);e.seek(3500);
            Filmstrip f=e.strip;
            f.measure(View.MeasureSpec.makeMeasureSpec(e.dp(400),View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(e.dp(300),View.MeasureSpec.EXACTLY));
            f.layout(0,0,e.dp(400),e.dp(300));f.rows();
            float y=f.ruler+f.mainH+1.5f*f.rowH;
            f.onTouchEvent(android.view.MotionEvent.obtain(0,0,0,f.x(4000),y,0));f.beginLayerDrag();
            assertSame(e.stage.layers[1],f.selected);
            for(int a:new int[]{2,1})f.onTouchEvent(android.view.MotionEvent.obtain(0,700,a,f.x(5500),y,0));
            assertEquals(5500,e.duration,1);assertEquals(4000,d.timeline.total);
            assertEquals(e.duration,f.getMax());
            e.seek(5000);assertNull(e.stage.clip);e.persist();
            Draft saved=Draft.read(d.id,e.drafts().getString(d.id,""));
            assertEquals(5500,saved.span(null),1);
            Composition result=Render.project(d,e.stage.layers,null,100,50);
            assertEquals(2,result.sequences.get(0).editedMediaItems.size());
            e.home();e.open(saved);assertEquals(5500,e.duration,1);
            e.stage.layers[1]=null;e.title="";e.update();
            assertEquals(4000,e.duration);assertNotNull(e.stage.clip);
        }finally{e.home();}
    }
    @Test public void extendedAudioTimeline() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            Draft d=old();Sound sound=new Sound("content://samples/a",3500,0,5000);
            d.sounds.add(sound);e.open(d);assertEquals(8500,e.duration);
            e.seek(7200);assertNull(e.stage.clip);
            e.seek(1000);assertNotNull(e.stage.clip);
            assertEquals(8500,Draft.read("saved",d.encode()).span(null));
            assertEquals(2,Render.project(d,e.stage.layers,null,100,50).sequences.get(0).editedMediaItems.size());
            e.removeTrack(sound);e.update();assertEquals(4000,e.duration);
        }finally{e.home();}
    }
}
