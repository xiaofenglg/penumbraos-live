package pin.live;

/** A stalled host must not keep the Pin awake indefinitely. All calls on the controller looper. */
final class CallAwake {
    interface Lock {
        boolean held();
        void acquire(long timeout);
        void release();
    }
    private final Lock lock;
    private long expiry=-1;
    CallAwake(Lock lock){this.lock=lock;}
    boolean keep(long now){
        if(expiry!=-1 && (now>=expiry || !lock.held()))return false;
        if(expiry==-1 || expiry-now<=30000){
            lock.acquire(60000);
            expiry=now+60000;
        }
        return lock.held();
    }
    void end(){
        expiry=-1;
        if(lock.held())lock.release();
    }
}
