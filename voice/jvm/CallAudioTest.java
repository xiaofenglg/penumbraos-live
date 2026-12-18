package pin.live;

import android.media.AudioAttributes;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.assertEquals;

/** Live playback must use the same usage as the speaker cue. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=32)
public class CallAudioTest {
    @Test public void pinnedLibraryExposesItsOwnPlayoutTrack()throws Exception{
        assertEquals(android.media.AudioTrack.class,CallAudio.playoutField().getType());
    }
    @Test public void moduleAppliesOnlyToAPlayingOutput()throws Exception{
        org.webrtc.audio.JavaAudioDeviceModule module=org.webrtc.audio.JavaAudioDeviceModule
            .builder(org.robolectric.RuntimeEnvironment.getApplication()).createAudioDeviceModule();
        android.media.AudioTrack sink=new android.media.AudioTrack.Builder()
            .setAudioAttributes(CallAudio.playback())
            .setAudioFormat(new android.media.AudioFormat.Builder()
                .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(48000).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(9600).build();
        try{
            assertEquals(false,CallAudio.playout(module,60));
            CallAudio.playoutField().set(module.audioOutput,sink);
            assertEquals(false,CallAudio.playout(module,60));
            sink.play();
            assertEquals(true,CallAudio.playout(module,60));
            sink.stop();
            assertEquals(false,CallAudio.playout(module,60));
        }finally{
            CallAudio.playoutField().set(module.audioOutput,null);
            sink.release();
            module.release();
        }
    }
    @Test public void loweringVoiceDoesNotRequireWebRtcReceiver(){
        java.util.List<Integer> levels=new java.util.ArrayList<>();
        assertEquals(true,CallAudio.change(100,60,levels::add,ignored->{throw new AssertionError();}));
        assertEquals(java.util.Arrays.asList(60),levels);
        assertEquals(false,CallAudio.change(60,20,ignored->false,ignored->true));
    }
    @Test public void crossingUnityRestoresOldGainOnFailure(){
        java.util.List<Integer> gains=new java.util.ArrayList<>();
        assertEquals(false,CallAudio.change(60,140,gains::add,g->{gains.add(-g);return false;}));
        assertEquals(java.util.Arrays.asList(100,-140,-100,60),gains);
        gains.clear();
        assertEquals(true,CallAudio.change(140,60,gains::add,g->gains.add(-g)));
        assertEquals(java.util.Arrays.asList(-100,60),gains);
    }
    @Test public void playbackUsesMediaSpeech(){
        AudioAttributes audio=CallAudio.playback();
        assertEquals(AudioAttributes.USAGE_MEDIA, audio.getUsage());
        assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH, audio.getContentType());
    }
}
