package pin.live;

public final class AssistantTest {
    public static void main(String[] args){
        AssistantGate gate=new AssistantGate();
        assert !gate.issue(8,true,100);
        assert !gate.issue(16|4,true,101);
        assert !gate.issue(32,false,102);
        assert !gate.consume(103);
        assert gate.issue(4|1|2,true,104);
        assert gate.consume(105);
        assert !gate.consume(106);
        assert gate.issue(32,true,2000);
        assert !gate.consume(5001);
        assert gate.issue(4,true,6000);
        gate.cancel();
        assert !gate.consume(6001);
        assert !gate.issue(4|64,true,7000);
        System.out.println("Assistant gesture, notification, replay, revoke and expiry OK");
    }
}
