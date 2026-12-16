package dev.dahlia.editor;

import android.app.Dialog;
import android.widget.*;
import android.graphics.Color;
import java.util.*;

final class QuickEdits {
    static int frame(int ms,int fps){return (int)(((long)ms*fps+500)/1000);}
    static int step(int ms,int fps,int direction,int duration){
        long n=frame(ms,fps);
        return (int)Math.max(0,Math.min(duration-1,Math.round((n+direction)*1000d/fps)));
    }

    static Timeline repair(Timeline t,String uri,Timeline.Clip replacement){
        ArrayList<Timeline.Clip> clips=new ArrayList<>();
        for(Timeline.Clip c:t.clips){
            if(!uri.equals(c.uri)){clips.add(c);continue;}
            if(c.photo()!=replacement.photo() || (!c.photo() && replacement.to<c.to))
                throw new IllegalArgumentException("Choose the same media type with enough footage for every cut.");
            clips.add(new Timeline.Clip(replacement.uri,c.from,c.to,replacement.mime,c.speed,c.rotation,c.mute,c.fill,c.fadeIn,c.fadeOut,c.shiftX,c.shiftY,c.followPitch,c.look));
        }
        return new Timeline(clips);
    }
    static Timeline apply(Timeline t,BitSet selected,String operation,int source,boolean[] options){
        if(selected.isEmpty())throw new IllegalArgumentException("Select at least one clip.");
        Timeline.Clip style=t.clips.get(source);
        ArrayList<Timeline.Clip> rest=new ArrayList<>(), group=new ArrayList<>();
        for(int i=0;i<t.clips.size();i++){
            Timeline.Clip c=t.clips.get(i);
            if(!selected.get(i)){rest.add(c);continue;}
            if(operation.equals("Apply")){
                rest.add(c.with(c.speed,options[0]?style.rotation:c.rotation,
                    options[3]&&!c.photo()&&!style.photo()?style.mute:c.mute,
                    options[1]?style.fill:c.fill,options[2]?style.fadeIn:c.fadeIn,options[2]?style.fadeOut:c.fadeOut));
            }else{
                group.add(c);
                if(operation.equals("Duplicate"))rest.add(c);
            }
        }
        switch(operation){
            case "To start": rest.addAll(0,group);break;
            case "To end": rest.addAll(group);break;
            case "Duplicate": rest.addAll(selected.length(),group);break;
            case "Apply":case "Delete":break;
            default: throw new IllegalArgumentException("Unknown action");
        }
        return new Timeline(rest);
    }
    static CheckBox check(Editor e,LinearLayout list,String text,boolean on){
        CheckBox box=new CheckBox(e);
        box.setText(text);box.setTextSize(15);box.setTextColor(e.palette.text);box.setButtonTintList(android.content.res.ColorStateList.valueOf(e.palette.accent));
        box.setMinHeight(e.dp(48));box.setChecked(on);list.addView(box,-1,-2);return box;
    }
    static void show(Editor e,boolean copy){
        e.pause();
        Timeline t=e.draft.timeline;
        int source=t.index(e.strip.getProgress());
        LinearLayout page=e.column();
        Dialog sheet=e.panel(copy?"Copy adjustments":"Select clips",page);
        boolean[] options={true,true,true,false};
        if(copy){
            e.label(page,"Copy from clip "+(source+1)+" to the checked clips below.",15,44);
            String[] labels={"Rotation","Crop or fit","Fades","Mute state"};
            for(int i=0;i<(t.clips.get(source).photo()?3:4);i++){
                int k=i;
                check(e,page,labels[i],options[i]).setOnCheckedChangeListener((v,b)->options[k]=b);
            }
        }else e.label(page,"Titles, overlays and audio stay at their project times.",14,42);
        BitSet selected=new BitSet();
        ArrayList<CheckBox> boxes=new ArrayList<>();
        LinearLayout actions=e.row(page);
        e.button(actions,"Select all",false,()->{for(CheckBox b:boxes)b.setChecked(true);});
        e.button(actions,"Clear",false,()->{for(CheckBox b:boxes)b.setChecked(false);});
        for(int i=0;i<t.clips.size();i++){
            if(copy && i==source)continue;
            int k=i;
            Timeline.Clip c=t.clips.get(i);
            CheckBox box=check(e,page,(c.photo()?"Photo ":"Clip ")+(i+1)+"     "+e.time(t.offsets[i]),false);
            boxes.add(box);box.setOnCheckedChangeListener((v,b)->selected.set(k,b));
            box.setChecked(i==source);
        }
        if(boxes.isEmpty()){e.toast("Add another clip first.");return;}
        for(String[] row:copy?new String[][]{{"Apply"}}:new String[][]{{"To start","To end"},{"Duplicate","Delete"}}){
            LinearLayout line=e.row(page);
            for(String action:row)e.button(line,action,copy,()->{
                try{
                    Timeline next=apply(t,selected,action,source,options);
                    int index=action.equals("To start")?0:action.equals("To end")?next.clips.size()-selected.cardinality():
                        action.equals("Duplicate")?selected.length():Math.min(selected.nextSetBit(0),next.clips.size()-1);
                    sheet.dismiss();e.change(next,copy?e.strip.getProgress():next.offsets[index]);
                }catch(IllegalArgumentException ex){e.toast(ex.getMessage());}
            });
        }
        sheet.show();
    }
}
