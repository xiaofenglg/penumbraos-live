package pin.live;

/** Each Link owns its callbacks. Never treat a cloud connection as proof of local audio. */
final class DuplexCheck {
    static final int WAIT=0, READY=1, FAULT=2;
    private long requested=-1;
    private boolean input,output;
    void request(long now){requested=now;}
    boolean working(long now){
        return requested>=0 && now>=requested && ((input && output) || now-requested<5000);
    }
    int signal(boolean microphone,long now){
        if(!working(now))return FAULT;
        if(input && output)return WAIT;
        if(microphone)input=true;
        else output=true;
        return input && output?READY:WAIT;
    }
}
