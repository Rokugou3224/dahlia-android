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
}
