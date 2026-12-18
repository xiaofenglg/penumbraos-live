package pin.live;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.service.notification.StatusBarNotification;

/** Private, non-sticky voice session. Entry is a one-use system assistant gesture, never a broadcast. */
public final class WearCall extends Service implements Penumbra815.Device {
    static final String OPEN="pin.live.penumbra.OPEN";
    static final String CMD="pin.live.penumbra.CMD";
    private static final String END="pin.live.penumbra.END", CHANNEL="live_calls";
    private static final int NOTICE=815;
    private static WearCall active;
    private static String last="待机";
    private static Runnable observer;
    private static final WearSwitch control=PinAssistant.control;
    private final Handler main=new Handler(Looper.getMainLooper());
    private PinPlatform platform;
    private Penumbra815 live;
    private NotificationManager notifications;
    private SpeakerCue speaker;
    private boolean recording;
    static boolean micOpen(){return active!=null && active.recording && !active.ending;}
    private int levelNow=100,feedback=100;
    static int volumeFeedback(){return micOpen()?active.feedback:0;}
    private final Runnable clearFeedback=()->{
        feedback=levelNow;
        if(active==this && observer!=null)observer.run();
    };
    @Override public void volumeChanged(int level){
        if(active!=this || !micOpen())return;
        if(level>0)levelNow=level;
        feedback=level;
        main.removeCallbacks(clearFeedback);
        if(level<0)main.postDelayed(clearFeedback,2000);
        if(observer!=null)observer.run();
    }
    static void watchCommand(long id){
        new Handler(Looper.getMainLooper()).postDelayed(()->{
            if(control.expireCommand(id,now()))result("通话服务未启动");
        },3000);
    }
    private boolean command, ending, signalled, acknowledged, foreground;
    private long ticket, noticeBy;
    private static long now(){return SystemClock.elapsedRealtime();}

    static void listen(Runnable listener){observer=listener;}
    static String status(){return last;}
    static void result(String state){
        last=state;
        if(observer!=null)observer.run();
    }
    static void hangUp(){
        control.cancel(now());
        if(active!=null)active.finishCall("已挂断");
        else result("已取消");
    }
    static void trialCue(Context ctx,int step){
        long trial=control.cueId();
        new SpeakerCue(ctx.getApplicationContext(),new Handler(Looper.getMainLooper())).play(step==WearSwitch.FIRST,ok->{
            if(!control.cueComplete(trial,ok,now()))return;
            result(!ok?"提示音失败，请检查音量和内置扬声器":
                step==WearSwitch.FIRST?"收到第一次手势，请间隔一秒再按一次":"两次手势和提示音已检测，请确认实际听到声音");
        });
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        String action=intent==null?null:intent.getAction();
        long id=intent==null?-1:intent.getLongExtra("ticket",-1);
        if(active!=null){
            if(END.equals(action) && active.ticket==id)hangUp();
            return START_NOT_STICKY;
        }
        boolean byCommand=CMD.equals(action);
        if((!OPEN.equals(action) && !byCommand) || ending){
            stopSelfResult(startId);
            return START_NOT_STICKY;
        }
        try{
            boolean granted=byCommand
                ? control.claimCommand(id,now(),PinAssistant.commandAllowed(this) && !VoiceActivity.inCall())
                : control.claim(id,now(),PinAssistant.allowed(this) && !VoiceActivity.inCall());
            if(!granted){
                stopSelfResult(startId);
                if(!control.busy())result("手势已失效或权限不足");
                return START_NOT_STICKY;
            }
            active=this;
            command=byCommand;
            ticket=id;
            notifications=getSystemService(NotificationManager.class);
            NotificationChannel channel=new NotificationChannel(CHANNEL,"实时语音",NotificationManager.IMPORTANCE_DEFAULT);
            channel.setSound(null,null);
            notifications.createNotificationChannel(channel);
            startForeground(NOTICE,notice("正在检查设备，尚未开麦"),ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            foreground=true;
            platform=new PinPlatform(this);
            String issue=platform.issue();
            if(issue!=null || !platform.network())finishCall(issue==null?"设备没有可用网络":issue);
            else{
                result("正在检查通话提示，尚未开麦");
                noticeBy=now()+1800;
                waitForNotice();
            }
        }catch(RuntimeException|LinkageError failure){
            if(active==this)finishCall("系统拒绝前台通话，已停止");
            else{control.cancel(now());stopSelfResult(startId);result("无法核对设备权限");}
        }
        return START_NOT_STICKY;
    }
    private Notification notice(String message){
        Intent end=new Intent(this,WearCall.class).setAction(END).putExtra("ticket",ticket);
        PendingIntent stop=PendingIntent.getService(this,(int)ticket,end,
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,CHANNEL)
            .setContentTitle("AI Pin Live").setContentText(message)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .setOnlyAlertOnce(true).setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(new Notification.Action.Builder(null,"挂断",stop).build()).build();
    }
    private boolean noticeActive(){
        if(!foreground || !notifications.areNotificationsEnabled())return false;
        NotificationChannel channel=notifications.getNotificationChannel(CHANNEL);
        if(channel==null || channel.getImportance()<NotificationManager.IMPORTANCE_LOW)return false;
        for(StatusBarNotification n:notifications.getActiveNotifications()){
            if(n.getId()==NOTICE && n.isOngoing() && CHANNEL.equals(n.getNotification().getChannelId()))return true;
        }
        return false;
    }
    private void waitForNotice(){
        if(ending || active!=this)return;
        try{
            if(now()>=noticeBy){finishCall("通话通知不可用");return;}
            if(!noticeActive()){main.postDelayed(this::waitForNotice,75);return;}
            speaker=new SpeakerCue(this,main);
            speaker.play(true,this::afterCue);
        }catch(RuntimeException error){finishCall("通话提示不可用");}
    }
    private void afterCue(boolean played){
        if(ending || active!=this)return;
        signalled=played;
        try{
            if(!captureAllowed()){finishCall("未确认提示音、通知或权限");return;}
            live=new Penumbra815(this,main,this);
            live.enable(true);
            result("连接 OpenAI，尚未开麦");
            if(!live.gesture("HOLD",1,ticket) || !acknowledged)finishCall("设备、网络或音频焦点不可用");
        }catch(RuntimeException|LinkageError error){finishCall("语音服务初始化失败");}
    }
    public String arcos(){return platform.arcos();}
    public String systemInjector(){return platform.system();}
    public boolean captureAllowed(){
        try{
            return active==this && !ending && signalled && control.busy() && control.ticket()==ticket
                && noticeActive()
                && (command?PinAssistant.commandAllowed(this):PinAssistant.allowed(this));
        }catch(RuntimeException unavailable){return false;}
    }
    public boolean setAndVerifyIndicator(boolean on){
        if(!on){
            if(!ending)main.post(()->finishCall("会话已结束，麦克风关闭"));
            return true;
        }
        acknowledged=captureAllowed();
        return acknowledged;
    }
    public void recording(){
        if(!captureAllowed())throw new IllegalStateException("Indicator lost");
        notifications.notify(NOTICE,notice("麦克风使用中 · 再按一次挂断"));
        recording=true;
        result("麦克风使用中 · 再按一次挂断");
    }
    private void finishCall(String reason){
        if(ending)return;
        ending=true;
        main.removeCallbacks(clearFeedback);
        if(active==this){active=null;control.cancel(now());}
        if(speaker!=null)speaker.close();
        Penumbra815 previous=live;
        live=null;
        try{
            if(previous!=null){
                try{previous.enable(false);}
                finally{main.postDelayed(previous::close,3100);}
            }
        }finally{
            if(foreground)stopForeground(STOP_FOREGROUND_REMOVE);
            foreground=false;
            stopSelf();
            result(reason);
            if(signalled)new SpeakerCue(getApplicationContext(),main).play(false,ok->{});
        }
    }
    @Override public void onDestroy(){
        try{if(active==this)finishCall("系统结束了通话");}
        finally{super.onDestroy();}
    }
}
