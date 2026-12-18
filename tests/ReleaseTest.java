package pin.live;
public final class ReleaseTest implements Release815.Platform,DeviceHost.Media {
    String os="1.1.5 (101.000105.08.20)", injector="2026-05-29.1";
    String[] versions={"2026-08-15.0","2026-08-15.0","2026-08-15.0"};
    boolean runtimeFault, granted=true,focus,lit,mic,unsafe,lightFault,failStop;
    int opens, releases;
    public boolean matches(){return Release815.matches(os,injector,versions[0],versions[1],versions[2]);}
    public boolean safe(){return !unsafe;}
    public boolean acquire(){assert !focus;return focus=granted;}
    public void release(){assert focus;focus=false;releases++;}
    public boolean light(boolean on){
        if(on && runtimeFault)throw new IllegalStateException("LED unavailable");
        if(on && lightFault)throw new Error("MCU offline");
        if(!on)assert !mic;
        lit=on;return true;
    }
    public void open(long id){assert focus && lit;opens++;}
    public void start(long id){assert focus && lit;mic=true;}
    public void end(long id){if(failStop)throw new IllegalStateException();mic=false;}
    void checkIndicatorFailure(){
        Release815 r=new Release815(this);
        DeviceHost h=host(r);
        h.enable(true);
        try{h.gesture("SINGLE_TAP",1,1,0);}catch(IllegalStateException expected){}
        assert !focus && !mic && !lit && releases==1 : "Focus leaked after LED exception";
    }
    DeviceHost host(Release815 r){
        return new DeviceHost(new DeviceHost.Board(){
            public boolean ready(){return r.ready();}
            public boolean indicator(boolean on){return r.indicate(on);}
            public void schedule(long id,long t){}
        },this);
    }
    void run(){
        String base=versions[1];
        assert matches();
        assert !Release815.matches("unknown",injector,base,base,base);
        assert !Release815.matches(os,injector,base+"x",base,base);
        assert !Release815.matches(os,injector,base,base,null);
        ReleaseTest pin=new ReleaseTest();
        DeviceHost line=pin.host(new Release815(pin));
        line.enable(true);
        line.gesture("SINGLE_TAP",1,1,0);
        assert pin.opens==1 && !pin.mic;
        line.event(1,"session.started","",100);
        assert pin.mic;
        line.gesture("SINGLE_TAP",1,2,2000);
        assert !pin.mic && !pin.focus;
        ReleaseTest fault=new ReleaseTest();
        fault.runtimeFault=true;
        fault.checkIndicatorFailure();
        Release815 r=new Release815(this);
        DeviceHost h=host(r);
        h.enable(true);
        for(int i=0;i<3;i++){
            versions[i]=null;h.gesture("SINGLE_TAP",1,i,0);
            versions[i]="2026-08-15.0";
        }
        injector="other";h.gesture("SINGLE_TAP",1,3,0);injector="2026-05-29.1";
        os="1.1.5";h.gesture("SINGLE_TAP",1,4,0);os="1.1.5 (101.000105.08.20)";
        granted=false;h.gesture("SINGLE_TAP",1,5,0);granted=true;
        lightFault=true;h.gesture("SINGLE_TAP",1,6,0);lightFault=false;
        assert opens==0 && !focus && !lit && releases==1;
        h.gesture("SINGLE_TAP",1,7,0);h.event(7,"session.started","",1);
        assert mic && focus;unsafe=true;h.tick(7,2);
        assert !mic && !lit && !focus && releases==2;
        unsafe=false;h.gesture("SINGLE_TAP",1,8,3);h.event(8,"session.started","",4);
        h.tick(8,600004);assert !mic && !lit && !focus && releases==3;
        h.gesture("SINGLE_TAP",1,9,700000);h.event(9,"session.started","",700001);
        failStop=true;
        try{h.enable(false);throw new AssertionError();}catch(IllegalStateException expected){}
        assert lit && mic;
        System.out.println("PenumbraOS 815 version, focus, safety and timeout OK");
    }
    public static void main(String[] args){new ReleaseTest().run();}
}
