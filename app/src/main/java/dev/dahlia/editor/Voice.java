package dev.dahlia.editor;

import android.app.Dialog;
import android.media.MediaRecorder;
import android.net.Uri;
import android.widget.*;
import java.io.File;

final class Voice {
    static final int REQUEST=394;
    final Editor e;
    final Draft target;
    MediaRecorder recorder;
    File file;
    Dialog box;
    Voice(Editor e){this.e=e;target=e.draft;}
    void start(){
        if(e.draft!=target||target==null||target.sounds.size()>=4){e.toast("A free audio track is needed.");return;}
        String mic=android.Manifest.permission.RECORD_AUDIO;
        if(e.checkSelfPermission(mic)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            e.requestPermissions(new String[]{mic},REQUEST);return;
        }
        e.pause();
        LinearLayout page=e.column();box=e.panel("Voice recording",page);
        e.label(page,"Record at "+e.time(e.strip.getProgress())+". Back cancels. Leaving Dahlia stops recording.",14,68);
        Chronometer timer=new Chronometer(e);timer.setTextColor(e.palette.text);timer.setGravity(17);timer.setTextSize(24);
        page.addView(timer,-1,e.dp(54));
        TextView action=e.button(page,"Start recording",true,()->{});
        action.setOnClickListener(v->{
            if(recorder!=null){finish(true);return;}
            try{
                file=File.createTempFile("voice-", ".m4a",e.getFilesDir());
                recorder=new MediaRecorder();
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                recorder.setAudioSamplingRate(44100);recorder.setAudioEncodingBitRate(128000);
                recorder.setOutputFile(file.getAbsolutePath());
                recorder.setOnErrorListener((r,a,b)->{if(r==recorder){finish(false);e.toast("Recording failed.");}});
                recorder.prepare();recorder.start();
                timer.setBase(android.os.SystemClock.elapsedRealtime());timer.start();
                action.setText("Stop and add voice");
            }catch(Exception ex){finish(false);e.toast("Could not start the microphone.");}
        });
        box.findViewById(android.R.id.button1).setOnClickListener(v->finish(true));
        box.setOnDismissListener(x->{timer.stop();if(recorder!=null)finish(false);if(e.voice==this)e.voice=null;});
        box.show();
    }
    void finish(boolean keep){
        MediaRecorder r=recorder;recorder=null;
        if(r!=null){
            try{r.stop();}catch(RuntimeException ex){if(keep)e.toast("Recording too short or unavailable.");keep=false;}
            finally{r.release();}
        }
        if(box!=null&&box.isShowing())box.dismiss();
        if(file!=null){
            if(keep&&target==e.draft&&file.length()>0)e.soundImport(Uri.fromFile(file));
            else file.delete();
            file=null;
        }
    }
}
