package dev.dahlia.editor;
import android.view.*;
import android.widget.*;
import android.app.Dialog;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={29,33,34,35},manifest=Config.NONE)
public class BugSweepTest {
    @Test public void overlappingVideosAndLegacyTail()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();d.timeline=timeline();d.pip="content://sample/a";d.pip2="content://sample/b";
        Layer a=new Layer(320,240),b=new Layer(640,360);
        a.end=11000;b.place(5200,3000);b.trimStart(5500);b.fx.key=1;
        d.layers[2]=a.data();d.layers[Layer.SECOND]=b.data();
        d=Draft.read(d.id,d.encode());e.open(d);e.strip.rows();
        assertFalse(Diagnostics.recentExits(e).isEmpty());
        assertEquals(4,e.strip.count);assertEquals(11000,e.duration);
        for(int ms:new int[]{0,5999,6000,6800,10999,3200,7900}){
            e.seek(ms);e.persist();
            assertEquals(ms>=5500&&ms<8200,e.stage.upper.getVisibility()==View.VISIBLE);
        }
        assertEquals(200,e.stage.layers[2].mediaTime(6200,1500));
        assertEquals(1000,e.stage.layers[Layer.SECOND].mediaTime(6200,3000));
        androidx.media3.transformer.Composition c=Render.project(d,e.stage.layers,null,100,50,1500);
        assertEquals(3,c.sequences.size());
        assertEquals(0,c.videoCompositorSettings.getOverlaySettings(0,9000000).getAlphaScale(),.001);
        assertEquals(1,c.videoCompositorSettings.getOverlaySettings(1,9000000).getAlphaScale(),.001);
        StackTools.remove(e,2);e.seek(6500);e.dropOverlay(2);d.pip="";e.update();
        assertEquals(8200,e.duration);assertNotNull(e.upper);
        e.leave();RecoveryTest.drain(e);assertNull(e.upper);
    }
    @Test public void oneShotVideoAndThreeSecondPhoto()throws Exception{
        Layer l=new Layer(320,180);l.place(850,0);
        assertEquals(3850,l.end);l.place(1000,2000);
        assertEquals(3000,l.end);assertEquals(0,l.mediaTime(1000,2000));
        l.trimStart(1500);l.trimEnd(9000);assertEquals(3000,l.end);
        Layer copy=new Layer(320,180);copy.restore(l.data());
        assertEquals(500,copy.mediaTime(1500,2000));assertFalse(copy.visible(3000));
        Draft d=Benchmark.project();d.timeline=timeline();d.pip="content://sample/overlay";
        Layer[] layers=new Layer[Layer.COUNT];layers[2]=copy;
        androidx.media3.transformer.EditedMediaItemSequence seq=Render.project(d,layers,null,100,50,2000).sequences.get(0);
        assertFalse(seq.isLooping);assertEquals(3,seq.editedMediaItems.size());
        assertEquals(500,seq.editedMediaItems.get(1).mediaItem.clippingConfiguration.startPositionMs);
        assertEquals(2000,seq.editedMediaItems.get(1).mediaItem.clippingConfiguration.endPositionMs);
        copy.trimStart(0);assertEquals(1000,copy.start);
    }
    @Test public void tapAndDragWithoutHold(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();d.timeline=timeline();d.title="Title";e.open(d);e.seek(2000);
        Filmstrip f=e.strip;
        f.measure(View.MeasureSpec.makeMeasureSpec(e.dp(400),View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(e.dp(300),View.MeasureSpec.EXACTLY));
        f.layout(0,0,e.dp(400),e.dp(300));f.rows();
        float y=f.ruler+f.mainH+1.5f*f.rowH;
        Layer l=e.stage.layers[1];l.start=1000;l.end=3000;
        for(int a:new int[]{0,1})f.onTouchEvent(MotionEvent.obtain(0,1,a,f.x(2000),y,0));
        assertSame(l,f.selected);
        for(int a:new int[]{0,2,1})f.onTouchEvent(MotionEvent.obtain(10,20,a,f.x(a==0?3000:3500),y,0));
        assertEquals(3500,l.end,1);
        for(int a:new int[]{0,2,1})f.onTouchEvent(MotionEvent.obtain(30,40,a,f.x(a==0?2000:2500),y,0));
        assertEquals(1500,l.start,1);assertEquals(4000,l.end,2);
        for(int a:new int[]{0,1})f.onTouchEvent(MotionEvent.obtain(50,60,a,f.x(500),y,0));
        assertNull(f.selected);e.leave();RecoveryTest.drain(e);
    }
    @Test public void duplicateResetsMotionAndClearsPreviousStill()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();Timeline.Clip c=timeline().clips.get(0);
        c=c.styled(c.look.withBlur(new VideoBlur(1,80,0)));
        d.timeline=new Timeline(Collections.singletonList(c)).duplicate(0);
        assertNotSame(c,d.timeline.clips.get(1));
        e.open(d);
        e.stage.still.setTag("photo");e.stage.still.setImageResource(android.R.drawable.ic_delete);
        e.showTime(c.length);
        assertNull(e.stage.still.getDrawable());assertSame(d.timeline.clips.get(1),e.blurFeed.clip);
        assertEquals(80,Draft.read(d.id,d.encode()).timeline.clips.get(1).look.blur.strength);
        e.leave();RecoveryTest.drain(e);
    }
    @Test public void driftCorrectionDoesNotMagnifyOvershoot(){
        assertEquals(1,AudioSync.rate(-50,1.025f),.0001);
        assertEquals(1,AudioSync.rate(50,.975f),.0001);
        assertEquals(1.025f,AudioSync.rate(50,1.025f),.0001);
        assertEquals(.975f,AudioSync.rate(-50,.975f),.0001);
        assertEquals(1,AudioSync.rate(AudioSync.difference(8,995,1000),.975f),.0001);
    }
    @Test public void pendingImageKeepsProjectTailAfterReopen()throws Exception{
        for(int slot:new int[]{0,4,6}){
            Draft d=Benchmark.project();d.content(slot,"content://sample/img");
            Layer l=new Layer(40,40);l.end=d.timeline.total+5000;
            d.layers[slot]=l.data();d.cursor=l.end-42;
            Draft copy=Draft.read(d.id,d.encode());
            Layer[] live=new Layer[Layer.COUNT];
            assertEquals(l.end,copy.span(live));assertEquals(l.end-42,copy.cursor);
            live[slot]=l;l.end-=500;assertEquals(l.end,copy.span(live));
            live[slot]=null;copy.content(slot,"");assertEquals(d.timeline.total,copy.span(live));
        }
    }
    @Test public void collapsedSoundFollowsDeletionAndMemoryPressure(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();e.open(Benchmark.project());
        Filmstrip f=e.strip;
        e.draft.sounds.add(new Sound("one",0,0,1000));
        e.draft.sounds.add(new Sound("two",0,0,1000));
        f.collapse(-11,true);f.rows();assertEquals(3,f.count);
        e.draft.sounds.remove(0);f.rows();assertEquals(2,f.count);
        e.draft.sounds.add(new Sound("three",0,0,1000));f.rows();
        assertEquals(3,f.count);assertEquals(-11,f.lanes[2]);
        f.tiles.put("test",android.graphics.Bitmap.createBitmap(32,32,android.graphics.Bitmap.Config.ARGB_8888));
        e.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW);
        assertNull(f.tiles.get("test"));assertEquals(2,e.draft.sounds.size());
        e.voice=new Voice(e);e.sampling=true;e.leave();RecoveryTest.drain(e);assertNull(e.voice);assertFalse(e.sampling);
    }
    @Test public void boundedHistoryRoundTrip()throws Exception{
        Journal j=new Journal();Draft d=Benchmark.project();
        char[] chars=new char[270000];Arrays.fill(chars,'X');String padding=new String(chars);
        for(int i=0;i<11;i++){d.name=i+padding;j.record(d.encode());}
        int size=0;for(String s:j.past)size+=s.length();
        assertTrue(size<=Journal.HISTORY_CHARS);assertTrue(j.past.size()>1);
        assertEquals("9"+padding,j.step(d.id,false).name);
        assertEquals("10"+padding,j.step(d.id,true).name);
    }
    @Test public void exportPastMainClip(){
        Draft d=Benchmark.project();d.timeline=timeline();d.pip="content://sample/overlay";
        Layer[] layers=new Layer[Layer.COUNT];
        for(int index:new int[]{0,1,2}){
            Layer l=layers[index]=new Layer(640,360);l.end=9500;
            androidx.media3.transformer.Composition c=Render.project(d,layers,null,100,50,3000);
            assertFalse(c.forceAudioTrack);
            androidx.media3.transformer.EditedMediaItemSequence main=c.sequences.get(index==2?1:0);
            assertEquals(2,main.editedMediaItems.size());
            assertEquals(3500000L,main.editedMediaItems.get(1).durationUs);
            assertTrue(main.editedMediaItems.get(1).removeAudio);
            if(index==2)assertTrue(c.sequences.get(0).isLooping);
            layers[index]=null;
        }
        d.musicSpan=180000;
        androidx.media3.transformer.Composition music=Render.project(d,layers,android.net.Uri.parse("content://music"),100,50,0);
        assertFalse(music.forceAudioTrack);
        assertEquals(174000000L,music.sequences.get(0).editedMediaItems.get(1).durationUs);
    }
    @Test public void mixedClipsHaveFiniteVideoOverlay(){
        Draft d=Benchmark.project();d.pip="content://sample/overlay";
        d.timeline=new Timeline(Arrays.asList(new Timeline.Clip("photo",0,2000,"image/png"),new Timeline.Clip("video",0,4000,"video/mp4")));
        Layer[] layers=new Layer[Layer.COUNT];Layer pip=layers[2]=new Layer(640,360);pip.fx.key=1;
        for(int end:new int[]{6000,8000,9500}){
            pip.end=end;
            androidx.media3.transformer.Composition c=Render.project(d,layers,null,100,50,2000);
            assertTrue(c.forceAudioTrack);
            androidx.media3.transformer.EditedMediaItemSequence top=c.sequences.get(0);
            assertFalse(top.isLooping);
            assertEquals((end+1999)/2000,top.editedMediaItems.size());
            for(androidx.media3.transformer.EditedMediaItem part:top.editedMediaItems){
                assertTrue(part.removeAudio);
                assertTrue(part.effects.videoEffects.get(0) instanceof VideoKey);
            }
            if(end==9500)assertEquals(1500,top.editedMediaItems.get(4).mediaItem.clippingConfiguration.endPositionMs);
            assertFalse(c.sequences.get(1).editedMediaItems.get(1).removeAudio);
        }
    }
    @Test public void exportDetailsExcludeMedia(){
        String trace=Editor.exportTrace(new IllegalStateException("content://private/file.mp4"));
        assertFalse(trace.contains("private"));assertTrue(trace.contains("IllegalStateException"));
    }
    @Test public void tempoAndSilence(){
        assertTrue(new Rhythm(5000).detect(0,50,5000,5000).isEmpty());
        for(int bpm:new int[]{75,90,120,136,160,180}){
            Rhythm r=new Rhythm(30000);
            for(double i=10;i<3000;i+=6000./bpm)r.power[1][(int)Math.round(i)]=1;
            assertFalse(r.detect(0,50,30000,30000).isEmpty());
            assertEquals(bpm,r.bpm,.35);
        }
        assertTrue(Rhythm.grid(9000,120,625).contains(125));
        assertTrue(Rhythm.grid(9000,Double.NaN,625).isEmpty());
    }
    @Test public void workspacePreviewAndStorage()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();e.drafts().live.put(d.id,d.encode());
        e.prefs().edit().putString("folder:"+d.id,"Films").putBoolean("star:"+d.id,true)
          .putString(Benchmark.LAST,"Editing guide · 720p · 30 fps").apply();
        assertTrue(Workspace.star(e,d));assertTrue(Workspace.folders(e).contains("Films"));
        assertEquals(720,Workspace.cap(e));
        assertEquals(1280,new Workspace.Limit(720).configure(1920,1080).getWidth());
        assertEquals(320,new Workspace.Limit(720).configure(320,240).getWidth());
        java.io.File tmp=java.io.File.createTempFile("dahlia-", ".mp4",e.getCacheDir());
        assertFalse(Workspace.scratch(tmp));assertTrue(tmp.setLastModified(1000));assertTrue(Workspace.scratch(tmp));tmp.delete();
        e.prefs().edit().putBoolean("Bloom adaptive preview",false).apply();
        assertEquals(0,Workspace.cap(e));
        e.open(d);String before=d.encode();
        e.studio.compare(true);assertTrue(e.stage.before);e.studio.compare(false);
        assertEquals(before,d.encode());
        e.strip.folded.add(Filmstrip.AUDIO);e.strip.rows();assertEquals(1,e.strip.count);
        e.strip.folded.clear();e.strip.rows();assertEquals(2,e.strip.count);
        e.prefs().edit().putBoolean("tool:Frames",false).apply();e.studio.standard();
        assertNull(find(e.studio.buttons,"Frames"));assertNotNull(find(e.studio.buttons,"Customize"));
        assertNotNull(find(e.studio.toolbar,"Assets"));
        e.studio.customize();ShadowDialog.getLatestDialog().dismiss();
        e.leave();RecoveryTest.drain(e);
    }
    @Test public void beatEditorAndPreferences()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();e.open(d);e.seek(1500);
        new Beats(e).show();Dialog dialog=ShadowDialog.getLatestDialog();
        find(dialog.getWindow().getDecorView(),"Add here").performClick();
        assertTrue(d.mix.beats.contains(1500));d.mix.snap=false;d.mix.sensitivity=87;
        Draft copy=Draft.read("beats",d.encode());assertFalse(copy.mix.snap);assertEquals(87,copy.mix.sensitivity);
        assertEquals(1501,e.strip.snap(1501));d.mix.snap=true;
        e.prefs().edit().putBoolean("Snap to cuts and markers",false).apply();
        assertEquals(1500,e.strip.snap(1501));e.leave();RecoveryTest.drain(e);
    }
    @Test public void compactTracks(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();e.open(Benchmark.project());
        Filmstrip f=e.strip;f.rows();assertEquals(2,f.count);
        for(int slot:new int[]{0,1,2,3,4,5}){
            e.stage.layers[slot]=new Layer(32,32);e.stage.layers[slot].hidden=true;f.rows();
            assertEquals(3,f.count);assertEquals(slot,f.lanes[slot==0||slot==2||slot==4?1:2]);
            e.stage.layers[slot]=null;f.rows();assertEquals(2,f.count);
        }
        e.studio.clipTools();e.studio.toolbar.getChildAt(0).performClick();
        Dialog d=ShadowDialog.getLatestDialog();View root=d.getWindow().getDecorView();
        for(String name:new String[]{"Text","Sticker","＋   Add image","＋   Video overlay"})assertNotNull(find(root,name));
        d.dismiss();e.leave();RecoveryTest.drain(e);
    }
    @Test public void beatAndAutomation()throws Exception{
        Rhythm w=new Rhythm(1000);
        w.power[0][5]=w.power[0][9]=w.power[0][55]=1;
        assertEquals(Arrays.asList(50,550,1050,1550),new ArrayList<>(w.detect(1,50,2000,1000)));
        Draft d=Benchmark.project();
        d.mix.beats.addAll(w.detect(1,50,2000,1000));d.mix.volume.put(0,100);d.mix.volume.put(1000,0);
        d.mix.bands[0]=6;d.mix.duck=60;
        Sound voice=new Sound("voice",400,0,200);d.sounds.add(voice);
        Draft saved=Draft.read("mix",d.encode());
        assertEquals(6,saved.mix.bands[0]);assertEquals(d.mix.beats,saved.mix.beats);
        assertEquals(.2,saved.mix.gain(500,saved.sounds),.001);
        voice.muted=true;assertEquals(.5,d.mix.gain(500,d.sounds),.001);
        assertEquals(0,d.mix.gain(1100,d.sounds),.001);
    }
    @Test public void audioPcm()throws Exception{
        MusicMix m=new MusicMix();m.volume.put(0,50);
        MusicMix.Processor p=new MusicMix.Processor(m,Collections.emptyList());
        p.configure(new androidx.media3.common.audio.AudioProcessor.AudioFormat(48000,2,2));p.flush();
        java.nio.ByteBuffer b=java.nio.ByteBuffer.allocateDirect(4).order(java.nio.ByteOrder.nativeOrder());
        b.putShort((short)10000).putShort((short)-10000);b.flip();p.queueInput(b);
        java.nio.ByteBuffer out=p.getOutput();assertEquals(5000,out.getShort());assertEquals(-5000,out.getShort());
    }
    @Test public void videoChroma()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();e.open(d);
        Layer l=new Layer(640,360);l.fx.key=2;l.fx.tolerance=55;
        Layer restored=new Layer(640,360);restored.restore(l.data());
        assertEquals(2,restored.fx.key);assertEquals(55,restored.fx.tolerance);
        e.stage.layers[2]=restored;e.editLayer(2);
        Dialog box=ShadowDialog.getLatestDialog();
        assertNotNull(find(box.getWindow().getDecorView(),"Chroma key · Blue"));
        box.dismiss();e.stage.layers[2]=null;
        e.audioPanel();box=ShadowDialog.getLatestDialog();
        assertNotNull(find(box.getWindow().getDecorView(),"Record voice"));box.dismiss();e.leave();RecoveryTest.drain(e);
    }
    @Test public void petalRoundtrip()throws Exception{
        for(int i=0;i<12;i++){
            Keys k=Keys.preset(i);
            assertEquals(k.data().toString(),KeyPanel.parse(KeyPanel.encode(k)).data().toString());
        }
        try{KeyPanel.parse("{}");fail();}catch(Exception expected){}
        try{KeyPanel.parse(KeyPanel.encode(Keys.preset(0)).replace("1000","2000"));fail();}catch(Exception expected){}
    }
    @Test public void motionControls(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();e.open(Benchmark.project());
        KeyPanel panel=new KeyPanel(e,0,null);panel.open();panel.load(Keys.preset(0));
        panel.repeat(true);
        assertEquals(1.4f,panel.track().get(500).scale,.001);
        assertEquals(1f,panel.track().get(1000).scale,.001);
        assertEquals(500*Keys.UNIT,panel.nearest(507*Keys.UNIT));assertEquals(520*Keys.UNIT,panel.nearest(520*Keys.UNIT));
        panel.load(Keys.preset(0));panel.repeat(false);
        assertEquals(1f,panel.track().get(500).scale,.001);
        assertNotNull(find(panel.page,"Save .ptl"));
        panel.dialog.dismiss();e.leave();RecoveryTest.drain(e);
    }
    @Test public void generatedLayerRoundtrip() throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();e.open(d);
        StackTools.restore(e,20,null);StackTools.restore(e,23,null);
        Layer l=e.stage.layers[20];l.fx.shape=3;l.fx.gradient=2;l.fx.blend=4;
        Layer adj=e.stage.layers[23];adj.fx.saturation=-100;adj.start=100;adj.end=300;
        e.update();
        Draft copy=Draft.read("copy",d.encode());
        StackTools.restore(e,20,copy.layers[20]);StackTools.restore(e,23,copy.layers[23]);
        assertEquals(3,e.stage.layers[20].fx.shape);
        assertEquals(2,e.stage.layers[20].fx.gradient);
        assertEquals(4,e.stage.layers[20].fx.blend);
        assertEquals(-100,StackTools.grade(e.stage.layers[23],100).value(2));
        assertEquals(0,StackTools.grade(e.stage.layers[23],300).value(2));
        e.layersPanel();
        assertNotNull(find(ShadowDialog.getLatestDialog().getWindow().getDecorView(),"Shape 1"));
        ShadowDialog.getLatestDialog().dismiss();e.leave();RecoveryTest.drain(e);
    }
    @Test @Config(sdk=34) @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void compositingPixels()throws Exception{
        Layer[] a=new Layer[Layer.COUNT];
        for(int i=0;i<2;i++){
            a[i]=new Layer(android.graphics.Bitmap.createBitmap(32,32,android.graphics.Bitmap.Config.ARGB_8888));
            a[i].size=.5f;
        }
        a[0].image.eraseColor(0xffff0000);a[1].image.eraseColor(0xff00ff00);
        a[1].fx.blend=2;
        androidx.media3.effect.BitmapOverlay overlay=Render.composite(a,500);
        overlay.configure(new androidx.media3.common.util.Size(100,100));
        assertEquals(0xffffff00,overlay.getBitmap(10000).getPixel(50,50));
        a[1].fx.key=1;
        assertEquals(0xffff0000,overlay.getBitmap(10000).getPixel(50,50));
        a[1].fx.bind(a[0],0,0,500,100,100);
        assertFalse(StackTools.allowed(a,0,1));
        a[0].x=.65f;
        float[] center={50,50};
        StackTools.transform(a,1,0,500,100,100).mapPoints(center);
        assertEquals(65f,center[0],.01f);
        StackTools f=new StackTools();f.shape=1;f.gradient=1;
        android.graphics.Bitmap b=f.graphic();
        assertEquals(0,b.getPixel(0,0));assertNotEquals(b.getPixel(150,384),b.getPixel(620,384));
    }
    @Test public void launcherUpdateWaitsForBackgroundLibrary(){
        org.robolectric.android.controller.ActivityController<Editor> life=Robolectric.buildActivity(Editor.class).setup();
        Editor e=life.get();
        android.content.pm.PackageManager pm=e.getPackageManager();
        String pkg=e.getPackageName();
        for(String color:Palette.names)for(String tone:new String[]{"Light","Dark"})
            Shadows.shadowOf(pm).addActivityIfNotPresent(new android.content.ComponentName(pkg,pkg+".Icon"+color+tone));
        e.prefs().edit().putInt("mode",1).putInt("accent",Palette.colors[3]).apply();
        e.theme();
        assertNull(e.lastIcon);
        assertTrue(e.palette.light);
        e.dahBusy=true;
        life.pause().stop();
        assertNull(e.lastIcon);
        e.dahBusy=false;
        life.restart().start().resume();
        e.prefs().edit().putInt("accent",Palette.colors[2]).apply();
        e.theme();
        assertNull(e.lastIcon);
        life.pause();
        assertNull(e.lastIcon);
        life.stop();
        assertEquals("IconMintLight",e.lastIcon);
        assertEquals(1,pm.getComponentEnabledSetting(new android.content.ComponentName(pkg,pkg+".IconMintLight")));
        assertEquals(2,pm.getComponentEnabledSetting(new android.content.ComponentName(pkg,pkg+".IconRoseDark")));
        life.destroy();
    }
    @Test @Config(sdk=34) @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void themeArtworkAndLauncherVariants(){
        Editor editor=Robolectric.buildActivity(Editor.class).setup().get();
        Set<String> aliases=new HashSet<>();
        Set<Integer> petals=new HashSet<>();
        for(int mode:new int[]{1,3})for(int i=0;i<Palette.colors.length;i++){
            Palette p=editor.palette=new Palette(editor,mode,Palette.colors[i],0);
            assertTrue(aliases.add(p.alias()));
            assertEquals(i,p.nearest());
            Bloom card=new Bloom(editor,false);
            card.layout(0,0,480,200);
            android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(480,200,android.graphics.Bitmap.Config.ARGB_8888);
            card.draw(new android.graphics.Canvas(b));
            int left=b.getPixel(70,100);
            assertTrue(Palette.contrast(p.text,left)>4.5f);
            assertEquals(mode==1,android.graphics.Color.luminance(left)>.5);
            petals.add(card.petal[2]);
            b.recycle();
        }
        assertEquals(12,aliases.size());
        assertEquals(6,petals.size());
    }
    @Test public void clipBlurWithoutKeys()throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();e.open(d);
        for(int mode:new int[]{1,2,0}){
            Timeline.Clip before=d.timeline.clips.get(0);
            String[] names={"Off","Auto","Directional"};
            e.settingsForClip(0,before);
            View sheet=ShadowDialog.getLatestDialog().getWindow().getDecorView();
            find(sheet,"Motion blur · "+names[before.look.blur.mode]).performClick();
            Dialog choice=ShadowDialog.getLatestDialog();
            find(choice.getWindow().getDecorView(),names[mode]).performClick();
            choice.findViewById(android.R.id.button1).performClick();
            Look look=Draft.read(d.id,d.encode()).timeline.clips.get(0).look;
            assertEquals(mode,look.blur.mode);
            if(mode!=0)assertEquals(75,look.blur.strength);
            assertFalse(look.keys.active());
            assertEquals(mode!=0,e.blurFeed!=null);
            assertEquals(mode,look.zoom(2).tones(1,2).motion(1,300).withKeys(Keys.EMPTY).blur.mode);
        }
        e.leave();RecoveryTest.drain(e);
    }
    @Test public void videoBlurBoundaries()throws Exception{
        assertFalse(VideoBlur.consecutive(Long.MIN_VALUE,0));
        assertFalse(VideoBlur.consecutive(40000,1000));
        assertFalse(VideoBlur.consecutive(0,1000000));
        assertTrue(VideoBlur.consecutive(0,33333));
        VideoBlur b=new VideoBlur(2,89,127);
        Look look=Look.read(Look.DEFAULT.withBlur(b).data());
        assertEquals(89,look.blur.strength);assertEquals(127,look.blur.angle);
        assertFalse(Look.read(Look.DEFAULT.data()).blur.enabled());
    }
    @Test public void layerMotionPersistence()throws Exception{
        Layer l=new Layer(100,100);
        l.start=100;l.end=1101;l.mask=2;l.opening=95;l.closing=5;l.blur=100;
        Layer copy=new Layer(100,100);copy.restore(l.data());
        assertTrue(copy.needsCanvas());assertTrue(copy.animatedMask());
        assertEquals(.95f,copy.aperture(100,2000),.001);
        assertEquals(.5f,copy.aperture(600,2000),.001);
        assertEquals(.05f,copy.aperture(1100,2000),.001);
        assertEquals(100,copy.exposureStart(110));assertEquals(160,copy.exposureStart(200));
        copy.restore(new org.json.JSONObject());
        assertFalse(copy.needsCanvas());assertEquals(0,copy.blur);assertEquals(100,copy.closing);
    }
    @Test @Config(sdk=34) @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void maskAndBlurPixels()throws Exception{
        android.graphics.Bitmap img=android.graphics.Bitmap.createBitmap(20,20,android.graphics.Bitmap.Config.ARGB_8888);
        img.eraseColor(-1);
        Layer l=new Layer(img);l.size=.2f;l.mask=3;
        androidx.media3.effect.BitmapOverlay overlay=Render.composite(new Layer[]{l},101);
        overlay.configure(new androidx.media3.common.util.Size(100,100));
        assertEquals(0,overlay.getBitmap(0).getPixel(50,50));
        android.graphics.Bitmap b=overlay.getBitmap(50000);
        assertEquals(-1,b.getPixel(46,50));assertEquals(0,b.getPixel(54,50));
        assertEquals(-1,overlay.getBitmap(100000).getPixel(54,50));
        l.mask=0;l.blur=100;
        TreeMap<Integer,Keys.Pose> points=new TreeMap<>();
        points.put(0,new Keys.Pose(-.4f,0,1,0,1));points.put(1000,new Keys.Pose(.4f,0,1,0,1));
        l.keys=new Keys(points,false);
        int a=overlay.getBitmap(50000).getPixel(30,50)>>>24;
        assertTrue(a>0 && a<255);
        l.blur=0;
        assertEquals(0,overlay.getBitmap(50000).getPixel(30,50));
    }
    @Test public void dahRoundTrip()throws Exception{
        android.content.Context c=RuntimeEnvironment.getApplication();
        java.io.File src=java.io.File.createTempFile("asset",".mp4",c.getCacheDir());
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(src)){out.write(new byte[]{9,8,7});}
        String uri=android.net.Uri.fromFile(src).toString();
        Draft d=new Draft();d.width=1280;d.height=720;d.title="Hello";d.image=uri;d.extra[2]=uri;
        d.timeline=new Timeline(Arrays.asList(new Timeline.Clip(uri,0,1000),new Timeline.Clip(uri,1000,2000)));
        d.markers.add(900);d.audio=uri;d.pip=uri;d.pip2=uri;d.sounds.add(new Sound(uri,0,0,400));
        for(boolean portable:new boolean[]{false,true}){
            d.pip2=portable?uri:"";
            java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
            Dah.write(c,d,portable,bytes);
            Draft copy=Dah.read(c,new java.io.ByteArrayInputStream(bytes.toByteArray()));
            assertNotEquals(d.id,copy.id);assertEquals(d.title,copy.title);assertEquals(d.markers,copy.markers);
            assertEquals(copy.image,copy.timeline.clips.get(1).uri);assertEquals(copy.image,copy.sounds.get(0).uri);
            assertEquals(copy.image,copy.extra[2]);assertEquals(copy.image,copy.pip);assertEquals(portable?copy.image:"",copy.pip2);
            assertEquals(!portable,uri.equals(copy.image));
            try(java.io.InputStream in=Dah.open(c,copy.image)){assertEquals(9,in.read());}
            if(!portable){
                Dah.links(c).edit().clear().commit();
                try{Dah.read(c,new java.io.ByteArrayInputStream(bytes.toByteArray()));fail();}
                catch(java.io.FileNotFoundException expected){}
            }
        }
    }
    @Test public void dahRejectsTraversalAndOversize()throws Exception{
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        try(java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(bytes)){
            z.putNextEntry(new java.util.zip.ZipEntry("../project.json"));z.write(1);
        }
        try{Dah.read(RuntimeEnvironment.getApplication(),new java.io.ByteArrayInputStream(bytes.toByteArray()));fail();}
        catch(java.io.IOException expected){}
        try{Dah.copy(new java.io.ByteArrayInputStream(new byte[8]),bytes,7);fail();}
        catch(java.io.IOException expected){}
    }
    @Test public void dragCoalescesInBothDirections(){
        Editor.ScrubQueue q=new Editor.ScrubQueue();
        assertTrue(q.offer(50));
        assertFalse(q.offer(300));
        assertFalse(q.offer(0));
        assertEquals(0,q.rendered());
        assertTrue(q.offer(0));
        assertEquals(-1,q.rendered());
        assertTrue(q.active);
        assertTrue(q.offer(100));
        assertFalse(q.offer(200));
        q.clear();
        assertFalse(q.active);
        assertEquals(-1,q.rendered());
        assertTrue(q.offer(80));
    }
    Timeline timeline(){
        Timeline.Clip clip=new Timeline.Clip("video",0,6000,"video/mp4",1,90,true,true,350,400)
            .styled(Look.DEFAULT.zoom(2).motion(3,600));
        return new Timeline(Collections.singletonList(clip));
    }
    @Test public void freezeMiddle(){
        Timeline t=MotionTools.freeze(timeline(),2000,"photo");
        assertEquals(3,t.clips.size());
        assertEquals(0,t.clips.get(1).look.entrance);
        assertEquals(2,t.clips.get(1).look.zoom,0);
        assertEquals(3,t.clips.get(0).look.entrance);
        assertEquals(0,t.clips.get(2).look.entrance);
    }
    @Test public void freezeAtStart(){
        Timeline t=MotionTools.freeze(timeline(),0,"photo");
        assertEquals(3,t.clips.get(0).look.entrance);
        assertEquals(0,t.clips.get(1).look.entrance);
        assertEquals(350,t.clips.get(0).fadeIn);
        assertEquals(0,t.clips.get(1).fadeIn);
        assertEquals(400,t.clips.get(1).fadeOut);
    }
    @Test public void trimPreservesStyle(){
        Timeline.Clip clip=timeline().trim(900,true).clips.get(0);
        assertEquals(3,clip.look.entrance);
        assertEquals(350,clip.fadeIn);
        assertEquals(400,timeline().trim(2500,false).clips.get(0).fadeOut);
    }
    @Test public void speedCurveRetainsFade(){
        Timeline.Clip c=timeline().clips.get(0).with(8,0,false,false,350,400);
        List<Timeline.Clip> pieces=MotionTools.ramp(c,new float[]{1,1,1});
        assertEquals(350,pieces.get(0).fadeIn);
        assertEquals(400,pieces.get(pieces.size()-1).fadeOut);
    }
    View find(View v,String label){
        if(v instanceof TextView && label.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            View child=find(((ViewGroup)v).getChildAt(i),label);if(child!=null)return child;
        }
        return null;
    }
    @Test public void colorKeepsPendingEdits() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();e.open(d);e.seek(2400);
        e.settingsForClip(0,d.timeline.clips.get(0));
        View sheet=ShadowDialog.getLatestDialog().getWindow().getDecorView();
        find(sheet,"2.0×").performClick();find(sheet,"Mute clip").performClick();
        find(sheet,"Color").performClick();
        ShadowDialog.getLatestDialog().cancel();
        assertEquals(2,d.timeline.clips.get(0).speed,0);
        assertEquals(1200,e.strip.getProgress());e.leave();RecoveryTest.drain(e);
        assertTrue(Draft.read(d.id,e.drafts().getString(d.id,"")).timeline.clips.get(0).mute);
    }
    @Test public void resetTinyFade(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();e.open(d);
        e.replace(0,d.timeline.clips.get(0).with(1,0,false,false,20,20));
        e.settingsForClip(0,d.timeline.clips.get(0));
        View sheet=ShadowDialog.getLatestDialog().getWindow().getDecorView();
        find(sheet,"Reset fades").performClick();find(sheet,"Done").performClick();
        assertEquals(0,d.timeline.clips.get(0).fadeIn);e.leave();RecoveryTest.drain(e);
    }

    @Test public void overlayDoesNotInheritMainFade(){
        Draft d=Benchmark.project();d.timeline=timeline();d.pip="content://sample/overlay";d.fps=0;
        Layer[] layers=new Layer[Layer.COUNT];layers[2]=new Layer(640,360);
        androidx.media3.transformer.Composition output=Render.project(d,layers,null,100,50);
        assertEquals(2,output.sequences.size());
        assertTrue(output.effects.videoEffects.isEmpty());
        assertTrue(output.sequences.get(0).editedMediaItems.get(0).effects.videoEffects.isEmpty());
        List<androidx.media3.common.Effect> fx=output.sequences.get(1).editedMediaItems.get(0).effects.videoEffects;
        androidx.media3.effect.RgbMatrix fade=(androidx.media3.effect.RgbMatrix)fx.get(fx.size()-1);
        assertEquals(0,fade.getMatrix(0,false)[0],.0001f);
        assertEquals(1,fade.getMatrix(1000000,false)[0],.0001f);
    }
    @Test public void staleClipSheetCannotUndoAnotherChange(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();e.open(d);
        e.settingsForClip(0,d.timeline.clips.get(0));
        Dialog sheet=ShadowDialog.getLatestDialog();
        find(sheet.getWindow().getDecorView(),"2.0×").performClick();
        e.replace(0,d.timeline.clips.get(0).with(1,90,false,false,0,0));
        sheet.findViewById(android.R.id.button1).performClick();
        assertEquals(90,d.timeline.clips.get(0).rotation);assertEquals(1,d.timeline.clips.get(0).speed,0);
        e.leave();RecoveryTest.drain(e);
    }

    @Test public void keyTimingAndDraft() throws Exception {
        TreeMap<Integer,Keys.Pose> points=new TreeMap<>();
        points.put(0,Keys.ID);
        points.put(1000,new Keys.Pose(.4f,-.2f,2,360,0));
        Keys k=new Keys(points,false);
        assertEquals(180,k.at(500,1001).angle,.001);
        assertEquals(.5,k.at(2000,4001).alpha,.001);
        assertEquals(360,k.get(1500).angle,0);
        assertEquals(0,k.get(-1).angle,0);
        assertEquals(56.25,new Keys(points,true).get(250).angle,.001);
        Layer l=Layer.title("Test");l.keys=k;l.start=500;l.end=1501;
        assertEquals(.5,l.opacity(1000,6000),.001);
        assertEquals(0,l.opacity(400,6000),0);
        Draft d=Benchmark.project();d.title="Test";d.layers[1]=l.data();
        Timeline.Clip c=d.timeline.clips.get(0);
        d.timeline=new Timeline(Collections.singletonList(c.styled(c.look.withKeys(k).zoom(2).motion(2,400))));
        Draft read=Draft.read(d.id,d.encode());
        Timeline.Clip loaded=read.timeline.clips.get(0);
        assertEquals(.5,loaded.opacity(3000),.001);
        assertEquals(.25,Render.fadeMatrix(loaded,3000)[0],.001);
        Timeline halves=read.timeline.split(3000);
        assertEquals(.5,halves.clips.get(0).opacity(2999),.001);
        assertEquals(.5,halves.clips.get(1).opacity(0),.001);
        Layer restored=Layer.styled("Test",read.layers[1]);
        assertEquals(180,restored.pose(1000,6000).angle,.001);
        Layer[] layers=new Layer[Layer.COUNT];layers[1]=restored;
        assertNotNull(Render.project(read,layers,null,100,0));
        androidx.media3.effect.BitmapOverlay fx=restored.effect(6000);
        fx.configure(new androidx.media3.common.util.Size(1280,720));
        assertEquals(.5,fx.getOverlaySettings(1000000).getAlphaScale(),.001);
        assertEquals(-180,fx.getOverlaySettings(1000000).getRotationDegrees(),.001);
    }
    @Test public void keyControls(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        e.open(Benchmark.project());e.seek(0);
        KeyPanel box=new KeyPanel(e,0,null);
        box.open();box.toggle.performClick();box.jump(Keys.END);box.change(135);
        assertEquals(.35,e.stage.pose.x,.001);
        box.save=true;box.finish();box.dialog.setOnDismissListener(null);box.dialog.dismiss();
        assertEquals(2,e.draft.timeline.clips.get(0).look.keys.points.size());
        e.seek(3000);assertEquals(.175,e.stage.pose.x,.001);
        KeyPanel cancel=new KeyPanel(e,0,null);
        cancel.open();cancel.change(100);cancel.finish();
        assertEquals(.175,e.stage.pose.x,.001);
        assertNull(e.stage.trial);
        cancel.dialog.setOnDismissListener(null);cancel.dialog.dismiss();
    }

    @Test public void motionTools17() throws Exception {
        for(int i=0;i<8;i++){
            Keys k=Keys.preset(i);
            assertTrue(k.active());
            Keys copy=Keys.read(new org.json.JSONArray(k.data().toString()));
            assertEquals(k.curve.name(),copy.curve.name());
            Keys reverse=copy.reversed();
            for(int t:new int[]{0,75,213,500,750,1000}){
                Keys.Pose a=k.get(t),b=reverse.get(1000-t);
                assertEquals(a.scale,b.scale,.001);
                assertEquals(a.alpha,b.alpha,.001);
                assertEquals(a.angle,b.angle,.001);
                assertEquals(a.x,b.x,.001);
                assertEquals(a.y,b.y,.001);
            }
        }
        Keys k=new Keys(new TreeMap<>(Keys.preset(0).points),new Easing(.15f,.1f,.25f,.85f));
        assertEquals(k.get(323).scale,Keys.read(k.data()).reversed().get(677).scale,.001);
        assertTrue(Easing.IN.map(.5f)<.5f);
        assertTrue(Easing.OUT.map(.5f)>.5f);
        assertEquals(.5,Easing.LINEAR.map(.5f),.001);
    }
    @Test public void graphAndPaste17(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();d.title="Animation";e.open(d);
        Easing.Graph g=new Easing.Graph(e,Easing.LINEAR);
        g.layout(0,0,800,600);
        MotionEvent event=MotionEvent.obtain(0,1,MotionEvent.ACTION_DOWN,250,300,0);
        g.onTouchEvent(event);event.recycle();
        assertEquals("Custom",g.curve.name());
        KeyPanel src=new KeyPanel(e,0,null);
        src.load(Keys.preset(6));src.curve=g.curve;src.copy();
        src.load(Keys.preset(0));src.finish();
        KeyPanel dst=new KeyPanel(e,1,e.stage.layers[1]);dst.paste();
        assertEquals(360,dst.track().get(1000).angle,.001);
        assertSame(g.curve,dst.curve);
        dst.save=true;dst.finish();
        assertEquals(360,e.stage.layers[1].keys.get(1000).angle,.001);
        assertFalse(e.draft.timeline.clips.get(0).look.keys.active());
    }
}
