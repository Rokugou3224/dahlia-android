package dev.dahlia.editor;

import android.app.AlertDialog;
import org.json.*;
import java.util.*;

/** Only touches detached export JSON. The last pose wins at a merged position. */
final class Legacy {
    int shifted, merged;
    Object convert(Object value)throws JSONException{
        if(value instanceof JSONObject){
            JSONObject o=(JSONObject)value;
            for(Iterator<String> it=o.keys();it.hasNext();){String k=it.next();o.put(k,convert(o.get(k)));}
        }else if(value instanceof JSONArray){
            JSONArray a=(JSONArray)value;
            if(Keys.TAG.equals(a.opt(1)) && a.optJSONArray(0)!=null){
                TreeMap<Long,JSONArray> rows=new TreeMap<>();
                for(int i=2;i<a.length();i++){
                    JSONArray row=a.getJSONArray(i);
                    long time=row.getLong(0),slot=Math.round(time/(double)Keys.UNIT);
                    if(slot*Keys.UNIT!=time)shifted++;
                    if(rows.put(slot,row.put(0,slot))!=null)merged++;
                }
                JSONArray out=new JSONArray().put(a.get(0));
                for(JSONArray row:rows.values())out.put(row);
                return out;
            }
            for(int i=0;i<a.length();i++)a.put(i,convert(a.get(i)));
        }
        return value;
    }
    void confirm(Editor e,Runnable next){
        if(shifted+merged==0){next.run();return;}
        new AlertDialog.Builder(e).setTitle("Export for Dahlia 17.0?")
            .setMessage("Keys with rounded timing: "+shifted+"\nKeys merged: "+merged+
            "\nThe last pose at each position wins. Your original stays unchanged.")
            .setNegativeButton("Cancel",null).setPositiveButton("Export copy",(d,w)->next.run()).show();
    }
}
