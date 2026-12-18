package pin.live;

import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Double-tap entry eligibility and intent-flag parsing. */
@RunWith(RobolectricTestRunner.class)
public class GestureFlowTest {
    @Test @Config(sdk=32)
    public void idleReturnClosesOnlyLiveWithoutCalling(){
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class).setup()){
            VoiceActivity a=ui.get();
            ViewGroup content=a.findViewById(android.R.id.content);
            assertEquals(2,content.getChildCount());
            View exit=content.getChildAt(1);
            assertEquals(View.VISIBLE,exit.getVisibility());
            assertTrue(exit.performClick());
            assertTrue(a.isFinishing());
            assertFalse(PinAssistant.control.busy());
            assertFalse(WearCall.micOpen());
        }
    }
    @Test @Config(sdk=32)
    public void backFinishesTheLauncherInsteadOfBackgrounding(){
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class).setup()){
            ui.get().onBackPressed();
            assertTrue(ui.get().isFinishing());
            assertFalse(PinAssistant.control.busy());
        }
    }
    @Test public void missingServiceCannotTrapTheNextAttempt(){
        WearSwitch gate=new WearSwitch();
        long first=gate.command(0,true);
        assertFalse(gate.expireCommand(first,2999));
        assertTrue(gate.expireCommand(first,3000));
        assertFalse(gate.busy());
        assertFalse(gate.claimCommand(first,3001,true));
        long next=gate.command(4500,true);
        assertTrue(gate.claimCommand(next,4600,true));
        assertFalse(gate.expireCommand(first,7500));
        assertFalse(gate.expireCommand(next,7500));
        assertTrue(gate.busy());
    }
    @Test public void delayedFeedbackRequiresTheCurrentCall(){
        assertEquals(ProjectorScreen.Kind.WAIT,ProjectorScreen.beam(ProjectorScreen.Kind.STOP,true,false,true));
        assertEquals(ProjectorScreen.Kind.STOP,ProjectorScreen.beam(ProjectorScreen.Kind.STOP,true,true,true));
        assertEquals(ProjectorScreen.Kind.MIC,ProjectorScreen.beam(ProjectorScreen.Kind.MIC,false,false,true));
        assertEquals(ProjectorScreen.Kind.KEY,ProjectorScreen.beam(ProjectorScreen.Kind.KEY,false,false,true));
    }
    @Test public void gestureStartRequiresReadyStateAndSkipsProbe(){
        assertFalse(VoiceActivity.gestureEligible(false,false,false,false));
        assertTrue(VoiceActivity.gestureEligible(true,false,false,false));
        assertFalse(VoiceActivity.gestureEligible(true,true,false,false));
        assertFalse(VoiceActivity.gestureEligible(true,false,true,false));
        assertFalse(VoiceActivity.gestureEligible(true,false,false,true));
    }
    @Test public void gestureExtraRequiresExplicitFlag(){
        assertFalse(VoiceActivity.gestureExtraValue(null));
        assertFalse(VoiceActivity.gestureExtraValue(new Intent()));
        Intent flagged=new Intent().putExtra(VoiceActivity.GESTURE_START,true);
        assertTrue(VoiceActivity.gestureExtraValue(flagged));
        assertFalse(VoiceActivity.gestureExtraValue(new Intent().putExtra(VoiceActivity.GESTURE_START,false)));
    }
    @Test public void projectorMicIsAGlyphWithoutACaption(){
        assertEquals(ProjectorScreen.Kind.STOP,ProjectorScreen.page(true,false,false,true).kind);
        assertEquals(ProjectorScreen.Kind.NONE,ProjectorScreen.page(true,false,true,false).kind);
        ProjectorScreen.Page mic=ProjectorScreen.page(false,false,false,false);
        assertEquals(ProjectorScreen.Action.MIC,mic.action);
        assertEquals(ProjectorScreen.Kind.MIC,mic.kind);
        assertEquals(ProjectorScreen.Kind.KEY,ProjectorScreen.page(false,true,false,false).kind);
        assertEquals(ProjectorScreen.Kind.MIC,ProjectorScreen.page(false,true,true,false).kind);
        assertEquals(ProjectorScreen.Kind.NONE,ProjectorScreen.beam(ProjectorScreen.Kind.MIC,true,false));
        assertEquals(ProjectorScreen.Kind.STOP,ProjectorScreen.beam(ProjectorScreen.Kind.MIC,true,true));
        assertEquals(ProjectorScreen.Kind.MIC,ProjectorScreen.beam(ProjectorScreen.Kind.MIC,false,false));
        float[] head=ProjectorGlyph.micParts()[0];
        assertTrue(head[2]>=0.40f && head[2]==head[3]);
        assertTrue(ProjectorGlyph.partsHold(ProjectorGlyph.micParts()));
        assertTrue(ProjectorGlyph.partsHold(ProjectorGlyph.stopParts()));
        assertEquals(0xff00ff00,ProjectorGlyph.INK);
        assertEquals(0xff000000,ProjectorGlyph.FIELD);
    }
    @Test @Config(sdk=32)
    public void gestureOpenDrawsOneMicAndNoWords(){
        Intent intent=new Intent().putExtra(VoiceActivity.GESTURE_START,true);
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class,intent).setup()){
            VoiceActivity activity=ui.get();
            View root=activity.getWindow().getDecorView();
            ProjectorGlyph glyph=glyph(root);
            assertEquals(ProjectorScreen.Kind.MIC,glyph.kind());
            assertTrue(glyph.crisp());
            assertEquals(ProjectorGlyph.FIELD,((android.graphics.drawable.ColorDrawable)glyph.getBackground()).getColor());
            assertEquals(0,count(root,Button.class));
            assertEquals(0,count(root,EditText.class));
            assertFalse(anyWords(root));
            assertFalse(PinAssistant.control.busy());
            glyph.performClick();
            assertFalse(PinAssistant.control.busy());
        }
    }
    @Test @Config(sdk=32)
    public void plainAndAssistOpenDrawGlyphNotSettings(){
        Intent[] intents=new Intent[]{new Intent(),new Intent().setAction(Intent.ACTION_ASSIST)};
        for(Intent intent:intents){
            try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class,intent).setup()){
                View root=ui.get().getWindow().getDecorView();
                ProjectorGlyph drawn=glyph(root);
                assertEquals(intent.getAction(),ProjectorScreen.Kind.MIC,drawn.kind());
                assertEquals(0,count(root,Button.class));
                assertEquals(0,count(root,EditText.class));
                assertEquals(0,count(root,android.widget.CheckBox.class));
                assertFalse(anyWords(root));
                drawn.performClick();
                assertFalse(PinAssistant.control.busy());
                assertNull(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
            }
        }
    }
    @org.robolectric.annotation.Implements(value=PinAssistant.class,isInAndroidSdk=false)
    public static class ReadyPin {
        @org.robolectric.annotation.Implementation protected static boolean unlocked(android.content.Context c){return true;}
        @org.robolectric.annotation.Implementation protected static boolean commandAllowed(android.content.Context c){return true;}
        @org.robolectric.annotation.Implementation protected static boolean vaultReadable(android.content.Context c){return true;}
    }
    @Test @Config(sdk=32,shadows={ReadyPin.class},instrumentedPackages="pin.live")
    public void twoIdenticalFailuresAndMissingServiceRecoverWithoutAnotherPress(){
        android.app.Application app=org.robolectric.RuntimeEnvironment.getApplication();
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofHours(12));
        PinAssistant.control.revoke(android.os.SystemClock.elapsedRealtime());
        org.robolectric.shadows.ShadowLooper main=org.robolectric.shadows.ShadowLooper.shadowMainLooper();
        main.idleFor(java.time.Duration.ofMillis(1100));
        try(ActivityController<VoiceActivity> ui=Robolectric.buildActivity(VoiceActivity.class).setup()){
            ProjectorGlyph g=glyph(ui.get().getWindow().getDecorView());
            for(int repeat=0;repeat<3;repeat++){
                assertEquals(ProjectorScreen.Kind.MIC,g.kind());
                g.performClick();
                assertTrue(PinAssistant.control.busy());
                assertEquals(ProjectorScreen.Kind.NONE,g.kind());
                main.idleFor(java.time.Duration.ofMillis(760));
                assertEquals(ProjectorScreen.Kind.WAIT,g.kind());
                if(repeat<2){
                    PinAssistant.control.cancel(android.os.SystemClock.elapsedRealtime());
                    WearCall.result("same failure");
                }else main.idleFor(java.time.Duration.ofMillis(2300));
                assertFalse(PinAssistant.control.busy());
                assertEquals(ProjectorScreen.Kind.MIC,g.kind());
                main.idleFor(java.time.Duration.ofMillis(1100));
            }
        }finally{WearCall.hangUp();}
    }
    private static ProjectorGlyph glyph(View root){
        if(root instanceof ProjectorGlyph)return (ProjectorGlyph)root;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                ProjectorGlyph found=glyph(group.getChildAt(i));
                if(found!=null)return found;
            }
        }
        return null;
    }
    private static int count(View root,Class<?> type){
        int n=type.isInstance(root)?1:0;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++)n+=count(group.getChildAt(i),type);
        }
        return n;
    }
    private static boolean anyWords(View root){
        if(root instanceof TextView){
            CharSequence text=((TextView)root).getText();
            if(text!=null && text.length()>0)return true;
        }
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++)if(anyWords(group.getChildAt(i)))return true;
        }
        return false;
    }
}
