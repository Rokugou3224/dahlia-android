package dev.dahlia.editor;

import java.util.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={33,34,35},manifest=Config.NONE)
public class HomeTest {
    private void layout(Editor e,int w,int h){
        int width=e.dp(w),height=e.dp(h);
        e.root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        e.root.layout(0,0,width,height);
    }
    private View find(View v,String label){
        if(label.contentEquals(String.valueOf(v.getContentDescription())))return v;
        if(v instanceof TextView && label.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                View child=find(g.getChildAt(i),label);
                if(child!=null)return child;
            }
        }
        return null;
    }
    @Test public void newProjectAndTabs(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        e.drafts().edit().clear().commit();e.home();
        for(int[] s:new int[][]{{320,540},{780,360},{360,780}}){
            layout(e,s[0],s[1]);
            FrameLayout hero=(FrameLayout)find(e.root,"New project. Choose one or more videos");
            assertTrue(hero.getHeight()>0);
            assertEquals(hero.getHeight(),hero.getChildAt(0).getHeight());
            assertEquals(hero.getWidth(),hero.getChildAt(0).getWidth());
        }
        assertNotNull(find(e.root,"No projects yet"));
        find(e.root,"Exports").performClick();
        assertTrue(find(e.root,"Exports").isSelected());
        find(e.root,"Projects").performClick();
        assertTrue(find(e.root,"Projects").isSelected());
        find(e.root,"New project. Choose one or more videos").performClick();
        View shelf=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        find(shelf,"Gallery").performClick();
        android.content.Intent gallery=Shadows.shadowOf(e).getNextStartedActivity();
        assertEquals(android.provider.MediaStore.ACTION_PICK_IMAGES,gallery.getAction());
        assertTrue(gallery.getIntExtra(android.provider.MediaStore.EXTRA_PICK_IMAGES_MAX,0)>1);
        e.pick(Editor.VIDEO);
        find(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(),"Files").performClick();
        android.content.Intent i=Shadows.shadowOf(e).getNextStartedActivity();
        assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT,i.getAction());
        assertTrue(i.getBooleanExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE,false));
    }
    @Test public void savedProjects(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        try{
            e.drafts().edit().clear().commit();
            for(int i=1;i<=3;i++){
                Draft d=new Draft();d.width=1920;d.height=1080;
                d.name="Project "+i;d.updated=i;
                d.timeline=new Timeline(Collections.singletonList(new Timeline.Clip("content://test/a",0,1500)));
                e.drafts().edit().putString(d.id,d.encode()).commit();
            }
            e.home();layout(e,360,780);
            View first=find(e.root,"Project 3");
            View second=find(e.root,"Project 2");
            assertNotNull(first);assertNotNull(second);
            assertNotNull(find(e.root,"Manage Project 3"));
            assertTrue(((View)first.getParent().getParent()).getTop()<((View)second.getParent().getParent()).getTop());
            ((View)first.getParent().getParent()).performClick();
            assertEquals("Project 3",e.draft.name);
        }catch(Exception err){throw new AssertionError(err);}
        finally{e.home();e.drafts().edit().clear().commit();}
    }

    @Test @Config(sdk={29,33,34,35}) public void animations(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        PreferencesPage page=new PreferencesPage(e);new Appearance(page).show();
        ((View)find(page.frame,"Animations").getParent().getParent()).performClick();
        find(page.frame,"Opening animation").performClick();
        assertFalse(e.enabled("Opening animation"));
        find(page.frame,"Reduced").performClick();assertEquals(1,UiMotion.mode(e));
        find(page.frame,"Off").performClick();assertEquals(0,UiMotion.active(e));
        find(page.frame,"Full").performClick();assertEquals(2,UiMotion.mode(e));
        ViewGroup host=(ViewGroup)page.d.getWindow().getDecorView();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(host.isAttachedToWindow());assertEquals(2,UiMotion.active(e));
        int before=host.getChildCount();
        find(page.frame,"Replay animation").performClick();
        assertEquals(before+1,host.getChildCount());
        UiMotion.Intro intro=(UiMotion.Intro)host.getChildAt(before);
        assertEquals(850,intro.clock.getDuration());
        intro.frame(.5f);assertEquals(1,intro.getAlpha(),0);
        intro.frame(1);assertEquals(0,intro.getAlpha(),0);
        intro.start();intro.clock.end();assertEquals(before,host.getChildCount());
        page.d.dismiss();
    }
    @Test public void settingsAndAppearance(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        layout(e,320,640);assertNotNull(find(e.root,"Settings"));
        PreferencesPage page=new PreferencesPage(e);page.main();
        ((View)find(page.frame,"Appearance").getParent().getParent()).performClick();
        find(page.frame,"Light").performClick();find(page.frame,"Mint").performClick();
        find(page.frame,"Apply").performClick();
        assertTrue(e.palette.light);assertEquals(Palette.colors[2],new Palette(e).raw);
        page.about();assertNotNull(find(page.frame,"Dahlia by Roku"));
        page.main();Appearance a=new Appearance(page);a.show();
        a.mode=3;a.glow=0;a.color=0xff123456;a.apply();
        assertEquals(0,new Palette(e).glow);assertEquals("#123456",Appearance.hex(e.palette.raw));
        assertEquals(android.graphics.Color.BLACK,e.palette.base);
        page.d.dismiss();
    }
    @Test public void legibleAccents(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        for(int mode=0;mode<4;mode++)for(int rgb:new int[]{0xffffffff,0xff000000,0xffff0000,0xff00ff00,0xff0000ff,0xff888888}){
            Palette p=new Palette(e,mode,rgb,50);
            assertTrue(Palette.contrast(p.fill,p.onFill)>=4.5f);
            assertTrue(Palette.contrast(p.accent,p.card)>=4.5f);
            assertTrue(Palette.contrast(p.marker,p.base)>=4.5f);
            assertTrue(Palette.contrast(p.muted,p.card)>=4.5f);
        }
    }
    @Test public void feedbackConsentAndValidation() throws Exception{
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        PreferencesPage page=new PreferencesPage(e);
        for(boolean bug:new boolean[]{true,false}){
            Feedback f=new Feedback(page,bug);f.show();
            assertFalse(f.device.isChecked());f.submit();assertNotNull(f.title.getError());
            f.title.setText("Test");f.submit();assertNotNull(f.body.getError());
            assertFalse(page.sending);
            org.json.JSONObject data=Feedback.payload(bug," Test "," details ","26.0.13.0",false);
            assertEquals(4,data.length());assertEquals("Test",data.getString("title"));
            assertEquals(bug?"bug":"suggestion",data.getString("type"));
            assertFalse(data.has("device_model"));assertFalse(data.has("android_version"));
            assertTrue(Feedback.payload(bug,"t","d","v",true).has("android_version"));
            assertTrue(Feedback.message(429).contains("minute"));
        }
        page.d.dismiss();
    }
    @Test public void customCanvasAndSavedRatios(){
        assertEquals("7:3",CanvasOptions.simplify(21,9));
        assertArrayEquals(new int[]{1920,822},CanvasOptions.fit(21,9,1920));
        assertNull(CanvasOptions.fit(0,1,1080));assertNull(CanvasOptions.fit(1,5,1080));
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        e.draft=new Draft();e.draft.width=e.draft.sourceWidth=1920;e.draft.height=e.draft.sourceHeight=1080;
        CanvasOptions c=new CanvasOptions(e);c.show();c.set("21:9");
        c.save.performClick();assertTrue(c.presets().contains("7:3"));
        find(c.page.frame,"Swap").performClick();assertEquals("3:7",c.ratio);
        assertEquals(1920,e.draft.width);
        c.width.setText("");assertFalse(c.apply.isEnabled());c.page.d.dismiss();e.draft=null;
    }
    @Test public void mediaSelectionAndFilter(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        e.pick(Editor.VIDEO);MediaShelf s=e.shelf;s.generation++;
        MediaShelf.Entry a=new MediaShelf.Entry(android.net.Uri.parse("content://media/a"),"Z","Photos");
        MediaShelf.Entry b=new MediaShelf.Entry(android.net.Uri.parse("content://media/b"),"A","Videos");
        s.all.add(a);s.all.add(b);s.sort=1;s.refresh();assertSame(b,s.getItem(0));
        s.select(a);find(s.page.frame,"Videos").performClick();assertEquals(1,s.getCount());
        s.select(b);assertEquals(Arrays.asList(a,b),s.selection);s.select(a);
        assertSame(b,s.selection.get(0));assertNotNull(s.getView(0,null,s.grid));
        s.page.d.dismiss();
        e.pick(Editor.EXTRA_AUDIO);s=e.shelf;assertTrue(s.audio);
        assertArrayEquals(new String[]{"android.permission.READ_MEDIA_AUDIO"},s.permissions());
        s.page.d.dismiss();
    }
    @Test public void scheduleBoundaries(){
        for(int mode=0;mode<6;mode++)for(int h=0;h<24;h++){
            int expected=mode<4?mode:h<7||h>=19?(mode==4?2:3):1;
            assertEquals(expected,Palette.resolve(mode,h));
        }
    }
    @Test public void bloomReportAndIsolation() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        PreferencesPage page=new PreferencesPage(e);page.main();
        Map<String,?> before=new HashMap<>(e.drafts().getAll());
        ((View)find(page.frame,"Diagnostics").getParent().getParent()).performClick();
        assertNotNull(find(page.frame,"Run benchmark"));
        Benchmark b=new Benchmark(page);
        assertEquals(6000,Benchmark.project().timeline.total);
        assertEquals(1,Benchmark.composition().sequences.size());
        b.runs=3;
        b.samples[0][0]=29;b.samples[0][1]=30;b.samples[0][2]=10;
        b.samples[3][0]=2000;b.samples[3][1]=5000;b.samples[3][2]=1300;
        b.peak=512*1024;
        b.complete();
        String report=e.prefs().getString(Benchmark.LAST,"");
        assertTrue(report.contains("29.0 fps"));assertTrue(report.contains("2.00 s"));
        assertTrue(report.contains("512 MiB"));assertFalse(report.contains("content://"));
        find(page.frame,"Review for Greenhouse").performClick();
        assertNotNull(find(page.frame,"Send benchmark"));assertFalse(page.sending);
        b.results(report);find(page.frame,"Clear result").performClick();
        assertFalse(e.prefs().contains(Benchmark.LAST));
        assertEquals(before,e.drafts().getAll());page.d.dismiss();
    }
    @Test public void cancelBloomBeforePlayback() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        PreferencesPage page=new PreferencesPage(e);Benchmark b=new Benchmark(page);
        b.show();b.start(3);assertSame(b,e.benchmark);
        b.temp=java.io.File.createTempFile("bloom-", ".mp4",e.getCacheDir());
        java.io.File partial=b.temp;
        page.back.run();assertFalse(partial.exists());assertNull(e.benchmark);
        assertFalse(page.frame.getKeepScreenOn());assertNull(b.player);
        assertNotNull(find(page.frame,"Run benchmark"));page.d.dismiss();
    }
    @Test public void diagnosticReadings(){
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Diagnostics.Stats s=new Diagnostics.Stats();
        s.add(16);s.add(8);
        assertEquals("8 ms · avg 12 · max 16 · 2 runs",s.toString());
        Diagnostics.end("Media browser",Diagnostics.now());
        PreferencesPage p=new PreferencesPage(e);
        new Benchmark(p).show();
        ((android.view.View)find(p.frame,"Session diagnostics").getParent().getParent()).performClick();
        assertTrue(Diagnostics.timings().contains("Media browser"));
        assertFalse(Diagnostics.device(e).contains("content://"));
        find(p.frame,"Clear timings").performClick();
        assertFalse(Diagnostics.timings().contains("Media browser"));
        p.back.run();assertNotNull(find(p.frame,"Run benchmark"));p.d.dismiss();
    }

    @Test @Config(sdk={29,33,34,35}) public void doneAndRgb() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        Draft d=Benchmark.project();e.open(d);
        e.settingsForClip(0,d.timeline.clips.get(0));
        View sheet=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertNull(find(sheet,"Apply clip changes"));
        find(sheet,"2.0×").performClick();
        find(sheet,"Mute clip").performClick();
        find(sheet,"Done").performClick();
        assertEquals(2,d.timeline.clips.get(0).speed,0);
        assertTrue(d.timeline.clips.get(0).mute);
        Timeline old=d.timeline;
        e.settingsForClip(0,old.clips.get(0));
        org.robolectric.shadows.ShadowDialog.getLatestDialog().findViewById(android.R.id.button1).performClick();
        assertSame(old,d.timeline);
        Adjust a=new Adjust(e,0,false);a.show();
        assertEquals("RGB",a.choices[10].getText().toString());
        a.choices[10].performClick();assertEquals(View.VISIBLE,a.rgb.getVisibility());
        for(int k=0;k<3;k++){
            android.os.Bundle args=new android.os.Bundle();
            args.putFloat(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,80+15*k);
            a.channels[k].performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),args);
        }
        a.select(0);a.select(10);a.apply();e.leave();
        Timeline.Clip saved=Draft.read(d.id,e.drafts().getString(d.id,"")).timeline.clips.get(0);
        assertTrue(saved.mute);assertEquals(2,saved.speed,0);
        for(int k=0;k<3;k++)assertEquals(15*k-20,saved.look.value(10+k));
    }

    @Test public void stressStatsAndRetention(){
        BloomStats.Pacing gaps=new BloomStats.Pacing();
        assertTrue(Double.isNaN(gaps.percentile(.95)));
        for(int i=1;i<=20;i++)gaps.frame(i*33000000L);
        gaps.frame(760000000L);
        assertEquals(33,gaps.percentile(.95),.01);
        assertEquals(100,gaps.percentile(1),.01);
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        PreferencesPage page=new PreferencesPage(e);page.main();
        Benchmark b=new Benchmark(page);b.show();
        assertNotNull(find(page.frame,"Run stress test · 9 passes"));
        b.start(9);b.cancel();assertNull(e.benchmark);
        for(int i=0;i<9;i++){
            b.samples[3][i]=3000;b.samples[4][i]=1500000;
            b.stats.durations[i]=6000;b.stats.frames[i]=180;
            b.stats.pacing[i].frame(1);b.stats.pacing[i].frame(33000001);
        }
        for(int i=1;i<=11;i++){
            Arrays.fill(b.samples[0],i);
            b.complete();
        }
        String r=e.prefs().getString(Benchmark.LAST,"");
        assertTrue(r.contains("2.00× real time · 60.0 fps"));
        assertTrue(r.contains("2.00 Mbps"));
        assertTrue(r.contains("median of 9"));
        assertTrue(r.length()<3000);
        assertTrue(e.prefs().getString(Benchmark.key(9),"").contains("Preview 2.0 fps"));
        b.history();b.remove(r);
        assertTrue(e.prefs().getString(Benchmark.LAST,"").contains("Preview 10.0 fps"));
        assertEquals("",e.prefs().getString(Benchmark.key(9),""));
        page.d.dismiss();
    }

    @Test public void bloomQualityGrid(){
        boolean[] ok=new boolean[15];
        ok[2]=ok[8]=ok[14]=ok[4]=true;
        assertEquals(2,BloomQuality.next(ok,-1,2));
        assertEquals(8,BloomQuality.next(ok,2,2));
        assertEquals(14,BloomQuality.next(ok,8,2));
        assertEquals(-1,BloomQuality.next(ok,14,2));
        assertEquals(-1,BloomQuality.next(ok,-1,0));
        for(int i=0;i<15;i++){
            BloomQuality q=new BloomQuality(i);
            assertEquals(new int[]{480,720,1080,1440,2160}[i/3],q.height);
            assertEquals(new int[]{24,30,60}[i%3],q.fps);
            assertTrue(q.matches(q.width,q.height,q.fps*6,5990));
            assertFalse(q.matches(q.width/2,q.height,q.fps*6,5990));
            assertFalse(q.matches(q.width,q.height,q.fps*3,5990));
            assertTrue(q.smooth(q.fps,0,1100,0));
            assertFalse(q.smooth(q.fps,0,1100,2));
            assertFalse(q.smooth(q.fps/2,0,1100,0));
        }
    }
    @Test public void bloomSelectAndClean() throws Exception {
        Editor e=Robolectric.buildActivity(Editor.class).setup().get();
        PreferencesPage page=new PreferencesPage(e);page.main();
        Benchmark b=new Benchmark(page);
        Arrays.fill(b.supported,false);b.supported[2]=true;
        b.show();b.choose();
        assertFalse(find(page.frame,"24 fps").isEnabled());
        find(page.frame,"60 fps").performClick();
        assertEquals(2,b.selected);
        b.begin(true,1);assertEquals(2,b.current);
        java.io.File img=b.pattern=java.io.File.createTempFile("bloom-", ".png",e.getCacheDir());
        java.io.File src=b.source=java.io.File.createTempFile("bloom-", ".mp4",e.getCacheDir());
        assertEquals(60,new BloomQuality(2).sample(img).frameRate);
        b.preparing=true;b.cancel();
        assertFalse(img.exists());assertFalse(src.exists());assertNull(e.benchmark);
        page.d.dismiss();
    }
}
