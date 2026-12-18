package pin.live;

public final class DuplexTest {
    public static void main(String[] args){
        DuplexCheck a=new DuplexCheck(), b=new DuplexCheck(), c=new DuplexCheck();
        assert a.signal(true,1)==DuplexCheck.FAULT : "no input before authorization";
        b.request(100);
        assert b.signal(true,105)==DuplexCheck.WAIT;
        assert b.signal(true,120)==DuplexCheck.WAIT;
        assert b.signal(false,300)==DuplexCheck.READY;
        assert b.signal(false,400)==DuplexCheck.WAIT;
        assert b.working(5100);
        c.request(4000);
        assert c.signal(false,5000)==DuplexCheck.WAIT;
        assert c.working(8999) && !c.working(9000);
        assert c.signal(true,9001)==DuplexCheck.FAULT;
        DuplexCheck d=new DuplexCheck();
        d.request(0);
        assert d.signal(false,2)==DuplexCheck.WAIT;
        assert d.signal(true,10)==DuplexCheck.READY;
        assert d.working(200000);
        DuplexCheck e=new DuplexCheck();
        e.request(4000);
        assert e.signal(true,3999)==DuplexCheck.FAULT;
        System.out.println("WebRTC duplex startup, early input, timeout and duplicate callbacks OK");
    }
}
