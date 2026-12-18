package pin.live;

/** Process-local, one-use dispatch from the system-bound VoiceInteractionSession. */
final class AssistantGate {
    private long issued=-1;
    static boolean supported(int flags){
        // Android SHOW_WITH_ASSIST and SHOW_WITH_SCREENSHOT carry context, not the source.
        int source=flags & ~3;
        return source==4 || source==32;
    }
    boolean issue(int flags,boolean optedIn,long now){
        cancel();
        if(!optedIn || !supported(flags))return false;
        issued=now;
        return true;
    }
    boolean consume(long now){
        long start=issued;
        cancel();
        return start>=0 && now>=start && now-start<3000;
    }
    void cancel(){issued=-1;}
}
