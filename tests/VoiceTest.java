package pin.live;
public final class VoiceTest {
    public static void main(String[] args){
        VoiceGate g=new VoiceGate();
        assert !g.ready();
        long first=g.begin();
        assert !g.ready();
        g.cancel();
        assert !g.committed(first,true);
        long next=g.begin();
        assert !g.committed(first,true);
        assert g.committed(next,true);
        assert g.ready();
        assert !g.committed(next,true);
        g.cancel();
        long last=g.begin();assert !g.committed(last,false);
        assert !g.ready() && !g.committed(last,true);
        assert Release815.components("2026-08-15.0","2026-08-15.0","2026-08-15.0");
        assert !Release815.components("2026-08-15.0",null,"2026-08-15.0");
        System.out.println("Voice indication, cancel, stale frame and version checks OK");
    }
}
