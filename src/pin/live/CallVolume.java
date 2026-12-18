package pin.live;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** Session-only gain for the incoming voice. Never change the system mixer. */
final class CallVolume {
    private final StringBuilder words=new StringBuilder();
    private static final Pattern LEVEL=Pattern.compile("(?:声音|音量)(?:(?:调|设|调整|设置|降低|调低|提高|调高|调小|调大)?(?:到|为|至))(?:(?:百分之)([零一二三四五六七八九十百0-9]{1,3})|([0-9]{1,3})[%％]|(一半))");
    private static final Pattern MOVE=Pattern.compile(
        "(?:(?:声音|音量)(?:再)?(?:调|调得|调节|调整|变|放)?(大|高|响|增加|小|低|轻|降低)"
        +"|(?:再)?(调大|提高|增大|放大|调高|调低|调小|降低|减小)(?:音量|声音)?"
        +"|(?:再)?(大声|小声|轻声))(?:一?点儿?|一些|一档)?");
    private long lastEnd=-1;
    private String lastId="";
    private boolean tooLong;
    private int gain=100;
    boolean receive(JSONObject event){
        if(!"session.input_transcript.delta".equals(event.optString("type")))return false;
        long end=event.optLong("end_ms",-1);
        String id=event.optString("event_id","");
        if(end<0 || end<lastEnd || (end==lastEnd && (id.isEmpty() || id.equals(lastId))))return false;
        String fragment=event.optString("delta","");
        if(fragment.isEmpty())return false;
        // A stalled network can split one utterance or deliver several together.
        long start=event.optLong("start_ms",-1);
        if(lastEnd>=0 && start>=0 && start-lastEnd>450)clear();
        lastId=id;
        lastEnd=end;
        if(words.length()+fragment.length()>48)tooLong=true;
        if(!tooLong)words.append(fragment);
        return true;
    }
    void clear(){words.setLength(0);tooLong=false;}
    private static int number(String n){
        if(n.matches("[0-9]{1,3}"))return Integer.parseInt(n);
        if("一百".equals(n))return 100;
        String digits="零一二三四五六七八九";
        if(n.length()==1 && digits.contains(n))return digits.indexOf(n);
        if(!n.matches("[一二三四五六七八九]?十[一二三四五六七八九]?"))return -1;
        return (n.startsWith("十")?10:10*digits.indexOf(n.charAt(0)))+
            (n.endsWith("十")?0:digits.indexOf(n.charAt(n.length()-1)));
    }
    int take(){
        int level=parse();
        if(level>=0)clear();
        return level;
    }
    private int parse(){
        String cmd=tooLong?"":words.toString().replace("。","").replaceAll("[\\s！？?，,、!]+","")
            .replace('聲','声').replace('點','点').replace('調','调').replace('請','请')
            .replace('幫','帮').replace('復','复').replace('設','设').replace('為','为')
            .replace('輕','轻').replace('嗎','吗').replace('檔','档').replace('兒','儿')
            .replaceFirst("^(?:你)?(?:能不能|可以|能)?请?(?:帮我|给我)?(?:把|将)?(?:你的)?","")
            .replaceFirst("(?:吧|好吗|吗|谢谢|[.])$","");
        Matcher level=LEVEL.matcher(cmd);
        if(level.matches()){
            int n=level.group(3)!=null?50:number(level.group(1)!=null?level.group(1):level.group(2));
            return n<0?-1:clamp(n);
        }
        if(cmd.matches("(?:恢复|重置)(?:默认)?音量"))return 100;
        if(cmd.matches("再[大小]一?点儿?"))return clamp(gain+(cmd.contains("小")?-40:40));
        Matcher move=MOVE.matcher(cmd);
        if(!move.matches())return -1;
        String direction=move.group(1)!=null?move.group(1):move.group(2)!=null?move.group(2):move.group(3);
        return clamp(gain+(direction.matches(".*[小低轻减降].*")?-40:40));
    }
    private static int clamp(int level){return Math.min(140,Math.max(20,level));}
    void applied(int level){gain=clamp(level);}
    int current(){return gain;}
}
