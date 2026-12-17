package dev.dahlia.editor;

import android.content.res.ColorStateList;
import android.os.Build;
import android.text.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

final class Feedback {
    static final String URL_STRING="https://dahlia-feedback-api.chase-ayim.workers.dev/feedback";
    final PreferencesPage page;
    final Editor e;
    final boolean bug;
    EditText title,body;
    TextView send,status;
    CheckBox device;
    Feedback(PreferencesPage p,boolean bug){page=p;e=p.e;this.bug=bug;}
    EditText field(String label,String hint,int max,int lines){
        page.section(label);
        EditText input=new EditText(e);input.setHint(hint);input.setTextColor(e.palette.text);
        input.setHintTextColor(e.palette.muted);input.setTextSize(16);
        input.setBackground(page.box(e.palette.card,16));
        input.setPadding(e.dp(14),e.dp(14),e.dp(14),e.dp(14));
        input.setSingleLine(lines==1);input.setMinLines(lines);input.setMaxLines(lines+2);
        input.setGravity(android.view.Gravity.START|android.view.Gravity.TOP);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        page.content.addView(input,-1,-2);
        TextView counter=page.label(page.content,"0 / "+max,12,e.palette.muted,500);
        counter.setGravity(android.view.Gravity.END);
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable value){counter.setText(value.length()+" / "+max);}
        });
        return input;
    }
    void showReport(String report){
        page.page("Review benchmark",page::main);
        page.note("Send this report and app version to Roku’s Greenhouse inbox as a suggestion. Remove device details below if you prefer. Cloudflare uses your IP address to limit spam.");
        title=field("Title","",120,1);title.setText("Dahlia Bloom benchmark");
        body=field("Report","",3000,10);body.setText(report);
        device=new CheckBox(e);
        status=page.label(page.content,"",14,e.palette.accent,700);
        send=e.button(page.content,"Send benchmark",true,this::submit);
    }
    void show(){
        page.page(bug?"Report a bug":"Suggest a feature",page::main);
        page.note(bug?"What went wrong while editing?":"What would you like to make with Dahlia?");
        title=field("Title",bug?"Example: Audio skips after a split":"Example: Pin my favorite projects",120,1);
        body=field(bug?"Steps and what happened":"How would you use it?",bug?"What did you do? What did you expect?":"Describe your idea and why it helps.",3000,4);
        device=QuickEdits.check(e,page.content,"Include "+Build.MODEL+" and Android "+Build.VERSION.RELEASE,false);
        page.note("Send your text and Dahlia version to Roku’s Greenhouse inbox via Cloudflare. Your IP address is used to limit spam. No project files are sent. Leave out passwords and personal information.");
        status=page.label(page.content,"",14,e.palette.accent,700);
        send=e.button(page.content,bug?"Send bug report":"Send suggestion",true,this::submit);
    }
    static JSONObject payload(boolean bug,String title,String body,String version,boolean device)throws JSONException{
        JSONObject data=new JSONObject().put("type",bug?"bug":"suggestion").put("title",title.trim())
            .put("description",body.trim()).put("app_version",version);
        if(device)data.put("device_model",Build.MODEL).put("android_version",Build.VERSION.RELEASE);
        return data;
    }
    void submit(){
        if(page.sending)return;
        for(EditText f:new EditText[]{title,body})if(f.getText().toString().trim().isEmpty()){
            f.setError("Please fill this in");f.requestFocus();return;
        }
        final String json;
        try{json=payload(bug,title.getText().toString(),body.getText().toString(),page.version(),device.isChecked()).toString();}
        catch(JSONException ex){status.setText("Check your text and try again.");return;}
        busy(true);status.setText("Sending…");
        e.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(send.getWindowToken(),0);
        e.io.execute(()->{
            int code=post(json);
            e.main.post(()->{
                if(!page.d.isShowing()||e.isDestroyed())return;
                busy(false);
                if(code==201){
                    page.page("Feedback sent",page::main);
                    page.section("Thank you for helping Dahlia grow.");
                    page.note("Your "+(bug?"bug report":"suggestion")+" is in Roku’s inbox.");
                    e.button(page.content,"Done",true,page.d::dismiss);
                }else status.setText(message(code));
            });
        });
    }
    void busy(boolean b){
        page.sending=b;send.setEnabled(!b);title.setEnabled(!b);body.setEnabled(!b);device.setEnabled(!b);
        send.setAlpha(b?.45f:1f);
    }
    static String message(int code){
        if(code==429)return "Too many reports. Wait a minute before trying again.";
        if(code==400||code==413)return "Check the title and shorten the description.";
        if(code==503)return "Feedback is temporarily unavailable. Try again later.";
        return "Delivery unconfirmed. Check your connection. Retrying may send a duplicate.";
    }
    static int post(String json){
        HttpURLConnection conn=null;
        try{
            conn=(HttpURLConnection)new URL(URL_STRING).openConnection();
            conn.setConnectTimeout(9000);conn.setReadTimeout(12000);
            conn.setUseCaches(false);conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("POST");conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type","application/json; charset=UTF-8");
            byte[] bytes=json.getBytes(StandardCharsets.UTF_8);conn.setFixedLengthStreamingMode(bytes.length);
            try(OutputStream out=conn.getOutputStream()){out.write(bytes);}
            int code=conn.getResponseCode();
            if(code!=201)return code;
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream buffer=new ByteArrayOutputStream()){
                byte[] block=new byte[1024];int n;
                while((n=in.read(block))!=-1){if(buffer.size()+n>4096)return 0;buffer.write(block,0,n);}
                return new JSONObject(buffer.toString("UTF-8")).optBoolean("success")?201:0;
            }
        }catch(Exception ex){return 0;}
        finally{if(conn!=null)conn.disconnect();}
    }
}
