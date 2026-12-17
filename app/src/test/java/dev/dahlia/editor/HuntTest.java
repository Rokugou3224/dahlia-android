package dev.dahlia.editor;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk={33,34,35},manifest=Config.NONE)
public class HuntTest {
 @Test public void selectThenScrub(){
  Editor e=Robolectric.buildActivity(Editor.class).setup().get();
  Draft d=Benchmark.project();d.timeline=d.timeline.duplicate(0);e.open(d);
  e.strip.selectedClip=0;e.studio.clipTools();e.seek(8000);
  assertEquals(d.timeline.index(e.strip.getProgress()),e.strip.selectedClip);
 }
 @Test public void ratesAndComposition() throws Exception{
  for(int i=0;i<=140;i++){
   float r=ClipControls.rate(i);assertEquals(i,ClipControls.step(r));
   Draft d=Benchmark.project();
   d.timeline=new Timeline(Collections.singletonList(new Timeline.Clip(Benchmark.SAMPLE,0,6000,"video/mp4",r,90,false,false,250,250,0,0,true)));
   d=Draft.read(d.id,d.encode());
   assertEquals(r,d.timeline.clips.get(0).speed,0f);
   Render.project(d,new Layer[3],null,100,100);
  }
 }
 @Test public void history() throws Exception{
  Journal j=new Journal();Draft d=Benchmark.project();
  for(int i=0;i<200;i++){d.name="edit"+i;j.record(d.encode());}
  for(int i=198;i>=149;i--)assertEquals("edit"+i,j.step(d.id,false).name);
  assertNull(j.step(d.id,false));
  for(int i=150;i<=199;i++)assertEquals("edit"+i,j.step(d.id,true).name);
  j.step(d.id,false);d.name="branch";j.record(d.encode());assertNull(j.step(d.id,true));
 }
 @Test public void timeline(){
  Random random=new Random(150);Timeline t=Benchmark.project().timeline;
  for(int n=0;n<25000;n++){
   int size=t.clips.size(),i=random.nextInt(size),p=random.nextInt(t.total);
   if(size>50)t=t.delete(i);
   else switch(random.nextInt(4)){
    case 0:t=t.duplicate(i);break;
    case 1:if(size>1)t=t.delete(i);break;
    case 2:t=t.move(i,random.nextInt(size));break;
    default:if(p>t.offsets[t.index(p)]){int old=t.total;t=t.split(p);assertEquals(old,t.total);}
   }
   int sum=0;
   for(Timeline.Clip c:t.clips){assertEquals(c.from,t.sourceTime(sum));sum+=c.length;}
   assertEquals(sum,t.total);
  }
 }
 @Test public void malformed(){
  Editor e=Robolectric.buildActivity(Editor.class).setup().get();
  e.drafts().edit().putString("damaged","{oops").apply();e.home();
  assertEquals("{oops",e.drafts().getString("damaged",null));
 }
 @Test public void repeatCancel(){
  Editor e=Robolectric.buildActivity(Editor.class).setup().get();
  PreferencesPage p=new PreferencesPage(e);Benchmark b=new Benchmark(p);
  for(int i=0;i<12;i++){b.show();b.start(3);p.back.run();assertNull(e.benchmark);assertNull(b.player);assertFalse(p.frame.getKeepScreenOn());}
  p.d.dismiss();
 }
 @Test public void corruptedRate() throws Exception{
   Draft d=Benchmark.project();
   org.json.JSONObject json=new org.json.JSONObject(d.encode());
   json.getJSONArray("clips").getJSONArray(0).put(4,0);
   try{Draft bad=Draft.read("bad",json.toString());assertTrue("Invalid playback speed",bad.timeline.clips.get(0).speed>0);}
   catch(IllegalArgumentException|org.json.JSONException expected){}
 }
 @Test public void trimFade(){
  Timeline.Clip clip=new Timeline.Clip("content://test",0,6000,"video/mp4",1,0,false,false,4000,0);
  Timeline t=new Timeline(Collections.singletonList(clip)).trim(1000,false);
  assertTrue("Fade extends past trim",t.clips.get(0).fadeIn<=t.total);
 }
}
