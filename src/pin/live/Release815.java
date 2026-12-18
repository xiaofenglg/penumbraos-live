package pin.live;

/** Serialized by the host looper. Versions describe compatibility, not signer identity. */
final class Release815 {
    interface Platform {
        boolean matches();
        boolean safe();
        boolean acquire();
        void release();
        boolean light(boolean on);
    }
    private static final String RELEASE="2026-08-15.0";
    static boolean componentMatches(String version){return RELEASE.equals(version);}
    static boolean matches(String arcos,String system,String hook,String server,String injector){
        if(!"2026-05-29.1".equals(system) || !componentMatches(server) || !componentMatches(injector))
            return false;
        return "1.1.5 (101.000105.08.20)".equals(arcos) && componentMatches(hook);
    }
    static boolean components(String hook,String server,String injector){
        return componentMatches(hook) && componentMatches(server) && componentMatches(injector);
    }
    private final Platform platform;
    private boolean held, attempted;
    Release815(Platform platform){this.platform=platform;}
    boolean ready(){return platform.safe() && (held || platform.matches());}
    void release(){
        if(held){platform.release();held=false;}
    }
    boolean indicate(boolean on){
        if(!on){
            try{
                if(!attempted)return true;
                if(!platform.light(false))return false;
                attempted=false;
                return true;
            }finally{release();}
        }
        if(!held){
            if(!platform.acquire())return false;
            held=true;
        }
        attempted=true;
        return platform.light(true);
    }
}
