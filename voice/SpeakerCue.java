package pin.live;

import android.content.Context;
import android.media.*;
import android.os.Handler;
import android.os.SystemClock;
import java.util.function.Consumer;

/** No route or volume changes. Never opens AudioRecord. */
final class SpeakerCue implements AutoCloseable {
    private final AudioManager audio;
    private final Handler handler;
    private final Runnable poll=this::check;
    private AudioTrack tone;
    private Cue cue;
    private Consumer<Boolean> done;
    SpeakerCue(Context context,Handler handler){
        this.audio=context.getSystemService(AudioManager.class);
        this.handler=handler;
    }
    private boolean audible(){
        return audio!=null && !audio.isStreamMute(AudioManager.STREAM_MUSIC)
            && audio.getStreamVolume(AudioManager.STREAM_MUSIC)>0;
    }
    void play(boolean rising,Consumer<Boolean> callback){
        close();
        done=callback;
        try{
            if(!audible())throw new IllegalStateException();
            short[] pcm=Cue.samples(rising);
            tone=new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(Cue.RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length*2).build();
            if(tone.write(pcm,0,pcm.length)!=pcm.length)throw new IllegalStateException();
            cue=new Cue(SystemClock.elapsedRealtime());
            tone.play();
            if(!handler.postDelayed(poll,20))throw new IllegalStateException();
        }catch(RuntimeException failure){complete(false);}
    }
    private void check(){
        if(tone==null)return;
        int state;
        try{
            AudioDeviceInfo route=tone.getRoutedDevice();
            state=cue.check(SystemClock.elapsedRealtime(),audible(),
                route!=null && route.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                tone.getPlaybackHeadPosition());
        }catch(RuntimeException failure){state=Cue.FAILED;}
        if(state==Cue.PENDING && handler.postDelayed(poll,20))return;
        complete(state==Cue.PLAYED);
    }
    private void complete(boolean ok){
        Consumer<Boolean> callback=done;
        close();
        if(callback!=null)callback.accept(ok);
    }
    public void close(){
        handler.removeCallbacks(poll);
        done=null;
        AudioTrack old=tone;
        tone=null;
        if(old!=null)old.release();
    }
}
