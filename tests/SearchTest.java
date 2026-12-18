package pin.live;
import org.json.JSONObject;
public final class SearchTest {
    static JSONObject begin(String id)throws Exception{
        return new JSONObject().put("type","session.delegation.created")
            .put("delegation",new JSONObject().put("target","responses").put("id",id));
    }
    static JSONObject event(String id,String type)throws Exception{
        return new JSONObject().put("type","response.event").put("delegation_id",id)
            .put("event",new JSONObject().put("type",type));
    }
    public static void main(String[] args)throws Exception{
        LiveSearch w=new LiveSearch();
        assert !w.handle(new JSONObject().put("type","session.started"),0);
        assert w.handle(begin("first"),100);
        assert w.handle(begin("first"),15000);
        assert w.poll(15099)==null;
        JSONObject notice=new JSONObject(w.poll(15100));
        assert notice.getString("type").equals("session.instructions.append");
        assert notice.has("delegation_id") && notice.isNull("delegation_id");
        assert notice.getString("content").contains("超时");
        assert w.poll(16000)==null;
        w.handle(begin("next"),20000);
        w.handle(event("first","response.failed"),20100);
        assert w.poll(20101)==null;
        w.handle(event("next","response.web_search_call.completed"),21000);
        w.handle(event("next","response.completed"),22000);
        assert w.poll(40000)==null;
        for(String type:new String[]{"response.failed","response.incomplete","response.cancelled","error"}){
            w.handle(begin(type),41000);
            w.handle(event(type,type),41200);
            assert w.poll(41300).contains("没有查到");
            assert w.poll(61000)==null;
        }
        JSONObject err=new JSONObject().put("type","error")
            .put("error",new JSONObject().put("code","responses_validation_failed").put("message","not for output"));
        assert w.handle(err,62000);
        String note=w.poll(62000);
        assert note.contains("不可用") && !note.contains("not for output");
        assert !w.handle(new JSONObject().put("type","error").put("error",new JSONObject().put("code","invalid_auth")),63000);
        w.handle(begin("end"),64000);
        w.close();
        assert w.poll(99999)==null;
        System.out.println("Hosted search success, timeout, failure, stale events and hangup OK");
    }
}
