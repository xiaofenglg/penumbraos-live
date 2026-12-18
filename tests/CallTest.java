package pin.live;
public final class CallTest implements PinCall.Host {
    boolean ledError, fault, light, mic, safe=true, display=true;
    int stops, connections;
    long deadline;
    PinCall call=new PinCall(this);
    public boolean available(){if(fault)throw new IllegalStateException();return safe;}
    public boolean indicate(boolean on){if(on && ledError)throw new Error("Privacy MCU service not connected");light=on && display;return light==on;}
    public void connect(long id){assert light && !mic;connections++;}
    public void capture(long id){assert light && safe;mic=true;}
    public void stop(long id){assert light || !display;mic=false;stops++;}
    public void alarm(long id,long when){deadline=when;}
    void check(){
        assert !call.tap(1,0);
        call.enable(true);
        display=false;
        assert call.tap(2,1) && connections==0 && !mic;
        display=true;
        assert call.tap(3,2) && !mic && light;
        assert call.tap(3,3) && connections==1;
        assert call.tap(4,4) && !light;
        call.connected(3,6);assert !mic;
        call.tap(5,7);call.connected(5,8);assert mic;
        call.dialogue(5,600007);assert deadline==1200007;
        call.tick(5,600008);assert mic;
        call.tick(5,1200007);assert !mic && !light;
        call.tap(6,1200008);call.connected(6,1200009);assert mic;
        display=false;call.tick(6,1200010);assert !mic && !light;
        display=true;call.tap(7,1200020);call.connected(7,1200021);
        safe=false;call.tick(7,1200022);assert !mic;
        safe=true;call.tap(8,1300000);call.connected(8,1315000);assert !mic;
        call.tap(9,1400000);call.connected(9,1400001);call.tap(10,1400002);
        assert !mic && !light && stops==6;
        call.tap(11,1500000);call.connected(11,1500001);call.enable(false);
        assert !light && !mic && !call.tap(12,1500002);
        call.enable(true);call.tap(13,1600000);call.connected(13,1600001);
        fault=true;
        try{call.tick(13,1600002);throw new AssertionError();}catch(IllegalStateException expected){}
        assert !mic && !light;
        fault=false;
        call.tap(14,1700000);call.connected(14,1700001);
        ledError=true;
        try{call.tick(14,1700002);}catch(Error expected){if(expected instanceof AssertionError)throw expected;}
        assert !mic && !light : "MCU error left microphone active";
        System.out.println("PinCall lifecycle OK");
    }
    public static void main(String[] args){new CallTest().check();}
}
