package pin.live;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.view.*;
import android.provider.Settings;
import android.net.Uri;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowPackageManager;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

/** JVM-only Android 12 checks using the compiled APK resources and manifest. No device or microphone. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk={31,32})
public class AndroidFlowTest {
    private Application app;
    // Robolectric resets elapsedRealtime between cases while app statics can survive in its JVM.
    private static long afterPreviousCase;
    @Before public void setup(){
        app=RuntimeEnvironment.getApplication();
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(afterPreviousCase+1001));
        PinAssistant.control.revoke(SystemClock.elapsedRealtime());
        PinAssistant.prefs(app).edit().clear().commit();
    }
    @After public void teardown(){
        WearCall.listen(null);
        PinAssistant.disarm(app);
        afterPreviousCase=SystemClock.elapsedRealtime();
    }
    private static <T extends View> T find(View root,Class<T> type,String text){
        if(type.isInstance(root) && (text==null ||
            (root instanceof TextView && ((TextView)root).getText().toString().contains(text))))return type.cast(root);
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                T result=find(group.getChildAt(i),type,text);
                if(result!=null)return result;
            }
        }
        return null;
    }
    private static Button button(Activity ui,String label){
        Button b=find(ui.getWindow().getDecorView(),Button.class,label);
        assertNotNull(label,b);
        return b;
    }
    private static void inactive(){
        assertFalse(PinAssistant.control.busy());
        assertFalse(VoiceActivity.inCall());
    }
    @Test public void noLanListenerAndPrivilegedDiagnosticOnly() throws Exception{
        PackageManager pm=app.getPackageManager();
        ActivityInfo command=pm.getReceiverInfo(new ComponentName(app,ControlService.class),0);
        assertTrue(command.exported);
        assertEquals("android.permission.DUMP",command.permission);
        assertFalse(pm.getReceiverInfo(new ComponentName(app,ControlService.Boot.class),0).exported);
        assertThrows(PackageManager.NameNotFoundException.class,
            ()->pm.getServiceInfo(new ComponentName(app,ControlService.class),0));
        ControlService receiver=new ControlService();
        for(String name:new String[]{"STATUS","PROBE","START","KEY","SET_ROLE"}){
            receiver.onReceive(app,new Intent("pin.live.penumbra."+name).setClass(app,ControlService.class));
            inactive();
            assertFalse(PinAssistant.control.probing(SystemClock.elapsedRealtime()));
        }
    }
    @Test public void roleResultCannotAssumeSelectionOrArmAudio(){
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class).setup()){
            VoiceActivity a=ui.get();
            a.onActivityResult(3,Activity.RESULT_OK,null);
            assertFalse(PinAssistant.control.probing(SystemClock.elapsedRealtime()));
            inactive();
            assertFalse(a.captureAllowed());
            a.onActivityResult(3,Activity.RESULT_CANCELED,null);
            assertFalse(PinAssistant.control.probing(SystemClock.elapsedRealtime()));
            assertFalse(PinAssistant.prefs(app).getBoolean(PinAssistant.ENABLED,false));
        }
    }
    @Test public void upgradeNoticeOpensSetupOnly(){
        new ControlService.Boot().onReceive(app,new Intent(Intent.ACTION_MY_PACKAGE_REPLACED));
        android.service.notification.StatusBarNotification[] ns=app.getSystemService(NotificationManager.class).getActiveNotifications();
        assertEquals(1,ns.length);
        PendingIntent action=ns[0].getNotification().contentIntent;
        assertTrue(action.isImmutable());
        assertEquals(new ComponentName(app,VoiceActivity.class),Shadows.shadowOf(action).getSavedIntent().getComponent());
        inactive();
    }
    @Test public void signedApkGatesTheService() throws Exception{
        assertEquals("pin.live.penumbra",app.getPackageName());
        PackageManager pm=app.getPackageManager();
        ServiceInfo call=pm.getServiceInfo(new ComponentName(app,WearCall.class),0);
        assertFalse(call.exported);
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,call.getForegroundServiceType());
        for(Class<?> type:new Class<?>[]{PinAssistant.class,PinAssistant.Sessions.class}){
            ServiceInfo s=pm.getServiceInfo(new ComponentName(app,type),0);
            assertTrue(s.exported);
            assertEquals("android.permission.BIND_VOICE_INTERACTION",s.permission);
        }
        ApplicationInfo info=pm.getApplicationInfo(app.getPackageName(),0);
        assertEquals(0,info.flags&ApplicationInfo.FLAG_ALLOW_BACKUP);
        assertEquals(0,info.flags&ApplicationInfo.FLAG_DEBUGGABLE);
        assertFalse(pm.getServiceInfo(new ComponentName(app,PinAssistant.NoDictation.class),0).exported);
    }
    @Test public void assistIntentAndOldOptInCannotOpenAudio(){
        PinAssistant.prefs(app).edit().putBoolean("gesture",true).commit();
        Intent entry=new Intent(app,VoiceActivity.class).setAction(Intent.ACTION_ASSIST).putExtra("ticket",1L);
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class,entry).setup()){
            VoiceActivity a=ui.get();
            inactive();
            assertFalse(a.captureAllowed());
            assertFalse(PinAssistant.allowed(a));
            assertNull(find(a.getWindow().getDecorView(),CheckBox.class,null));
            assertNull(find(a.getWindow().getDecorView(),Button.class,null));
            assertFalse(PinAssistant.prefs(a).getBoolean(PinAssistant.ENABLED,false));
            inactive();
        }
    }
    @Test public void unsupportedPlatformDoesNotStartProbeOrTouchVault(){
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class).setup()){
            VoiceActivity a=ui.get();
            assertNotNull(new PinPlatform(a).issue());
            assertNull(find(a.getWindow().getDecorView(),Button.class,null));
            assertFalse(PinAssistant.control.probing(SystemClock.elapsedRealtime()));
            assertFalse(new PinVault(a).present());
            assertFalse(PinAssistant.control.proven());
            inactive();
        }
    }
    @Test public void keyEntryNeverSurvivesDismiss(){
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class).setup()){
            VoiceActivity a=ui.get();
            ui.windowFocusChanged(true);
            assertNull(find(a.getWindow().getDecorView(),EditText.class,null));
            assertNull(ShadowAlertDialog.getLatestAlertDialog());
            assertFalse(new PinVault(a).present());
            inactive();
        }
    }
    @Test public void cancelledGestureCannotRestartOrSurviveProcessRecreation(){
        long now=SystemClock.elapsedRealtime();
        assertEquals(WearSwitch.START,PinAssistant.control.press(4,true,true,now));
        long id=PinAssistant.control.ticket();
        WearCall.hangUp();
        WearCall call=Robolectric.buildService(WearCall.class).create().get();
        Intent intent=new Intent(app,WearCall.class).setAction(WearCall.OPEN).putExtra("ticket",id);
        assertEquals(Service.START_NOT_STICKY,call.onStartCommand(intent,0,1));
        assertEquals(Service.START_NOT_STICKY,call.onStartCommand(null,0,2));
        assertFalse(call.captureAllowed());
        assertEquals(0,app.getSystemService(NotificationManager.class).getActiveNotifications().length);
        inactive();
        call.onDestroy();
    }
    @Test public void setupCanCancelQueuedStart(){
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class).setup()){
            VoiceActivity a=ui.get();
            long now=SystemClock.elapsedRealtime();
            assertEquals(WearSwitch.START,PinAssistant.control.press(32,true,true,now));
            WearCall.result("正在检查");
            ProjectorGlyph glyph=find(a.getWindow().getDecorView(),ProjectorGlyph.class,null);
            assertNotNull(glyph);
            assertEquals(ProjectorScreen.Kind.NONE,glyph.kind());
            glyph.performClick();
            assertFalse(PinAssistant.control.claim(PinAssistant.control.ticket(),now+10,true));
            inactive();
        }
    }
    @org.robolectric.annotation.Implements(value=PinAssistant.class,isInAndroidSdk=false)
    public static class BoundAssistant {
        @Implementation protected static boolean selected(Context c){return true;}
        @Implementation protected static boolean unlocked(Context c){return true;}
    }
    @Test @Config(shadows={BoundAssistant.class,ServiceFlowTest.TestPlatform.class},instrumentedPackages="pin.live")
    public void approvedSelectionChecksTheBoundServiceThenProbesWithoutAudio(){
        addSettingsHandler(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),"sample.system",true);
        addSettingsHandler(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package",app.getPackageName(),null)),"sample.system",true);
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class).setup()){
            VoiceActivity a=ui.get();
            a.onActivityResult(3,Activity.RESULT_OK,null);
            ShadowLooper.shadowMainLooper().idleFor(java.time.Duration.ofMillis(600));
            assertTrue(PinAssistant.control.probing(SystemClock.elapsedRealtime()));
            assertEquals("waiting",PinAssistant.lastGesture);
            assertFalse(PinAssistant.prefs(a).getBoolean(PinAssistant.ENABLED,false));
            assertFalse(a.captureAllowed());
            inactive();
        }
    }
    @Test public void noRecoveryPagePreventsRoleSwitch(){
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class).setup()){
            VoiceActivity a=ui.get();
            assertNull(Recovery.defaults(a));
            assertNull(Recovery.details(a));
            assertNull(find(a.getWindow().getDecorView(),Button.class,null));
            assertFalse(PinAssistant.prefs(a).getBoolean(PinAssistant.ENABLED,false));
            inactive();
        }
    }
    private void addSettingsHandler(Intent action,String pkg,boolean system){
        ShadowPackageManager shadow=Shadow.extract(app.getPackageManager());
        ResolveInfo info=new ResolveInfo();
        info.isDefault=true;
        info.activityInfo=new ActivityInfo();
        info.activityInfo.name=pkg+".Settings";
        info.activityInfo.packageName=pkg;
        info.activityInfo.enabled=true;
        info.activityInfo.exported=true;
        info.activityInfo.applicationInfo=new ApplicationInfo();
        info.activityInfo.applicationInfo.packageName=pkg;
        info.activityInfo.applicationInfo.enabled=true;
        info.activityInfo.applicationInfo.flags=system?ApplicationInfo.FLAG_SYSTEM:0;
        shadow.addResolveInfoForIntent(action,info);
    }
    @Test public void recoveryOnlyUsesSystemSettingsAndScopesItself(){
        Intent choice=new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS);
        Intent info=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package",app.getPackageName(),null));
        addSettingsHandler(choice,"sample.unsupported",false);
        assertNull(Recovery.defaults(app));
        addSettingsHandler(choice,"sample.platform",true);
        addSettingsHandler(info,"sample.platform",true);
        assertTrue(Recovery.available(app));
        assertEquals("sample.platform",Recovery.defaults(app).getComponent().getPackageName());
        assertEquals("package:pin.live.penumbra",Recovery.details(app).getDataString());
        PinAssistant.prefs(app).edit().putBoolean(PinAssistant.ENABLED,true).commit();
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class).setup()){
            assertNull(find(ui.get().getWindow().getDecorView(),Button.class,null));
            assertTrue(PinAssistant.prefs(app).getBoolean(PinAssistant.ENABLED,false));
            inactive();
        }
    }
    @Test public void oldConfigurationIsPreservedWithoutUsingIt(){
        app.getSharedPreferences("gateway",Context.MODE_PRIVATE).edit().putBoolean("fixture",true).commit();
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class).setup()){
            assertTrue(app.getSharedPreferences("gateway",Context.MODE_PRIVATE).getBoolean("fixture",false));
            assertFalse(new PinVault(ui.get()).present());
            inactive();
        }
    }
}
