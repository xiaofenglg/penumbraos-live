package pin.live;

/** What the laser page may do. The beam is one green diode, so the page
    carries a glyph or nothing. It does not carry a caption. */
public final class ProjectorScreen {
    enum Action { NONE, MIC, START, HANGUP }
    enum Kind { NONE, MIC, STOP, WAIT, KEY }

    static final class Page {
        final Action action;
        final Kind kind;
        Page(Action action,Kind kind){
            this.action=action;
            this.kind=kind;
        }
    }

    private ProjectorScreen(){}

    static Page page(boolean locked,boolean mic,boolean vault,boolean inCall){
        if(inCall)return new Page(Action.HANGUP,Kind.STOP);
        if(locked)return new Page(Action.NONE,Kind.NONE);
        if(!mic)return new Page(Action.MIC,Kind.MIC);
        if(!vault)return new Page(Action.NONE,Kind.KEY);
        return new Page(Action.START,Kind.MIC);
    }

    /** Press can blank the mic. The stop square waits until this process says the mic is open. */
    static Kind beam(Kind pageKind, boolean accepted, boolean recording){
        return beam(pageKind,accepted,recording,false);
    }
    static Kind beam(Kind pageKind,boolean accepted,boolean recording,boolean delayed){
        if(recording)return Kind.STOP;
        if(accepted)return delayed?Kind.WAIT:Kind.NONE;
        return pageKind;
    }
}
