package pin.live;
public final class HostTest implements DeviceHost.Board, DeviceHost.Media {
    boolean offFault, stopFault, ledFault, light, mic, safe=true;
    long id, due;
    int opens, ends;
    public boolean ready(){return safe;}
    public boolean indicator(boolean on){if(offFault && !on)return false;if(ledFault && on)throw new Error("Privacy MCU service not connected");light=on;return true;}
    public void schedule(long session,long time){due=time;}
    public void open(long session){id=session;opens++;assert light && !mic;}
    public void start(long session){assert id==session && light;mic=true;}
    public void end(long session){assert session==id;if(stopFault)throw new IllegalStateException();mic=false;ends++;}
    void check(){
        DeviceHost h=new DeviceHost(this,this);
        assert !h.gesture("SINGLE_TAP",1,1,0);
        h.enable(true);
        assert !h.gesture("HOLD",2,2,0);
        assert !h.gesture("HOLD_RELEASE",1,2,0);
        assert !h.gesture("SINGLE_TAP",2,3,0);
        assert h.gesture("HOLD",1,4,0);
        assert h.gesture("HOLD",1,4,1);
        assert !h.gesture("HOLD_RELEASE",1,4,2);
        assert h.gesture("SINGLE_TAP",1,4,3);
        assert opens==1 && !mic;
        h.event(4,"session.started","",4);
        assert mic;
        h.event(4,"session.input_transcript.delta","你好",599999);
        h.event(4,"session.output_transcript.delta","你好",600010);
        h.event(4,"session.output_transcript.delta","  ",700000);
        h.event(4,"session.input_transcript.delta","　\u200b",700001);
        h.event(4,"session.output_transcript.delta","…",700002);
        h.event(4,"session.input_transcript.delta",null,700003);
        h.tick(4,1200009);assert mic;
        h.tick(4,1200010);assert !mic && !light && ends==1;
        h.gesture("SINGLE_TAP",1,5,1300000);
        h.event(4,"session.closed","",1300001);
        h.event(5,"session.started","",1300002);assert mic;
        safe=false;h.tick(5,1300003);assert !mic && !light;
        safe=true;
        h.gesture("SINGLE_TAP",1,6,1400000);
        h.event(6,"session.started","",1400001);
        stopFault=true;
        try{h.enable(false);throw new AssertionError();}catch(IllegalStateException expected){}
        assert light && mic;
        h.enable(true);
        h.gesture("SINGLE_TAP",1,7,1400002);
        assert opens==3 && light : "Failed stop must latch";
        DeviceHost fresh=new DeviceHost(this,this);
        stopFault=false;light=false;mic=false;
        fresh.enable(true);
        fresh.gesture("SINGLE_TAP",1,8,1500000);
        fresh.event(8,"session.started","",1500001);
        ledFault=true;fresh.tick(8,1500002);
        assert !mic && !light;
        ledFault=false;offFault=true;
        fresh.gesture("SINGLE_TAP",1,9,1600000);
        fresh.event(9,"session.started","",1600001);
        fresh.gesture("SINGLE_TAP",1,10,1600002);
        assert !mic && light;
        fresh.gesture("SINGLE_TAP",1,11,1600003);
        assert opens==5 && !mic;
        System.out.println("DeviceHost gesture, media and idle checks OK");
    }
    void hold(){
        DeviceHost h=new DeviceHost(this,this);
        assert !h.gesture("HOLD",1,1,0);
        h.enable(true);
        assert h.gesture("HOLD",1,2,1);
        h.event(2,"session.started","",2);
        assert !h.gesture("HOLD_RELEASE",1,2,3);
        assert mic && opens==1 && ends==0;
        assert h.gesture("SINGLE_TAP",1,3,4);
        assert !mic && ends==1;
        assert h.gesture("HOLD",1,4,5);
        h.event(4,"session.started","",6);
        assert h.gesture("HOLD",1,5,7);
        assert !mic && ends==2;
    }
    public static void main(String[] args){new HostTest().check();new HostTest().hold();}
}
