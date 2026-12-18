package pin.live;
public final class AwakeTest implements CallAwake.Lock {
    boolean held;
    int acquires, releases;
    public boolean held(){return held;}
    public void acquire(long timeout){assert timeout==60000;held=true;acquires++;}
    public void release(){assert held;held=false;releases++;}
    public static void main(String[] args){
        AwakeTest platform=new AwakeTest();
        CallAwake awake=new CallAwake(platform);
        assert !platform.held;
        assert awake.keep(500) && awake.keep(30499) && platform.acquires==1;
        assert awake.keep(30500) && platform.acquires==2;
        platform.held=false;
        assert !awake.keep(30501) && platform.acquires==2;
        awake.end();
        assert awake.keep(40000);
        assert !awake.keep(100000);
        awake.end();awake.end();
        assert !platform.held && platform.releases==1;
        System.out.println("Screen-off call wake timeout, renewal, loss and release OK");
    }
}
