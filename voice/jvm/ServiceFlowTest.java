package pin.live;

import android.app.*;
import android.content.*;
import android.os.*;
import java.time.Duration;
import java.util.function.Consumer;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/** JVM-only service flow. Simulate the vendor, sound and WebRTC boundaries, never device I/O. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk={31,32},instrumentedPackages="pin.live",shadows={
        ServiceFlowTest.TestPlatform.class, ServiceFlowTest.TestEligibility.class,
        ServiceFlowTest.TestCue.class, ServiceFlowTest.TestVoice.class})
public class ServiceFlowTest {
    private static boolean permission, network, cueOk, mic, selected, unlocked;
    private static String platformIssue;
    private static int opens, closes, starts;
    private static long session;
    private static DeviceHost host;
    private static Consumer<Boolean> pendingCue;
    private static long previousTime;
    private ServiceController<WearCall> service;
    private NotificationManager nm;
    private static long now(){return SystemClock.elapsedRealtime();}
    private static void idle(long ms){ShadowLooper.shadowMainLooper().idleFor(Duration.ofMillis(ms));}

    @Implements(value=PinPlatform.class,isInAndroidSdk=false)
    public static class TestPlatform {
        @Implementation protected String issue(){return platformIssue;}
        @Implementation protected boolean network(){return network;}
    }
    @Implements(value=PinAssistant.class,isInAndroidSdk=false)
    public static class TestEligibility {
        @Implementation protected static boolean allowed(Context ignored){return permission && selected && unlocked;}
        @Implementation protected static boolean vaultReadable(Context ignored){return true;}
        @Implementation protected static boolean commandAllowed(Context ignored){return permission && unlocked;}
        @Implementation protected static boolean selected(Context ignored){return selected;}
        @Implementation protected static boolean unlocked(Context ignored){return unlocked;}
    }
    @Implements(value=SpeakerCue.class,isInAndroidSdk=false)
    public static class TestCue {
        @Implementation protected void play(boolean rising,Consumer<Boolean> callback){
            if(!rising){callback.accept(true);return;}
            if(cueOk)callback.accept(true);
            else pendingCue=callback;
        }
    }
    @Implements(value=Penumbra815.class,isInAndroidSdk=false)
    public static class TestVoice implements DeviceHost.Board,DeviceHost.Media {
        private Penumbra815.Device board;
        @Implementation protected void __constructor__(Context context,Handler handler,Penumbra815.Controls board){
            this.board=(Penumbra815.Device)board;
            host=new DeviceHost(this,this);
        }
        @Implementation protected void enable(boolean enabled){host.enable(enabled);}
        @Implementation protected boolean gesture(String kind,int fingers,long serial){
            return host.gesture(kind,fingers,serial,now());
        }
        @Implementation protected void close(){host.enable(false);}
        public boolean ready(){return network && board.captureAllowed();}
        public boolean indicator(boolean on){return board.setAndVerifyIndicator(on);}
        public void schedule(long id,long end){}
        public void open(long id){session=id;opens++;}
        public void start(long id){starts++;mic=true;board.recording();}
        public void end(long id){closes++;mic=false;}
    }
    @Before public void setUp(){
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(previousTime+1300));
        platformIssue=null;selected=unlocked=permission=network=cueOk=true;mic=false;opens=starts=closes=0;host=null;pendingCue=null;
        PinAssistant.control.revoke(now());
        nm=RuntimeEnvironment.getApplication().getSystemService(NotificationManager.class);
        service=Robolectric.buildService(WearCall.class).create();
    }
    @After public void tearDown(){
        WearCall.hangUp();
        service.destroy();
        idle(3200);
        previousTime=now();
    }
    private void launch(){
        assertEquals(WearSwitch.START,PinAssistant.control.press(4,true,true,now()));
        Intent request=new Intent(service.get(),WearCall.class).setAction(WearCall.OPEN)
            .putExtra("ticket",PinAssistant.control.ticket());
        assertEquals(Service.START_NOT_STICKY,service.get().onStartCommand(request,0,1));
        idle(200);
    }
    private void connected(){
        launch();
        assertEquals(WearCall.status(),1,opens);
        assertEquals(1,nm.getActiveNotifications().length);
        assertFalse(mic);
        host.event(session,"session.started","",now());
        assertTrue(mic);
        assertEquals(1,starts);
    }
    private void ended(){
        idle(1);
        assertFalse(mic);
        assertFalse(PinAssistant.control.busy());
        assertFalse(service.get().captureAllowed());
        assertEquals(0,nm.getActiveNotifications().length);
    }
    @Test public void tapFromProjectorStartsDuplexAndSecondTapStopsWithoutAssistantRole(){
        selected=false;
        Application app=RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
        try(org.robolectric.android.controller.ActivityController<VoiceActivity> ui=
                Robolectric.buildActivity(VoiceActivity.class).setup()){
            android.view.ViewGroup content=ui.get().findViewById(android.R.id.content);
            ProjectorGlyph button=(ProjectorGlyph)content.getChildAt(0);
            assertEquals(ProjectorScreen.Kind.MIC,button.kind());
            button.performClick();
            Intent request=Shadows.shadowOf(app).getNextStartedService();
            assertNotNull(request);
            assertEquals(WearCall.CMD,request.getAction());
            service.get().onStartCommand(request,0,1);
            idle(800);
            assertEquals(1,opens);
            assertFalse(mic);
            assertEquals(ProjectorScreen.Kind.WAIT,button.kind());
            host.event(session,"session.started","",now());
            assertTrue(mic);
            assertEquals(ProjectorScreen.Kind.STOP,button.kind());
            assertEquals(android.view.View.GONE,content.getChildAt(1).getVisibility());
            idle(3200);
            assertTrue(mic);
            button.performClick();
            ended();
            assertEquals(1,closes);
            assertTrue(ui.get().isFinishing());
            button.performClick();
            assertFalse(PinAssistant.control.busy());
        }
    }
    @Test public void volumeLevelPersistsUntilHangUp(){
        connected();
        assertEquals(100,WearCall.volumeFeedback());
        service.get().volumeChanged(60);
        assertEquals(60,WearCall.volumeFeedback());
        idle(6000);
        assertEquals(60,WearCall.volumeFeedback());
        service.get().volumeChanged(-1);
        idle(900);
        assertEquals(-1,WearCall.volumeFeedback());
        idle(1200);
        assertEquals(60,WearCall.volumeFeedback());
        assertTrue(WearCall.micOpen());
        WearCall.hangUp();
        assertEquals(0,WearCall.volumeFeedback());
    }
    @Test public void platformFailureNeverOpensAndReturnsToIdle(){
        platformIssue="incompatible";
        launch();
        ended();
        assertEquals(0,opens);
        assertEquals("incompatible",WearCall.status());
        assertFalse(WearCall.micOpen());
    }
    @Test public void actualMicStateDoesNotDependOnStatusText(){
        connected();
        WearCall.result("changed label");
        assertTrue(WearCall.micOpen());
        WearCall.hangUp();
        assertFalse(WearCall.micOpen());
        ended();
    }
    @Test public void systemDispatchRequiresActiveAssistantAndUnlockedPin(){
        Context c=service.get();
        selected=false;
        assertFalse(PinAssistant.beginProbe(c));
        PinAssistant.dispatch(c,32);
        assertEquals("inactive_or_locked",PinAssistant.lastGesture);
        selected=true;unlocked=false;
        PinAssistant.dispatch(c,4);
        assertFalse(PinAssistant.control.busy());
        assertNull(Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService());
        assertEquals(0,opens);
    }
    @Test public void probeRejectsUntrustedCallbackAndNeedsTwoCuesWithoutMic(){
        Context c=service.get();
        permission=false;
        assertTrue(PinAssistant.beginProbe(c));
        PinAssistant.dispatch(c,8);
        assertEquals("unsupported_source",PinAssistant.lastGesture);
        PinAssistant.dispatch(c,4|3);
        assertEquals("first",PinAssistant.lastGesture);
        assertFalse(PinAssistant.control.proven());
        idle(1100);
        PinAssistant.dispatch(c,32);
        assertEquals("second",PinAssistant.lastGesture);
        assertTrue(PinAssistant.control.proven());
        assertNull(Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService());
        assertFalse(mic);
        assertEquals(0,opens);
    }
    @Test public void pushToTalkDispatchStartsOnceAndNextGestureStops(){
        Context c=service.get();
        PinAssistant.dispatch(c,32);
        assertEquals("start_requested",PinAssistant.lastGesture);
        Intent intent=Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService();
        assertNotNull(intent);
        assertEquals(WearCall.OPEN,intent.getAction());
        assertEquals(new ComponentName(c,WearCall.class),intent.getComponent());
        service.get().onStartCommand(intent,0,1);
        idle(200);
        assertEquals(1,opens);
        assertFalse(mic);
        host.event(session,"session.started","",now());
        assertTrue(mic);
        assertFalse(host.gesture("HOLD_RELEASE",1,session,now()));
        PinAssistant.dispatch(c,32);
        assertEquals("stop",PinAssistant.lastGesture);
        ended();
    }
    @Test public void pressReleaseConverseAndPressAgain(){
        connected();
        assertFalse(host.gesture("HOLD_RELEASE",1,session,now()));
        host.event(session,"session.output_transcript.delta","回答",now());
        host.event(session,"session.input_transcript.delta","再问",now());
        assertTrue(mic);
        assertEquals(WearSwitch.STOP,PinAssistant.control.press(4,true,true,now()));
        WearCall.hangUp();
        ended();
        assertEquals(1,closes);
        host.event(session,"session.started","",now());
        assertFalse(mic);
    }
    @Test public void lastSpeechRestartsTenMinutesButStatusDoesNot(){
        connected();
        idle(590000);
        host.event(session,"session.input_transcript.delta","继续",now());
        idle(590000);
        host.event(session,"session.output_transcript.delta","是",now());
        idle(599999);
        host.event(session,"session.resumed","",now());
        host.tick(session,now());
        assertTrue(mic);
        idle(1);
        host.tick(session,now());
        ended();
        assertEquals(1,closes);
    }
    @Test public void disconnectCannotAutoRedial(){
        connected();
        network=false;
        host.tick(session,now());
        ended();
        network=true;
        idle(10000);
        ended();
        assertEquals(1,opens);
    }
    @Test public void revokedConsentStopsAudio(){
        connected();
        permission=false;
        host.tick(session,now());
        ended();
    }
    @Test public void missingNoticePreventsOpening(){
        nm.createNotificationChannel(new NotificationChannel("live_calls","test",NotificationManager.IMPORTANCE_NONE));
        launch();
        idle(2000);
        ended();
        assertEquals(0,opens);
    }
    @Test public void cancellationDuringCueRejectsLateSuccess(){
        cueOk=false;
        launch();
        assertNotNull(WearCall.status(),pendingCue);
        WearCall.hangUp();
        pendingCue.accept(true);
        ended();
        assertEquals(0,opens);
    }
    @Test public void blockedSpeakerNeverOpensConnection(){
        cueOk=false;
        launch();
        assertNotNull(WearCall.status(),pendingCue);
        pendingCue.accept(false);
        ended();
        assertEquals(0,opens);
    }
}
