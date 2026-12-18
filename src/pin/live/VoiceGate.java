package pin.live;

/** Foreground display sessions only. A late frame must never reopen a stopped call. */
final class VoiceGate {
    private long generation;
    private boolean waiting, shown;
    long begin(){waiting=true;shown=false;return ++generation;}
    boolean committed(long id,boolean visible){
        if(id!=generation || !waiting)return false;
        waiting=false;
        shown=visible;
        return shown;
    }
    boolean ready(){return shown;}
    void cancel(){generation++;waiting=false;shown=false;}
}
