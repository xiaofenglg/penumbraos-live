package pin.live;

public final class CueTest {
    public static void main(String[] args){
        short[] up=Cue.samples(true), down=Cue.samples(false);
        assert up.length==Cue.FRAMES && up.length==down.length;
        assert !java.util.Arrays.equals(up,down);
        int audible=0;
        for(int i=0;i<up.length;i++){
            assert Math.abs((int)up[i])<=6000 && Math.abs((int)down[i])<=6000;
            if(up[i]!=0)audible++;
        }
        assert audible>up.length/2;
        assert up[0]==0 && up[up.length-1]==0;
        Cue trial=new Cue(1000);
        assert trial.check(1020,true,true,40)==Cue.PENDING;
        assert trial.check(1100,true,true,Cue.FRAMES/3)==Cue.PENDING;
        assert trial.check(1290,true,true,Cue.FRAMES)==Cue.PLAYED;
        assert new Cue(0).check(1000,true,true,Cue.FRAMES)==Cue.FAILED;
        assert new Cue(0).check(500,false,true,Cue.FRAMES)==Cue.FAILED;
        assert new Cue(0).check(500,true,false,Cue.FRAMES)==Cue.FAILED;
        assert new Cue(0).check(500,true,true,Cue.FRAMES+1)==Cue.FAILED;
        assert new Cue(0).check(800,true,false,0)==Cue.PENDING;
        assert new Cue(0).check(80,true,false,200)==Cue.FAILED;
        System.out.println("Cue samples, route, volume, playback and timeout OK");
    }
}
