package pin.live;

/** All calls run on the host's serialized event loop. */
public final class DeviceHost implements PinCall.Host {
    public interface Board {
        boolean ready();
        boolean indicator(boolean on);
        void schedule(long session,long elapsedDeadline);
    }
    public interface Media {
        void open(long session);
        void start(long session);
        void end(long session);
    }
    private final Board board;
    private final Media media;
    private final PinCall call=new PinCall(this);
    public DeviceHost(Board board,Media media){this.board=board;this.media=media;}
    public void enable(boolean enabled){call.enable(enabled);}
    public boolean gesture(String kind,int fingers,long eventId,long now){
        return fingers==1 && ("HOLD".equals(kind) || "SINGLE_TAP".equals(kind)) && call.tap(eventId,now);
    }
    public void event(long id,String type,String delta,long now){
        switch(type){
            case "session.started": call.connected(id,now);break;
            case "session.input_transcript.delta":
            case "session.output_transcript.delta":
                if(delta!=null && delta.codePoints().anyMatch(Character::isLetterOrDigit))call.dialogue(id,now);
                break;
            case "session.closed":
            case "error": call.close(id);break;
            default: break;
        }
    }
    public void tick(long id,long now){call.tick(id,now);}
    public boolean available(){return board.ready();}
    public boolean indicate(boolean on){
        try{return board.indicator(on);}
        catch(Error e){
            // Penumbra's disconnected LED provider throws plain Error.
            if(e.getClass()!=Error.class)throw e;
            return false;
        }
    }
    public void alarm(long id,long when){board.schedule(id,when);}
    public void connect(long id){media.open(id);}
    public void capture(long id){media.start(id);}
    public void stop(long id){media.end(id);}
}
