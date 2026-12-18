package pin.live;
import org.json.JSONObject;
public final class VolumeTest {
    static JSONObject input(String text,int at)throws Exception{
        return new JSONObject().put("type","session.input_transcript.delta").put("delta",text)
            .put("start_ms",at).put("end_ms",at+100);
    }
    public static void main(String[] args)throws Exception{
        CallVolume v=new CallVolume();
        assert v.receive(input("请把音",100));
        assert v.receive(input("量调小一点。",200));
        assert v.take()==60;
        v.applied(60);
        assert !v.receive(input("量调小一点。",200));
        assert v.take()==-1;
        assert !v.receive(input("音量调大",400).put("type","session.output_transcript.delta"));
        assert v.take()==-1;
        assert v.receive(input("不要",800));
        assert v.receive(input("調大音量",900));
        assert v.take()==-1;
        assert v.receive(input("聲音大一點",1600)) && v.take()==100;
        v.applied(100);
        assert v.receive(input("把音量调到50%",2300)) && v.take()==50;
        assert v.receive(input("声音小一点是什么意思",3000)) && v.take()==-1;
        assert v.receive(input("恢复音量",3700)) && v.take()==100;
        assert v.receive(input("大声一点",4400)) && v.take()==140;
        assert v.receive(input("音量调到0%",5100)) && v.take()==20;
        assert v.receive(input("音量调到300%",5800)) && v.take()==140;
        assert v.receive(input("调小音量",6500));
        v.clear();
        assert v.take()==-1;
        CallVolume spoken=new CallVolume();
        assert spoken.receive(input("请帮我把音量调到百分之五十。",100));
        assert spoken.take()==50 : "Spoken percentage ignored";
        assert spoken.receive(input("聲音",300).put("event_id","a"));
        assert spoken.receive(input("再小一點",300).put("event_id","b"));
        assert !spoken.receive(input("再小一點",300).put("event_id","b"));
        assert spoken.take()==60;
        assert spoken.receive(input("請幫我把你的聲音調低一點吧",600)) && spoken.take()==60;
        assert spoken.receive(input("调高一点",900)) && spoken.take()==140;
        assert spoken.receive(input("音量调到一半",1100)) && spoken.take()==50;
        assert spoken.receive(input("音量調到百分之二十五",1300)) && spoken.take()==25;
        assert spoken.receive(input("请不要把声音调大",1500)) && spoken.take()==-1;
        assert spoken.receive(input("上网查一下怎么调大音量",1800)) && spoken.take()==-1;
        assert spoken.receive(input("你可以帮我把音量调小一点吗？",2600)) && spoken.take()==60;
        CallVolume delayed=new CallVolume();
        assert delayed.receive(input("帮我把音量调到",100));
        assert delayed.take()==-1;
        assert delayed.receive(input("百分之四十",200));
        assert delayed.take()==40 : "Delayed completion of one spoken command lost";
        assert delayed.receive(input("今天天气如何",300));
        assert delayed.receive(input("声音小一点",2400));
        assert delayed.take()==60 : "Different utterances merged";
        assert delayed.receive(input("不要",2500));
        assert delayed.take()==-1;
        assert delayed.receive(input("调大音量",2600));
        assert delayed.take()==-1 : "Delayed negation lost";
        delayed.clear();
        assert delayed.receive(input("请将音量降低到百分之四十",4000)) && delayed.take()==40;
        assert delayed.receive(input("再小一点",5000)) && delayed.take()==60;
        assert delayed.receive(input("再大一点",6000)) && delayed.take()==140;
        System.out.println("Local voice volume commands, fragments, bounds, no model echo OK");
    }
}
