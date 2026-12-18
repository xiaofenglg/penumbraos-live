package pin.live;

import android.Manifest;
import android.app.KeyguardManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.service.voice.*;
import android.speech.*;

/** Receives system-authenticated assistant gestures only. Never handles dictation requests. */
public final class PinAssistant extends VoiceInteractionService {
    static final WearSwitch control=new WearSwitch();
    static final String ENABLED="wearGestureV2";
    static String lastGesture="none";
    static boolean beginProbe(Context c){
        if(!selected(c) || !unlocked(c) || control.busy() || VoiceActivity.inCall())return false;
        disarm(c);
        lastGesture="waiting";
        control.probe(SystemClock.elapsedRealtime());
        WearCall.result("两分钟内长按一次，听到提示音后一秒再按一次。自检不联网、不开麦");
        return true;
    }
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("live",Context.MODE_PRIVATE);}
    static boolean selected(Context c){
        return VoiceInteractionService.isActiveService(c,new ComponentName(c,PinAssistant.class));
    }
    static boolean unlocked(Context c){
        return c.getSystemService(UserManager.class).isUserUnlocked()
            && !c.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    /** A stored ciphertext is only useful if the wrapping key still exists (updates wipe it). */
    static boolean vaultReadable(Context c){
        try{java.util.Arrays.fill(new PinVault(c).read(),(byte)0);return true;}
        catch(Exception unavailable){return false;}
    }
    static boolean allowed(Context c){
        return prefs(c).getBoolean(ENABLED,false) && selected(c) && unlocked(c)
            && c.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
            && vaultReadable(c);
    }
    static boolean commandAllowed(Context c){
        return unlocked(c) && c.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
            && vaultReadable(c);
    }
    @Override public void onReady(){
        super.onReady();
        if(!prefs(this).getBoolean(ENABLED,false))ControlService.setupNotice(this);
    }
    static void disarm(Context c){
        ControlService.consent.cancel();
        prefs(c).edit().remove(ENABLED).remove("gesture").apply();
        control.revoke(SystemClock.elapsedRealtime());
        WearCall.hangUp();
    }
    @Override public void onShutdown(){
        disarm(this);
        super.onShutdown();
    }

    /** Shared by the bound Android session and JVM tests. Never exposed as a command. */
    static void dispatch(Context ctx,int flags){
        try{
            long now=SystemClock.elapsedRealtime();
            boolean eligible=selected(ctx) && unlocked(ctx);
            boolean probing=control.probing(now);
            int decision=control.press(flags,eligible,
                eligible && !probing && !VoiceActivity.inCall() && allowed(ctx),now);
            if(probing)ControlService.slog("v507 probe_callback eligible="+eligible
                +" supported="+AssistantGate.supported(flags)+" decision="+decision);
            switch(decision){
                case WearSwitch.FIRST:
                case WearSwitch.SECOND:
                    lastGesture=decision==WearSwitch.FIRST?"first":"second";
                    WearCall.trialCue(ctx,decision);
                    break;
                case WearSwitch.START:
                    lastGesture="start_requested";
                    ControlService.consent.cancel();
                    ctx.startForegroundService(new Intent(ctx,WearCall.class)
                        .setAction(WearCall.OPEN).putExtra("ticket",control.ticket()));
                    break;
                case WearSwitch.STOP:
                    lastGesture="stop";
                    WearCall.hangUp();
                    break;
                default:
                    if(probing && !AssistantGate.supported(flags)){
                        lastGesture="unsupported_source";
                        WearCall.result("系统回调来源不属于助手手势或对讲按键，未开麦");
                    }else if(!eligible)lastGesture="inactive_or_locked";
                    else if(!probing)lastGesture="not_armed_or_busy";
                    break;
            }
        }catch(RuntimeException unavailable){
            disarm(ctx);
            WearCall.result("系统拒绝启动助手通话");
        }
    }

    public static final class Sessions extends VoiceInteractionSessionService {
        @Override public VoiceInteractionSession onNewSession(Bundle args){
            return new VoiceInteractionSession(this){
                @Override public void onCreate(){super.onCreate();setUiEnabled(false);}
                @Override public void onShow(Bundle args,int flags){
                    try{dispatch(getContext(),flags);}
                    finally{finish();}
                }
            };
        }
    }
    public static final class NoDictation extends RecognitionService {
        @Override protected void onStartListening(Intent request,Callback cb){
            try{cb.error(SpeechRecognizer.ERROR_CLIENT);}catch(RemoteException ignored){}
        }
        @Override protected void onStopListening(Callback cb){}
        @Override protected void onCancel(Callback cb){}
    }
}
