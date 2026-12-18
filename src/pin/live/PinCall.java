package pin.live;

/** Embed in a device host. Serialize callbacks on one thread, using elapsedRealtime milliseconds. */
public final class PinCall {
    public interface Host {
        boolean available();
        /** Set and verify hardware indication. Must be idempotent. */
        boolean indicate(boolean on);
        void connect(long id);
        void capture(long id);
        /** Synchronously release local audio before returning. */
        void stop(long id);
        void alarm(long id,long deadline);
    }
    private final Host host;
    private boolean enabled, live, blocked;
    private long lastPress=-1, id=-1, deadline;
    public PinCall(Host host){this.host=host;}
    public void enable(boolean value){
        enabled=value;
        if(!enabled)close(id);
    }
    /** Single taps and resolved holds use one serial per physical press. Return false to preserve the stock gesture. */
    public boolean tap(long press,long now){
        if(!enabled)return false;
        if(blocked || press<=lastPress)return true;
        lastPress=press;
        if(id>=0){close(id);return true;}
        if(!host.available())return true;
        boolean indicated=false;
        blocked=true;
        try{
            indicated=host.indicate(true);
        }finally{
            if(!indicated)blocked=!host.indicate(false);
        }
        if(!indicated)return true;
        blocked=false;
        id=press;
        try {
            arm(now+15000);
            host.connect(press);
        }catch(RuntimeException | Error failure){close(press);throw failure;}
        return true;
    }
    private void arm(long when){
        deadline=when;
        try{host.alarm(id,when);}
        catch(RuntimeException | Error failure){close(id);throw failure;}
    }
    private boolean valid(long session,long now){
        if(id<0 || id!=session)return false;
        try {
            if(now>=deadline || !host.available() || !host.indicate(true)){
                close(session);return false;
            }
            return true;
        }catch(RuntimeException | Error failure){close(session);throw failure;}
    }
    public void connected(long session,long now){
        if(live || !valid(session,now))return;
        live=true;
        try {
            arm(now+600000);
            host.capture(session);
        }catch(RuntimeException | Error failure){close(session);throw failure;}
    }
    /** Host only sends non-empty user or assistant speech events. */
    public void dialogue(long session,long now){
        if(live && valid(session,now) && now+600000>deadline)arm(now+600000);
    }
    public void tick(long session,long now){
        if(valid(session,now))arm(deadline);
    }
    public void close(long session){
        if(session<0 || id!=session)return;
        id=-1;live=false;
        blocked=true;
        host.stop(session);
        blocked=!host.indicate(false);
    }
}
