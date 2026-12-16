package dev.dahlia.editor;

import java.util.*;
import org.json.*;

/** A session stores compact project snapshots, never players or decoded bitmaps. */
final class Journal {
    final Deque<String> past=new ArrayDeque<>(),future=new ArrayDeque<>();
    private String state,signature;
    private String key(String json)throws JSONException{
        JSONObject o=new JSONObject(json);
        o.remove("cursor");o.remove("updated");
        return o.toString();
    }
    boolean record(String json)throws JSONException{
        String next=key(json);
        boolean changed=!next.equals(signature);
        if(state!=null && changed){
            past.push(state);future.clear();
            if(past.size()>50)past.removeLast();
        }
        signature=next;state=json;
        return changed;
    }
    Draft step(String id,boolean forward)throws JSONException{
        Deque<String> from=forward?future:past;
        if(from.isEmpty())return null;
        Draft d=Draft.read(id,from.peek());
        (forward?past:future).push(state);
        state=from.pop();signature=key(state);
        return d;
    }
}
