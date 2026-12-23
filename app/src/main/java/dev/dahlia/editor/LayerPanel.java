package dev.dahlia.editor;

import android.app.Dialog;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

final class LayerPanel {
    final Editor e;
    final Set<Integer> selected=new LinkedHashSet<>();
    boolean all;
    Dialog sheet;
    LayerPanel(Editor editor){e=editor;}
    interface Edit {void run(Draft d)throws Exception;}
    static void apply(Editor e,Edit edit){
        if(!e.loading.isEmpty()||e.imagePending){e.toast("Wait for media to load");return;}
        e.pause();e.persist();
        Draft d;
        try{
            d=Draft.read(e.draft.id,e.draft.encode());
            edit.run(d);
            check(d);
        }catch(IllegalArgumentException ex){e.toast(ex.getMessage());return;}
        catch(Exception ex){e.toast("Could not apply the edit");return;}
        e.closePlayers();e.open(d,e.journal);
    }
    static void check(Draft d){
        for(int i=0;i<d.layers.length;i++){
            JSONObject a=d.layers[i];if(a==null)continue;
            if(a.optInt("start")<0||a.optInt("end",Integer.MAX_VALUE)<=a.optInt("start"))throw new IllegalArgumentException("Timing outside the project");
            for(int j=0;j<i;j++){
                JSONObject b=d.layers[j];
                if(b!=null&&a.optInt("row")>0&&a.optInt("row")==b.optInt("row")&&a.optInt("start")<b.optInt("end",Integer.MAX_VALUE)&&b.optInt("start")<a.optInt("end",Integer.MAX_VALUE))
                    throw new IllegalArgumentException("That row is occupied at this time");
            }
        }
    }
    static void shift(JSONObject j,long by)throws Exception{
        long start=j.optInt("start")+by,end=j.optInt("end",Integer.MAX_VALUE);
        if(start<0||start>=Integer.MAX_VALUE-1||end!=Integer.MAX_VALUE&&end+by>=Integer.MAX_VALUE)
            throw new IllegalArgumentException("Move would exceed timeline limits");
        j.put("start",start);if(end!=Integer.MAX_VALUE)j.put("end",end+by);
    }
    static String name(Editor e,int i){
        Layer l=e.stage.layers[i];
        if(!l.label.isEmpty())return l.label;
        if(i>=StackTools.FIRST&&i<StackTools.ADJ&&!e.draft.content(i).isEmpty())return e.draft.content(i);
        if(Layer.video(i))return i==2?"Video":"Video 2";
        if(Layer.text(i))return e.draft.content(i);
        return StackTools.name(i);
    }
    void reorder(int from,int to){
        if(to<1||to>e.draft.rows||to==from)return;
        if(!e.loading.isEmpty()){e.toast("Wait for media");return;}
        for(Layer l:e.stage.layers)if(l!=null&&l.row==from&&l.locked){e.toast("Unlock this row first");return;}
        for(Layer l:e.stage.layers)if(l!=null)l.row=Rows.reorder(l.row,from,to);
        for(JSONObject j:e.draft.layers)if(j!=null)try{j.put("row",Rows.reorder(j.optInt("row"),from,to));}catch(JSONException ignored){}
        e.update();show();
    }
    void show(){
        if(sheet!=null)sheet.dismiss();
        e.pause();e.persist();
        LinearLayout page=e.column();
        int ms=e.strip.getProgress();
        sheet=e.panel("Layers · "+e.time(ms),page);
        LinearLayout buttons=e.row(page);
        e.button(buttons,all?"At playhead":"All rows",false,()->{all=!all;show();});
        e.button(buttons,"＋ Row",false,()->{
            if(e.draft.rows>=Rows.MAX){e.toast("Row limit reached");return;}
            e.draft.rows++;all=true;e.update();show();
        });
        e.button(buttons,"Assets",false,()->{sheet.dismiss();e.layersPanel();});
        TextView batch=e.button(page,"Selection · "+selected.size(),true,()->{if(selected.isEmpty()){e.toast("Check one or more assets first");return;}batch();});
        e.label(page,"Front first. Drag ≡ to move a row. Tap a name for tools.",13,38);
        for(int r=e.draft.rows;r>0;r--){
            int row=r;
            boolean found=false;
            for(int i=0;i<e.stage.layers.length;i++){
                int id=i;Layer l=e.stage.layers[i];
                if(l==null||l.row!=r||!all&&(ms<l.start||ms>=l.end))continue;
                found=true;
                LinearLayout line=e.row(page);grip(line,row);
                CheckBox check=new CheckBox(e);check.setChecked(selected.contains(id));line.addView(check);
                check.setContentDescription("Select "+name(e,i));
                check.setOnCheckedChangeListener((v,on)->{
                    if(on)selected.add(id);else selected.remove(id);
                    if(!l.group.isEmpty()){
                        for(int j=0;j<e.stage.layers.length;j++)if(e.stage.layers[j]!=null&&l.group.equals(e.stage.layers[j].group)){
                            if(on)selected.add(j);else selected.remove(j);
                        }
                        show();
                    }else batch.setText("Selection · "+selected.size());
                });
                if(l.image!=null){ImageView thumb=new ImageView(e);thumb.setImageBitmap(l.image);line.addView(thumb,e.dp(36),e.dp(36));}
                String title=(l.hidden?"Hidden · ":"")+(l.locked?"Locked · ":"")+(!l.group.isEmpty()?"Group · ":"")+name(e,i);
                e.button(line,title+"\n"+e.time(l.start)+" – "+e.time(Math.min(l.end,e.duration)),false,()->tools(id)).setMaxLines(3);
            }
            if(all&&!found){
                LinearLayout line=e.row(page);grip(line,row);
                e.button(line,"Empty row "+r+" · Remove",false,()->{
                    for(JSONObject j:e.draft.layers)if(j!=null&&j.optInt("row")==row){e.toast("Contains unavailable media");return;}
                    if(!e.loading.isEmpty())return;
                    for(JSONObject j:e.draft.layers)if(j!=null&&j.optInt("row")>row)try{j.put("row",j.optInt("row")-1);}catch(JSONException ignored){}
                    for(Layer l:e.stage.layers)if(l!=null&&l.row>row)l.row--;
                    e.draft.rows--;e.update();show();
                });
            }
        }
        e.button(page,"Close gaps within rows",false,()->{sheet.dismiss();apply(e,LayerPanel::compact);});
        e.button(page,"Alignment · "+e.stage.tolerance+" dp",false,()->{
            int n=e.stage.tolerance;n=n==0?3:n==3?5:n==5?10:0;e.stage.tolerance=n;
            e.prefs().edit().putInt("snapRange",n).apply();show();
        });
        sheet.show();
    }
    void grip(LinearLayout line,int row){
        TextView h=new TextView(e);h.setText("≡ "+row);h.setTextColor(e.palette.text);h.setGravity(Gravity.CENTER);
        line.addView(h,e.dp(52),e.dp(56));
        h.setOnTouchListener(new View.OnTouchListener(){
            float y;
            public boolean onTouch(View v,MotionEvent ev){
                switch(ev.getActionMasked()){
                    case 0:y=ev.getRawY();v.getParent().requestDisallowInterceptTouchEvent(true);break;
                    case 2:v.setTranslationY(ev.getRawY()-y);break;
                    case 1:int target=Math.max(1,Math.min(e.draft.rows,row-Math.round((ev.getRawY()-y)/e.dp(60))));
                        v.setTranslationY(0);reorder(row,target);break;
                    default:v.setTranslationY(0);
                }
                return true;
            }
        });
    }
    static void compact(Draft d)throws Exception{
        for(int r=1;r<=d.rows;r++){
            List<JSONObject> items=new ArrayList<>();
            for(JSONObject j:d.layers)if(j!=null&&j.optInt("row")==r)items.add(j);
            items.sort(Comparator.comparingInt(j->j.optInt("start")));
            int end=0;
            for(JSONObject j:items){
                if(!j.optBoolean("locked")&&j.optString("group").isEmpty()&&j.optInt("link",-1)<0)shift(j,end-j.optInt("start"));
                end=j.optInt("end",Integer.MAX_VALUE);
            }
        }
    }
    void tools(int i){
        if(sheet!=null)sheet.dismiss();
        Layer l=e.stage.layers[i];int r=l.row;
        LinearLayout p=e.column();sheet=e.panel("Row "+r+" · "+name(e,i),p);
        LinearLayout pair=e.row(p);
        e.button(pair,l.hidden?"Show":"Hide",false,()->{l.hidden=!l.hidden;e.update();show();});
        e.button(pair,l.locked?"Unlock":"Lock",false,()->{l.locked=!l.locked;e.update();show();});
        if(l.locked){sheet.show();return;}
        e.button(p,"Edit",true,()->{sheet.dismiss();e.editLayer(i);});
        EditText text=new EditText(e);text.setText(l.label);text.setHint("Layer name");text.setTextColor(e.palette.text);p.addView(text);
        e.button(p,"Rename",false,()->{l.label=text.getText().toString().trim();e.update();show();});
        pair=e.row(p);
        e.button(pair,"Front",false,()->reorder(r,e.draft.rows));e.button(pair,"↑",false,()->reorder(r,r+1));
        e.button(pair,"↓",false,()->reorder(r,r-1));e.button(pair,"Back",false,()->reorder(r,1));
        e.button(p,"Move asset to row…",false,()->{
            sheet.dismiss();LinearLayout menu=e.column();sheet=e.panel("Choose row",menu);
            for(int j=e.draft.rows;j>=1;j--){int dest=j;
                if(Rows.fits(e.stage.layers,l,dest))e.button(menu,"Row "+j,j==r,()->{l.row=dest;e.update();show();});
            }sheet.show();
        });
        if(i!=StackTools.ADJ){
            pair=e.row(p);
            e.button(pair,"Mirror H",l.flipX,()->{l.flipX=!l.flipX;e.update();tools(i);});
            e.button(pair,"Mirror V",l.flipY,()->{l.flipY=!l.flipY;e.update();tools(i);});
            e.button(p,l.link<0?"Link to clip at playhead":"Unlink clip "+(l.link+1),false,()->{
                l.link=l.link<0?e.draft.timeline.index(e.strip.getProgress()):-1;e.update();tools(i);
            });
            pair=e.row(p);
            e.button(pair,"Copy effects",false,()->{try{e.copiedFx=l.data();e.copiedVideo=Layer.video(i);e.toast("Effects copied");}catch(Exception ex){e.toast("Copy failed");}});
            e.button(pair,"Paste effects",false,()->{
                if(e.copiedFx==null||e.copiedVideo!=Layer.video(i)){e.toast("Copy from a compatible layer");return;}
                sheet.dismiss();apply(e,d->paste(d.layers[i],e.copiedFx));
            });
        }
        if(Layer.text(i))Captions.styles(e,p,sheet,i);
        pair=e.row(p);
        e.button(pair,"Duplicate",false,()->{sheet.dismiss();apply(e,d->duplicate(d,Collections.singleton(i)));});
        e.button(pair,"Delete",false,()->{sheet.dismiss();apply(e,d->delete(d,i));});
        sheet.show();
    }
    static void paste(JSONObject to,JSONObject from)throws Exception{
        for(String k:new String[]{"blur","mask","inverse","feather","opening","closing","fadeIn","fadeOut","alpha","flipX","flipY"})to.put(k,from.get(k));
        for(String k:new String[]{"key","tolerance","blend"})to.getJSONObject("fx").put(k,from.getJSONObject("fx").get(k));
    }
    void batch(){
        sheet.dismiss();LinearLayout p=e.column();sheet=e.panel(selected.size()+" selected",p);
        for(String action:new String[]{"Group","Ungroup","Move earliest to playhead","Hide","Show","Duplicate","Delete"}){
            e.button(p,action,false,()->{
                sheet.dismiss();apply(e,d->{
                    int min=Integer.MAX_VALUE;String group=UUID.randomUUID().toString();
                    for(int i:selected){
                        if(d.layers[i].optBoolean("locked"))throw new IllegalArgumentException("Unlock selected layers first");
                        min=Math.min(min,d.layers[i].optInt("start"));
                    }
                    if(action.equals("Duplicate")){duplicate(d,selected);return;}
                    for(int i:selected){
                        JSONObject j=d.layers[i];
                        switch(action){
                            case "Group":j.put("group",group);break;
                            case "Ungroup":j.put("group","");break;
                            case "Delete":delete(d,i);break;
                            case "Move earliest to playhead":shift(j,e.strip.getProgress()-min);break;
                            default:j.put("hidden",action.equals("Hide"));
                        }
                    }
                });
            });
        }
        sheet.show();
    }
    static void delete(Draft d,int i)throws JSONException{
        d.layers[i]=null;
        if(i==2)d.pip="";else if(i==Layer.SECOND)d.pip2="";else if(i==3)d.sticker="";else d.content(i,"");
        for(JSONObject j:d.layers)if(j!=null&&j.has("fx")&&j.getJSONObject("fx").optInt("parent",-1)==i)j.getJSONObject("fx").put("parent",-1);
    }
    static void duplicate(Draft d,Set<Integer> ids)throws Exception{
        Map<Integer,Integer> mapping=new HashMap<>(),rows=new TreeMap<>();
        Map<String,String> groups=new HashMap<>();
        List<Integer> sorted=new ArrayList<>(ids);sorted.sort(Comparator.comparingInt(i->d.layers[i].optInt("row")));
        for(int i:sorted){
            int slot=-1;
            for(int j=0;j<Layer.COUNT;j++)if(d.layers[j]==null&&
                (Layer.text(i)&&Layer.text(j)||Layer.picture(i)&&Layer.picture(j)&&d.content(j).isEmpty()||
                 Layer.video(i)&&Layer.video(j)||(i==3||i>=StackTools.FIRST&&i<StackTools.ADJ)&&j>=StackTools.FIRST&&j<StackTools.ADJ)){slot=j;break;}
            if(slot<0)throw new IllegalArgumentException("No free slot for this layer type");
            JSONObject copy=new JSONObject(d.layers[i].toString());
            int r=copy.getInt("row");
            if(!rows.containsKey(r)){
                if(d.rows==Rows.MAX)throw new IllegalArgumentException("Row limit reached");
                rows.put(r,++d.rows);
            }
            if(i==3)copy.put("label",d.sticker);
            copy.put("row",rows.get(r)).put("uid",UUID.randomUUID().toString());
            String g=copy.optString("group");
            if(!g.isEmpty())copy.put("group",groups.computeIfAbsent(g,k->UUID.randomUUID().toString()));
            d.layers[slot]=copy;mapping.put(i,slot);
            if(slot==2)d.pip=d.pip2;else if(slot==Layer.SECOND)d.pip2=d.pip;
            else d.content(slot,i==3?d.sticker:d.content(i));
        }
        for(int i:mapping.values()){
            JSONObject fx=d.layers[i].optJSONObject("fx");
            if(fx!=null&&mapping.containsKey(fx.optInt("parent",-1)))fx.put("parent",mapping.get(fx.optInt("parent")));
        }
    }
}
