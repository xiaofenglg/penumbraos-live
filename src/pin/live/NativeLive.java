package pin.live;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;
import org.webrtc.*;
import org.webrtc.audio.JavaAudioDeviceModule;

/** One instance per system host. All entry points require the supplied looper. */
public final class NativeLive implements AutoCloseable {
    public interface Hardware {
        /** Include mic permission, audio focus, routing, temperature and network. */
        boolean ready();
        /** Check the selected host indicator. Foreground display mode requires a committed visible frame. */
        boolean setAndVerify(boolean on);
        default void recording(){}
        default void volumeChanged(int level){}
        default void releaseFocus(){}
    }
    private final Handler loop;
    private final Hardware hardware;
    private final class Ports implements DeviceHost.Board, DeviceHost.Media {
        public boolean ready(){return !disposed && hardware.ready();}
        public boolean indicator(boolean on){return hardware.setAndVerify(on);}
        public void schedule(long id,long when){NativeLive.this.schedule(id,when);}
        public void open(long id){NativeLive.this.open(id);}
        public void start(long id){NativeLive.this.start(id);}
        public void end(long id){NativeLive.this.end(id);}
    }
    private final Ports ports=new Ports();
    private final DeviceHost host=new DeviceHost(ports,ports);
    private final ExecutorService network=Executors.newSingleThreadExecutor();
    private final Context app;
    interface Credential { byte[] read() throws IOException; }
    private final Credential credential;
    private Link current, finishing;
    private void releaseFinishing(){
        Link old=finishing;
        finishing=null;
        if(old!=null)old.release();
    }
    private Runnable watch;
    private boolean disposed;
    private static long now(){return SystemClock.elapsedRealtime();}
    private void checkThread(){
        if(Looper.myLooper()!=loop.getLooper())throw new IllegalStateException("Wrong host thread");
    }
    NativeLive(Context context,Handler loop,Hardware hardware,Credential credential){
        this.loop=loop;this.hardware=hardware;
        checkThread();
        this.credential=java.util.Objects.requireNonNull(credential);
        app=context.getApplicationContext();
        initialize(app);
    }
    private static boolean initialized;
    private static synchronized void initialize(Context context){
        if(initialized)return;
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions
                .builder(context).createInitializationOptions());
        initialized=true;
    }
    public void enable(boolean value){checkThread();host.enable(value && !disposed);}
    public boolean gesture(String kind,int fingers,long serial){
        checkThread();return !disposed && host.gesture(kind,fingers,serial,now());
    }
    public void safetyChanged(){checkThread();if(current!=null)host.tick(current.id,now());}
    private void schedule(long id,long deadline){
        if(watch!=null)loop.removeCallbacks(watch);
        watch=()->host.tick(id,now());
        if(!loop.postDelayed(watch,Math.min(1000,Math.max(0,deadline-now()))))
            throw new IllegalStateException("Host loop stopped");
    }
    private void open(long id){
        releaseFinishing();
        current=new Link(id);
        current.begin();
    }
    private void start(long id){
        Link link=current;
        if(link==null || link.id!=id)throw new IllegalStateException("Stale call");
        link.duplex.request(now());
        if(!loop.postDelayed(link.audioTimeout,5000))throw new IllegalStateException("No audio watchdog");
        link.pc.setAudioPlayout(true);
        link.pc.setAudioRecording(true);
        if(!link.track.setEnabled(true))throw new IllegalStateException("Audio track unavailable");
    }
    private void end(long id){
        if(watch!=null)loop.removeCallbacks(watch);
        Link old=current;
        if(old==null || old.id!=id)return;
        current=null;
        try{old.stop();}finally{hardware.releaseFocus();}
    }
    public void close(){
        checkThread();
        if(disposed)return;
        disposed=true;
        try{host.enable(false);}
        finally{try{releaseFinishing();}finally{network.shutdownNow();}}
    }
    private final class Link implements PeerConnection.Observer,DataChannel.Observer {
        final long id;
        final DuplexCheck duplex=new DuplexCheck();
        final Runnable audioTimeout=()->{if(current==this && !duplex.working(now()))fail();};
        JavaAudioDeviceModule module;
        PeerConnectionFactory factory;
        PeerConnection pc;
        DataChannel dc;
        AudioSource source;
        AudioTrack track;
        final CallVolume volume=new CallVolume();
        final Runnable applyVolume=this::adjustVolume;
        final Runnable discardPartial=volume::clear;
        void adjustVolume(){
            int level=volume.take();
            if(level<0 || current!=this || stopped || !started)return;
            boolean ok=CallAudio.change(volume.current(),level,
                n->CallAudio.playout(module,n),this::boost);
            if(ok)volume.applied(level);
            hardware.volumeChanged(ok?level:-1);
        }
        boolean boost(int level){
            try{
                for(RtpReceiver receiver:pc.getReceivers()){
                    MediaStreamTrack remote=receiver.track();
                    if(remote instanceof AudioTrack){
                        AudioTrack output=(AudioTrack)remote;
                        output.setVolume(level/100.0);
                        return Math.abs(output.getVolume()-level/100.0)<0.005;
                    }
                }
            }catch(RuntimeException unavailable){return false;}
            return false;
        }
        final LiveSearch search=new LiveSearch();
        final Runnable checkSearch=this::updateSearch;
        void updateSearch(){
            loop.removeCallbacks(checkSearch);
            if(current!=this || stopped || !started)return;
            String instruction=search.poll(now());
            if(instruction!=null)send(instruction);
            if(search.waiting())loop.postDelayed(checkSearch,500);
        }
        boolean sent,started;
        volatile boolean stopped;
        Link(long id){this.id=id;}
        void onLoop(Runnable action){
            loop.post(()->{
                if(current!=this)return;
                try{action.run();}
                catch(RuntimeException failure){host.event(id,"error",null,now());}
            });
        }
        void fail(){onLoop(()->host.event(id,"error",null,now()));}
        void audioStarted(boolean input){
            final long timestamp=now();
            onLoop(()->{
                int state=duplex.signal(input,timestamp);
                if(state==DuplexCheck.FAULT){fail();return;}
                if(state==DuplexCheck.READY){
                    loop.removeCallbacks(audioTimeout);
                    if(!hardware.ready() || !hardware.setAndVerify(true)){fail();return;}
                    hardware.recording();
                    module.setMicrophoneMute(false);
                    module.setSpeakerMute(false);
                }
            });
        }
        JavaAudioDeviceModule makeAudio(){
            return JavaAudioDeviceModule.builder(app)
                .setAudioAttributes(CallAudio.playback())
                .setEnableVolumeLogger(false)
                .setUseHardwareAcousticEchoCanceler(JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported())
                .setUseHardwareNoiseSuppressor(JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported())
                .setAudioRecordStateCallback(new JavaAudioDeviceModule.AudioRecordStateCallback(){
                    public void onWebRtcAudioRecordStart(){audioStarted(true);}
                    public void onWebRtcAudioRecordStop(){fail();}
                })
                .setAudioTrackStateCallback(new JavaAudioDeviceModule.AudioTrackStateCallback(){
                    public void onWebRtcAudioTrackStart(){audioStarted(false);}
                    public void onWebRtcAudioTrackStop(){fail();}
                })
                .setAudioRecordErrorCallback(new JavaAudioDeviceModule.AudioRecordErrorCallback(){
                    public void onWebRtcAudioRecordInitError(String ignored){fail();}
                    public void onWebRtcAudioRecordStartError(JavaAudioDeviceModule.AudioRecordStartErrorCode code,String ignored){fail();}
                    public void onWebRtcAudioRecordError(String ignored){fail();}
                })
                .setAudioTrackErrorCallback(new JavaAudioDeviceModule.AudioTrackErrorCallback(){
                    public void onWebRtcAudioTrackInitError(String ignored){fail();}
                    public void onWebRtcAudioTrackStartError(JavaAudioDeviceModule.AudioTrackStartErrorCode code,String ignored){fail();}
                    public void onWebRtcAudioTrackError(String ignored){fail();}
                }).createAudioDeviceModule();
        }
        void begin(){
            module=makeAudio();
            module.setMicrophoneMute(true);
            module.setSpeakerMute(true);
            factory=PeerConnectionFactory.builder().setAudioDeviceModule(module).createPeerConnectionFactory();
            PeerConnection.RTCConfiguration cfg=new PeerConnection.RTCConfiguration(Collections.emptyList());
            cfg.sdpSemantics=PeerConnection.SdpSemantics.UNIFIED_PLAN;
            pc=factory.createPeerConnection(cfg,this);
            if(pc==null)throw new IllegalStateException("No peer");
            pc.setAudioRecording(false);
            pc.setAudioPlayout(false);
            source=factory.createAudioSource(new MediaConstraints());
            track=factory.createAudioTrack("voice",source);
            if(!track.setEnabled(false))throw new IllegalStateException("Cannot mute");
            pc.addTrack(track,Collections.singletonList("pin"));
            dc=pc.createDataChannel("oai-events",new DataChannel.Init());
            dc.registerObserver(this);
            pc.createOffer(new Description(),new MediaConstraints());
        }
        private final class Description implements SdpObserver {
            public void onCreateSuccess(SessionDescription s){onLoop(()->pc.setLocalDescription(this,s));}
            public void onSetSuccess(){onLoop(()->{
                if(pc.iceGatheringState()==PeerConnection.IceGatheringState.COMPLETE)exchange();
            });}
            public void onCreateFailure(String reason){fail();}
            public void onSetFailure(String reason){fail();}
        }
        void exchange(){
            if(sent||pc.getLocalDescription()==null)return;
            sent=true;
            String sdp=pc.getLocalDescription().description;
            network.execute(()->{
                try{
                    String answer=DirectSession.connect(credential,sdp,()->stopped);
                    onLoop(()->pc.setRemoteDescription(new Description(),
                        new SessionDescription(SessionDescription.Type.ANSWER,answer)));
                }catch(Exception error){fail();}
            });
        }
        boolean send(String json){
            return dc.state()==DataChannel.State.OPEN && dc.send(new DataChannel.Buffer(ByteBuffer.wrap(json.getBytes(StandardCharsets.UTF_8)),false));
        }
        public void onMessage(DataChannel.Buffer buffer){
            if(buffer.binary||buffer.data.remaining()>65536)return;
            String json=StandardCharsets.UTF_8.decode(buffer.data).toString();
            loop.post(()->{
                if(current!=this && finishing!=this)return;
                JSONObject msg;
                try{msg=new JSONObject(json);}catch(Exception bad){fail();return;}
                String type=msg.optString("type");
                if(finishing==this){
                    if("session.closed".equals(type) || "error".equals(type))releaseFinishing();
                    return;
                }
                if(started && volume.receive(msg)){
                    loop.removeCallbacks(applyVolume);
                    loop.removeCallbacks(discardPartial);
                    loop.postDelayed(applyVolume,1000);
                    loop.postDelayed(discardPartial,4000);
                }
                if(search.handle(msg,now())){updateSearch();return;}
                if("session.started".equals(type)){started=true;updateSearch();}
                if("session.closed".equals(type) || "error".equals(type))started=false;
                Object fragment=msg.opt("delta");
                try{host.event(id,type,fragment instanceof String?(String)fragment:null,now());}
                catch(RuntimeException failure){fail();}
            });
        }
        private final Runnable closeTimeout=()->{if(finishing==this)releaseFinishing();};
        void stop(){
            stopped=true;
            loop.removeCallbacks(checkSearch);
            search.close();
            loop.removeCallbacks(applyVolume);
            loop.removeCallbacks(discardPartial);
            volume.clear();
            loop.removeCallbacks(audioTimeout);
            try{
                if(module!=null){module.setMicrophoneMute(true);module.setSpeakerMute(true);}
                if(track!=null)track.setEnabled(false);
                if(pc!=null){pc.setAudioRecording(false);pc.setAudioPlayout(false);}
                // Keep only signalling alive briefly for the final receipt. Never delay local mute.
                if(started && dc!=null && send("{\"type\":\"session.close\"}")
                    && !disposed && loop.postDelayed(closeTimeout,3000))finishing=this;
            }finally{if(finishing!=this)release();}
        }
        void release(){
            loop.removeCallbacks(closeTimeout);
            try{if(dc!=null){dc.unregisterObserver();dc.dispose();}}
            finally{
                try{if(pc!=null)pc.dispose();}
                finally{
                    try{
                        if(track!=null)track.dispose();
                        if(source!=null)source.dispose();
                    }finally{
                        try{if(factory!=null)factory.dispose();}
                        finally{if(module!=null)module.release();}
                    }
                }
            }
        }
        public void onConnectionChange(PeerConnection.PeerConnectionState s){
            if(s==PeerConnection.PeerConnectionState.FAILED||s==PeerConnection.PeerConnectionState.DISCONNECTED
                ||s==PeerConnection.PeerConnectionState.CLOSED)fail();
        }
        public void onStateChange(){onLoop(()->{if(dc.state()==DataChannel.State.CLOSED)fail();});}
        public void onIceGatheringChange(PeerConnection.IceGatheringState s){
            if(s==PeerConnection.IceGatheringState.COMPLETE)onLoop(this::exchange);
        }
        public void onBufferedAmountChange(long n){}
        public void onSignalingChange(PeerConnection.SignalingState s){}
        public void onIceConnectionChange(PeerConnection.IceConnectionState s){}
        public void onIceConnectionReceivingChange(boolean b){}
        public void onIceCandidate(IceCandidate c){}
        public void onIceCandidatesRemoved(IceCandidate[] c){}
        public void onAddStream(MediaStream s){}
        public void onRemoveStream(MediaStream s){}
        public void onDataChannel(DataChannel d){}
        public void onRenegotiationNeeded(){}
    }
}
