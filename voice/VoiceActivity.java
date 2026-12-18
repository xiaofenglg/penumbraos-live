package pin.live;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import android.graphics.Canvas;
import android.graphics.Paint;

/** The laser shows one glyph. Wearable calls stay in WearCall. Settings are not on this window. */
public class VoiceActivity extends Activity implements Penumbra815.Display {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final VoiceGate gate=new VoiceGate();
    private Penumbra815 live;
    private boolean foreground, busy, opening, gestureMode;
    private boolean waiting, delayed, loggedMic;
    private final Runnable showWait=()->{delayed=true;refreshProjector();};
    private ProjectorGlyph glyph;
    private View exit;
    private static VoiceActivity activeUi;
    static boolean inCall(){return activeUi!=null;}
    private final Runnable trialExpiry=()->{
        if(!PinAssistant.control.proven() && !PinAssistant.control.busy() && !busy)
            idle("自检未通过，两分钟内未收到两次有效手势和提示音");
    };
    private boolean wearable(){return PinAssistant.control.busy();}
    private boolean awaitingRole;
    private final Runnable roleCheck=()->{
        if(!awaitingRole || !foreground || busy || wearable())return;
        awaitingRole=false;
        ControlService.routeReport(this);
        try{
            if(PinAssistant.selected(this))trial();
            else WearCall.result("未确认系统已绑定 Live 助手。请先检查助手状态，不要开启通话");
        }catch(RuntimeException failure){WearCall.result("未确认助手状态，未启用手势");}
    };
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=3)return;
        handler.removeCallbacks(roleCheck);
        awaitingRole=result==RESULT_OK;
        if(!awaitingRole){WearCall.result("未选择 Live 助手，已保留当前设置");return;}
        WearCall.result("未确认助手绑定，正在回查。确认后将进入不开麦自检");
        if(foreground)handler.postDelayed(roleCheck,500);
    }
    private String missing(boolean online){
        try{
            PinPlatform platform=new PinPlatform(this);
            String issue=platform.issue();
            if(issue!=null)return issue;
            if(!Recovery.available(this))return "无法确认恢复入口";
            if(!PinAssistant.unlocked(this))return "请先解锁设备";
            if(!PinAssistant.selected(this))return "系统尚未选择 AI Pin Live 助手";
            if(online && !platform.network())return "系统未确认网络可用";
            return null;
        }catch(RuntimeException failure){return "系统未提供必要的设备信息";}
    }
    private void trial(){
        if(busy || wearable())return;
        awaitingRole=false;
        handler.removeCallbacks(roleCheck);
        handler.removeCallbacks(trialExpiry);
        String reason=missing(false);
        if(reason!=null){idle(reason);return;}
        if(!PinAssistant.beginProbe(this)){idle("无法启动手势自检");return;}
        handler.postDelayed(trialExpiry,120000);
    }
    private void observe(){
        if(foreground && !busy)idle(WearCall.status());
    }
    static final String GESTURE_START="pin.live.penumbra.GESTURE_START";
    static boolean gestureEligible(boolean commandAllowed,boolean probing,boolean busy,boolean wearable){
        return commandAllowed && !probing && !busy && !wearable;
    }
    static boolean gestureExtraValue(Intent intent){
        return intent!=null && intent.getBooleanExtra(GESTURE_START,false);
    }
    /** Hook double-tap entry: a body gesture is explicit user consent for one wearable call. */
    private boolean gestureStart(){
        long now=SystemClock.elapsedRealtime();
        if(!PinAssistant.unlocked(this)){idle("设备已锁定，解锁后再双击");return false;}
        if(!permission()){
            idle("麦克风未授权，请在系统设置允许 AI Pin Live 使用麦克风");
            if(!busy&&!wearable()&&!gestureMode)
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},2);
            return false;
        }
        if(!PinAssistant.vaultReadable(this)){
            idle("双击启动未就绪：本机尚未写入密钥");
            return false;
        }
        if(!gestureEligible(PinAssistant.commandAllowed(this),PinAssistant.control.probing(now),busy,wearable())){
            if(!busy && !wearable() && !PinAssistant.control.probing(now))
                idle("双击启动未就绪：本机条件未满足");
            return false;
        }
        long ticket=PinAssistant.control.command(now,true);
        if(ticket<0){idle("通话已在进行或刚结束");return false;}
        try{
            ComponentName service=startForegroundService(new Intent(this,WearCall.class)
                .setAction(WearCall.CMD).putExtra("ticket",ticket));
            if(service==null)throw new IllegalStateException("No voice service");
            WearCall.watchCommand(ticket);
            return true;
        }catch(RuntimeException denied){
            PinAssistant.control.cancel(now);
            idle("系统拒绝启动通话");return false;
        }
    }
    private boolean gestureExtra(Intent intent){
        return gestureExtraValue(intent);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        showProjector();
    }
    /** Leave the underlying PenumbraOS page intact. Never launch a generic Settings intent. */
    private void showProjector(){
        gestureMode=true;
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(ProjectorGlyph.FIELD));
        glyph=new ProjectorGlyph(this);
        glyph.setOnClickListener(v->projectorTap());
        setContentView(glyph);
        exit=new View(this){
            private final Paint ink=new Paint();
            @Override protected void onDraw(Canvas c){
                float w=getWidth(), y=getHeight()/2f;
                ink.setColor(ProjectorGlyph.INK);
                ink.setStrokeWidth(.22f*w);
                ink.setStrokeCap(Paint.Cap.SQUARE);
                c.drawLine(.30f*w,y,.74f*w,y-.44f*w,ink);
                c.drawLine(.30f*w,y,.74f*w,y+.44f*w,ink);
            }
        };
        exit.setContentDescription("返回上一页");
        exit.setFilterTouchesWhenObscured(true);
        exit.setOnClickListener(v->{if(!wearable() && !busy)leaveLive();});
        addContentView(exit,new FrameLayout.LayoutParams(1,1,Gravity.LEFT|Gravity.CENTER_VERTICAL));
        glyph.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int size=Math.max(1,Math.min(r-l,b-t)/5);
            ViewGroup.LayoutParams params=exit.getLayoutParams();
            if(params.width!=size || params.height!=size*2){
                params.width=size;params.height=size*2;
                exit.setLayoutParams(params);
            }
        });
        refreshProjector();
    }
    private ProjectorScreen.Page projectorPage(){
        if(wearable()||busy)return ProjectorScreen.page(false,false,false,true);
        boolean unlocked=PinAssistant.unlocked(this),mic=permission();
        return ProjectorScreen.page(!unlocked,mic,unlocked && mic && PinAssistant.vaultReadable(this),false);
    }
    private void refreshProjector(){
        if(glyph==null)return;
        ProjectorScreen.Page page=projectorPage();
        exit.setVisibility(page.kind==ProjectorScreen.Kind.MIC || page.kind==ProjectorScreen.Kind.KEY
            ?View.VISIBLE:View.GONE);
        boolean callBusy=wearable()||busy;
        boolean recording=WearCall.micOpen();
        boolean pending=callBusy && !recording;
        if(pending!=waiting){
            waiting=pending;
            delayed=false;
            handler.removeCallbacks(showWait);
            if(waiting)handler.postDelayed(showWait,750);
        }
        if(recording && !loggedMic){
            loggedMic=true;
            ControlService.slog("v513 live local_mic disp="+metrics());
        }
        if(!recording)loggedMic=false;
        glyph.setVolumeFeedback(WearCall.volumeFeedback());
        glyph.setKind(ProjectorScreen.beam(page.kind,pending,recording,delayed));
        ControlService.slog("v513 projector action="+page.action+" kind="+glyph.kind()+" disp="+metrics());
    }
    private void leaveLive(){
        if(isFinishing())return;
        if(wearable())WearCall.hangUp();
        if(busy)stop("已挂断");
        finish();
    }
    @Override public void onBackPressed(){leaveLive();}
    private void projectorTap(){
        if(isFinishing())return;
        ProjectorScreen.Action action=projectorPage().action;
        if(action==ProjectorScreen.Action.MIC){
            if(!busy && !wearable())requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},2);
            return;
        }
        if(action==ProjectorScreen.Action.HANGUP){
            leaveLive();
            return;
        }
        if(action==ProjectorScreen.Action.START){
            if(!gestureStart()){
                ControlService.slog("v513 live refused disp="+metrics());
                return;
            }
            ControlService.slog("v513 live requested disp="+metrics());
            refreshProjector();
        }
    }
    private String metrics(){
        android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
        return dm.widthPixels+"x"+dm.heightPixels+"@"+dm.density;
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        if(!gestureExtra(intent))return;
        if(!gestureMode)showProjector();
        else refreshProjector();
    }
    private boolean permission(){
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
    }
    /** The laser has no caption. The argument is not drawn. */
    private void idle(String why){
        gate.cancel();busy=false;opening=false;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(activeUi==this)activeUi=null;
        refreshProjector();
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] grants){
        super.onRequestPermissionsResult(code,names,grants);
        if(code==2)idle(permission()?"已授权，单击开始":"麦克风未授权");
    }
    private boolean visible(){
        if(glyph==null)return false;
        Rect r=new Rect();
        return foreground && hasWindowFocus() && glyph.isShown()
            && getSystemService(PowerManager.class).isInteractive()
            && !getSystemService(KeyguardManager.class).isKeyguardLocked()
            && glyph.getLocalVisibleRect(r) && r.width()==glyph.getWidth() && r.height()==glyph.getHeight();
    }
    public boolean captureAllowed(){return busy && gate.ready() && visible() && permission();}
    public boolean setAndVerifyIndicator(boolean on){
        if(!on){idle(opening?"音频焦点不可用":"会话结束或连接中断");return true;}
        if(!captureAllowed())return false;
        opening=false;
        return true;
    }
    public void recording(){refreshProjector();}
    private void stop(String why){
        if(live!=null)live.enable(false);
        idle(why);
    }
    private void dispose(){if(live!=null){live.close();live=null;}}
    @Override public void onResume(){
        super.onResume();
        foreground=true;
        WearCall.listen(this::observe);
        if(awaitingRole){
            handler.removeCallbacks(roleCheck);
            handler.postDelayed(roleCheck,500);
        }
        if(!busy)idle(WearCall.status());
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(!focus)ControlService.consent.cancel();
        if(!focus && busy)stop("窗口失焦，已结束");
    }
    @Override public void onPause(){
        ControlService.consent.cancel();
        handler.removeCallbacks(roleCheck);
        handler.removeCallbacks(showWait);
        waiting=delayed=false;
        WearCall.listen(null);
        foreground=false;
        if(busy)stop("已退出通话");
        super.onPause();
    }
    @Override public void onDestroy(){
        handler.removeCallbacks(trialExpiry);
        if(activeUi==this)activeUi=null;
        dispose();
        super.onDestroy();
    }
}
