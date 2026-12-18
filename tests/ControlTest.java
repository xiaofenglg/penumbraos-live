package pin.live;

public final class ControlTest {
    public static void main(String[] args){
        assert ControlGate.route(null)==ControlGate.UNKNOWN;
        assert ControlGate.route("/start")==ControlGate.UNKNOWN;
        assert ControlGate.route("pin.live.penumbra.KEY")==ControlGate.UNKNOWN;
        assert ControlGate.route("pin.live.penumbra.START.extra")==ControlGate.UNKNOWN;
        assert ControlGate.route("pin.live.penumbra.STATUS")==ControlGate.STATUS;
        assert ControlGate.route("pin.live.penumbra.PROBE")==ControlGate.PROBE;
        assert ControlGate.route("pin.live.penumbra.START")==ControlGate.START;
        assert ControlGate.route("pin.live.penumbra.STOP")==ControlGate.STOP;
        ControlGate gate=new ControlGate();
        assert !gate.take(0);
        gate.arm(10);
        assert gate.take(11) && !gate.take(12);
        gate.arm(100);
        assert !gate.take(30100);
        gate.arm(40000);
        gate.cancel();
        assert !gate.take(40001);
        System.out.println("Explicit local commands, one-time consent, expiry and cancellation OK");
    }
}
