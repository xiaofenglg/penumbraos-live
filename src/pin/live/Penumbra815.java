package pin.live;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Handler;
import android.os.PowerManager;
import android.os.UserManager;
import java.util.Arrays;

/** Construct on a dedicated running host Handler. No permission requests or global route changes. */
public final class Penumbra815 implements AutoCloseable {
    public interface Controls {
        /** Host must confirm active foreground capture eligibility, route and physical safety. */
        boolean captureAllowed();
        boolean setAndVerifyIndicator(boolean on);
        default void recording(){}
        default void volumeChanged(int level){}
    }
    public interface Device extends Controls {
        String arcos();
        String systemInjector();
    }
    interface Display extends Controls {
        void recording();
    }
    private final Context app;
    private final Handler loop;
    private final Controls device;
    private final AudioManager audio;
    private final PinVault vault;
    private final CallAwake awake;
    private final Release815 policy;
    private final NativeLive live;
    private AudioFocusRequest request;
    private boolean lost;
    private long generation;

    public Penumbra815(Context context,Handler handler,Device board){
        this(context,handler,(Controls)board);
    }
    static Penumbra815 foreground(Context context,Handler handler,Display screen){
        return new Penumbra815(context,handler,(Controls)screen);
    }
    private Penumbra815(Context context,Handler handler,Controls board){
        app=context.getApplicationContext();
        loop=handler;
        device=board;
        vault=new PinVault(app);
        if(board instanceof Device){
            PowerManager.WakeLock lock=app.getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"pin.live:call");
            lock.setReferenceCounted(false);
            awake=new CallAwake(new CallAwake.Lock(){
                public boolean held(){return lock.isHeld();}
                public void acquire(long timeout){lock.acquire(timeout);}
                public void release(){lock.release();}
            });
        }else awake=null;
        audio=app.getSystemService(AudioManager.class);
        policy=new Release815(new AndroidPlatform());
        if(!compatible())throw new IllegalStateException("Unverified PenumbraOS runtime");
        live=new NativeLive(app,loop,new NativeLive.Hardware(){
            public boolean ready(){return policy.ready();}
            public boolean setAndVerify(boolean on){return policy.indicate(on);}
            public void recording(){device.recording();}
            public void volumeChanged(int level){device.volumeChanged(level);}
            public void releaseFocus(){policy.release();}
        },vault::read);
    }
    private String version(String name) throws PackageManager.NameNotFoundException {
        return app.getPackageManager().getPackageInfo(name,0).versionName;
    }
    private boolean compatible(){
        if(Build.VERSION.SDK_INT<31 || !android.os.Process.is64Bit()
            || !Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a"))return false;
        try{
            if(device instanceof Display){
                return Release815.components(version("com.penumbraos.hook"),version("com.penumbraos.server"),
                    version("com.penumbraos.hook.injector"));
            }
            Device board=(Device)device;
            return Release815.matches(board.arcos(),board.systemInjector(),
                version("com.penumbraos.hook"),version("com.penumbraos.server"),
                version("com.penumbraos.hook.injector"));
        }catch(PackageManager.NameNotFoundException | SecurityException e){return false;}
    }
    private final class AndroidPlatform implements Release815.Platform {
        public boolean matches(){return compatible();}
        public boolean safe(){
            if(lost || !vault.present() || audio==null || app.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                !=PackageManager.PERMISSION_GRANTED || audio.isMicrophoneMute()
                || !app.getSystemService(UserManager.class).isUserUnlocked()
                || app.getSystemService(PowerManager.class).getCurrentThermalStatus()
                    >=PowerManager.THERMAL_STATUS_SEVERE)return false;
            ConnectivityManager cm=app.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
            return caps!=null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                && device.captureAllowed();
        }
        public boolean light(boolean on){
            if(on && awake!=null && !awake.keep(android.os.SystemClock.elapsedRealtime()))return false;
            return device.setAndVerifyIndicator(on);
        }
        public boolean acquire(){
            final long epoch=++generation;
            AudioAttributes attrs=new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
            AudioFocusRequest next=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs).setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(change->{
                    if(epoch==generation && request!=null && change<0){
                        lost=true;
                        live.safetyChanged();
                    }
                },loop).build();
            if(audio.requestAudioFocus(next)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)return false;
            request=next;
            return true;
        }
        public void release(){
            generation++;
            AudioFocusRequest old=request;
            request=null;
            lost=false;
            try{if(old!=null)audio.abandonAudioFocusRequest(old);}
            finally{if(awake!=null)awake.end();}
        }
    }
    public void enable(boolean value){live.enable(value && compatible());}
    public boolean gesture(String kind,int fingers,long serial){return live.gesture(kind,fingers,serial);}
    public void safetyChanged(){live.safetyChanged();}
    public void close(){live.close();}
}
