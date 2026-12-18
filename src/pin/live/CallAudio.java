package pin.live;

import android.media.AudioAttributes;
import java.lang.reflect.Field;
import java.util.function.IntPredicate;
import org.webrtc.audio.JavaAudioDeviceModule;

/** Per-call playback controls only. Never change a system stream or the microphone. */
final class CallAudio {
    private CallAudio(){}

    static AudioAttributes playback(){
        return new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build();
    }

    // The pinned WebRTC AAR owns this field. No reflection on Android framework internals.
    static Field playoutField()throws ReflectiveOperationException{
        Class<?> out=JavaAudioDeviceModule.class.getField("audioOutput").getType();
        Field f=out.getDeclaredField("audioTrack");
        if(f.getType()!=android.media.AudioTrack.class)throw new NoSuchFieldException();
        f.setAccessible(true);
        return f;
    }
    static boolean playout(JavaAudioDeviceModule module,int percent){
        try{
            android.media.AudioTrack audio=(android.media.AudioTrack)playoutField().get(module.audioOutput);
            return audio!=null && audio.getPlayState()==android.media.AudioTrack.PLAYSTATE_PLAYING
                && audio.setVolume(percent/100f)==android.media.AudioTrack.SUCCESS;
        }catch(ReflectiveOperationException | RuntimeException unavailable){return false;}
    }
    // Android per-track gain attenuates. Only the portion above unity needs WebRTC boost.
    static boolean change(int before,int target,IntPredicate playback,IntPredicate boost){
        if(target<20 || target>140)return false;
        if(target<=100){
            if(before>100 && !boost.test(100))return false;
            if(playback.test(target))return true;
            if(before>100)boost.test(before);
            return false;
        }
        if(before<100 && !playback.test(100))return false;
        if(boost.test(target))return true;
        boost.test(Math.max(100,before));
        if(before<100)playback.test(before);
        return false;
    }
}
