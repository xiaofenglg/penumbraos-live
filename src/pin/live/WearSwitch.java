package pin.live;

/** Android system callback -> one short-lived foreground service start. Main looper only. */
final class WearSwitch {
    static final int IGNORE=0,FIRST=1,SECOND=2,START=3,STOP=4;
    private static final long PROBE_MS=120000;
    private final AssistantGate source=new AssistantGate();
    private long trialEnd=-1,firstAt=-1,ignoreUntil,issued=-1,commandAt=-1,generation;
    private boolean confirmed,running;
    private long cueId;
    private int awaiting;

    void probe(long now){
        if(busy())throw new IllegalStateException("Already in use");
        confirmed=false;
        awaiting=0;
        trialEnd=now+PROBE_MS;
        firstAt=-1;
    }
    boolean probing(long now){return now<trialEnd;}
    long cueId(){return cueId;}
    boolean cueComplete(long id,boolean success,long now){
        if(id!=cueId || awaiting==0 || !probing(now))return false;
        int step=awaiting;
        awaiting=0;
        if(!success || step==SECOND)trialEnd=-1;
        confirmed=success && step==SECOND;
        return true;
    }
    boolean proven(){return confirmed;}
    boolean busy(){return running || issued>=0 || commandAt>=0;}

    /** Explicit user command start, never a system gesture. Returns ticket or -1 when blocked. */
    long command(long now,boolean canStart){
        if(busy() || !canStart || now<ignoreUntil)return -1;
        commandAt=now;
        generation++;
        return generation;
    }
    boolean expireCommand(long ticket,long now){
        if(commandAt<0 || generation!=ticket || now-commandAt<3000)return false;
        cancel(now);
        return true;
    }
    boolean claimCommand(long ticket,long now,boolean stillAllowed){
        if(commandAt<0 || generation!=ticket)return false;
        long start=commandAt;
        commandAt=-1;
        running=stillAllowed && now>=start && now-start<3000;
        return running;
    }
    long ticket(){return generation;}

    int press(int flags,boolean systemSelected,boolean canStart,long now){
        if(!source.issue(flags,systemSelected,now) || !source.consume(now))return IGNORE;
        if(busy()){cancel(now);return STOP;}
        if(probing(now)){
            if(awaiting!=0 || (firstAt>=0 && now-firstAt<1000))return IGNORE;
            awaiting=firstAt<0?FIRST:SECOND;
            if(firstAt<0)firstAt=now;
            cueId++;
            return awaiting;
        }
        if(!canStart || now<ignoreUntil)return IGNORE;
        issued=now;
        generation++;
        return START;
    }
    boolean claim(long ticket,long now,boolean stillAllowed){
        if(issued<0 || generation!=ticket)return false;
        long start=issued;
        issued=-1;
        running=stillAllowed && now>=start && now-start<3000;
        return running;
    }
    void cancel(long now){
        if(busy())ignoreUntil=now+1000;
        awaiting=0;
        running=false;
        issued=trialEnd=firstAt=commandAt=-1;
        source.cancel();
    }
    void revoke(long now){cancel(now);confirmed=false;}
}
