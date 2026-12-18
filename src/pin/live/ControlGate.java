package pin.live;

/** Main-thread, process-local approval for one command. Never enables gestures. */
final class ControlGate {
    static final int UNKNOWN=0,STATUS=1,PROBE=2,START=3,STOP=4;
    private long armedAt=-1;
    static int route(String action){
        if(action==null)return UNKNOWN;
        switch(action){
            case "pin.live.penumbra.STATUS":return STATUS;
            case "pin.live.penumbra.PROBE":return PROBE;
            case "pin.live.penumbra.START":return START;
            case "pin.live.penumbra.STOP":return STOP;
            default:return UNKNOWN;
        }
    }
    void arm(long now){armedAt=now;}
    void cancel(){armedAt=-1;}
    boolean take(long now){
        long when=armedAt;
        cancel();
        return when>=0 && now>=when && now-when<30000;
    }
}
