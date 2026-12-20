package dev.dahlia.editor;

import java.util.*;
import org.json.*;

/** A session stores compact project snapshots, never players or decoded bitmaps. */
final class Journal {
    final Deque<String> past=new ArrayDeque<>(),future=new ArrayDeque<>();
    // Keep a single large edit undoable, but avoid retaining 50 large project copies.
    static final int HISTORY_CHARS=2*1024*1024;
    private String state,signature;
    private void trim(Deque<String> entries){
        int size=0;
        for(String json:entries)size+=json.length();
        while(entries.size()>1 && (entries.size()>50 || size>HISTORY_CHARS))
            size-=entries.removeLast().length();
    }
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
            trim(past);
        }
        signature=next;state=json;
        return changed;
    }
    Draft step(String id,boolean forward)throws JSONException{
        Deque<String> from=forward?future:past;
        if(from.isEmpty())return null;
        Draft d=Draft.read(id,from.peek());
        Deque<String> dest=forward?past:future;
        dest.push(state);trim(dest);
        state=from.pop();signature=key(state);
        return d;
    }
}
