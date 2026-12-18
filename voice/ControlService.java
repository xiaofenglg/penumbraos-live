package pin.live;

import android.app.*;
import android.content.*;
import android.os.SystemClock;

/** Explicit Android commands protected by the system DUMP permission. No network listener. */
public final class ControlService extends BroadcastReceiver {
    static final ControlGate consent=new ControlGate();
    static final int NOTICE=816;
    @Override public void onReceive(Context c,Intent intent){
        if(!new ComponentName(c,ControlService.class).equals(intent.getComponent()))return;
        String answer;
        try{answer=handle(c,ControlGate.route(intent.getAction()));}
        catch(RuntimeException unavailable){answer="unavailable";}
        if(isOrderedBroadcast())setResultData(answer);
    }
    private String handle(Context c,int route){
        long now=SystemClock.elapsedRealtime();
        switch(route){
            case ControlGate.STATUS:
                return "version=513 active="+PinAssistant.selected(c)
                    +" enabled="+PinAssistant.prefs(c).getBoolean(PinAssistant.ENABLED,false)
                    +" recoveryHandlers="+Recovery.available(c)
                    +" probing="+PinAssistant.control.probing(now)
                    +" cuePair="+PinAssistant.control.proven()
                    +" busy="+PinAssistant.control.busy()
                    +" lastGesture="+PinAssistant.lastGesture;
            case ControlGate.STOP:
                consent.cancel();
                WearCall.hangUp();
                return "wearable_stopped";
            case ControlGate.PROBE:
                if(VoiceActivity.inCall() || PinAssistant.control.busy() || !PinAssistant.selected(c)
                    || !PinAssistant.unlocked(c) || !Recovery.available(c)
                    || new PinPlatform(c).issue()!=null)return "probe_unavailable";
                return PinAssistant.beginProbe(c)?"probe_started":"probe_blocked";
            case ControlGate.START:
                if(!consent.take(now) || VoiceActivity.inCall() || PinAssistant.control.probing(now)
                    || !PinAssistant.commandAllowed(c))return "local_confirmation_required";
                long ticket=PinAssistant.control.command(now,true);
                if(ticket<0)return "busy";
                try{
                    c.startForegroundService(new Intent(c,WearCall.class)
                        .setAction(WearCall.CMD).putExtra("ticket",ticket));
                    WearCall.watchCommand(ticket);
                    return "requested";
                }catch(RuntimeException denied){
                    PinAssistant.control.cancel(now);
                    return "unavailable";
                }
            default:return "unsupported";
        }
    }

    // Fixed fields only. Never log audio, transcripts, credentials or other apps' identities.
    static void slog(String message){
        try{
            Class<?> framework=Class.forName("android.util.Slog");
            framework.getMethod("w",String.class,String.class).invoke(null,"PinLiveRoute",message);
        }catch(ReflectiveOperationException|RuntimeException unreachable){
            android.util.Log.w("PinLiveRoute",message);
        }
    }
    static void routeReport(Context c){
        try{
            android.app.role.RoleManager roles=c.getSystemService(android.app.role.RoleManager.class);
            boolean available=roles!=null && roles.isRoleAvailable(android.app.role.RoleManager.ROLE_ASSISTANT);
            slog("v513 available="+available
                +" active="+PinAssistant.selected(c)+" recoveryHandlers="+Recovery.available(c));
        }catch(RuntimeException unavailable){
            slog("v513 state_unavailable");
        }
    }
    static void setupNotice(Context c){
        routeReport(c);
        try{
            NotificationManager nm=c.getSystemService(NotificationManager.class);
            if(nm==null || !nm.areNotificationsEnabled())return;
            NotificationChannel channel=new NotificationChannel("live_setup","设置机身手势",
                NotificationManager.IMPORTANCE_LOW);
            channel.setSound(null,null);
            nm.createNotificationChannel(channel);
            PendingIntent open=PendingIntent.getActivity(c,NOTICE,new Intent(c,VoiceActivity.class)
                .setAction(Intent.ACTION_MAIN),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            nm.notify(NOTICE,new Notification.Builder(c,"live_setup")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("AI Pin Live")
                .setContentText("打开助手设置，检查长按手势").setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true).build());
        }catch(RuntimeException unavailable){/* The launcher remains available on standard Android. */}
    }
    public static final class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent intent){
            String action=intent.getAction();
            if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(action) || Intent.ACTION_BOOT_COMPLETED.equals(action))
                setupNotice(c);
        }
    }
}
