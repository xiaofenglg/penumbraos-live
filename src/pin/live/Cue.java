package pin.live;

/** Local two-note cue. Playback position verifies the mixer path, not physical audibility. */
final class Cue {
    static final int RATE=24000, FRAMES=RATE*3/10;
    static final int PENDING=0, PLAYED=1, FAILED=2;
    private final long start;
    Cue(long now){start=now;}
    static short[] samples(boolean rising){
        short[] pcm=new short[FRAMES];
        int pulse=RATE/8;
        for(int n=0;n<2;n++){
            double frequency=(n==0)==rising?660:990;
            int offset=n*(FRAMES-pulse);
            for(int i=0;i<pulse;i++){
                double envelope=Math.min(1,Math.min(i,pulse-1-i)/(RATE*0.01));
                pcm[offset+i]=(short)(6000*envelope*Math.sin(2*Math.PI*frequency*i/RATE));
            }
        }
        return pcm;
    }
    int check(long now,boolean audibleStream,boolean speaker,int frames){
        if(now<start || now-start>=1000 || !audibleStream || frames<0 || frames>FRAMES)return FAILED;
        if(frames>0 && !speaker)return FAILED;
        return frames>=FRAMES-RATE/50?PLAYED:PENDING;
    }
}
