package pin.live;

import org.json.JSONObject;
import org.json.JSONException;

/** One per WebRTC connection, on its looper. Only metadata, never transcript or result text. */
final class LiveSearch {
    private String pending,lastId,notice;
    private long deadline;
    private int seq;
    private boolean unavailable;

    boolean handle(JSONObject msg,long now){
        switch(msg.optString("type")){
            case "session.delegation.created":{
                JSONObject work=msg.optJSONObject("delegation");
                if(work==null || !"responses".equals(work.optString("target")))return false;
                String id=work.optString("id","");
                if(!id.isEmpty() && !id.equals(lastId)){
                    pending=lastId=id;
                    deadline=now+15000;
                    notice=null;
                }
                return true;
            }
            case "response.event":{
                if(pending==null || !pending.equals(msg.optString("delegation_id")))return true;
                JSONObject event=msg.optJSONObject("event");
                if(event==null)return true;
                switch(event.optString("type")){
                    case "response.completed":pending=null;break;
                    case "error":case "response.failed":case "response.incomplete":case "response.cancelled":
                        pending=null;
                        notice="这次联网查询没有查到可靠结果。请立即简短告知用户，不猜测，不自动重试。";
                }
                return true;
            }
            case "error":{
                JSONObject e=msg.optJSONObject("error");
                if(e==null)return false;
                if("responses_validation_failed".equals(e.optString("code"))){
                    pending=null;
                    if(!unavailable)notice="本次会话的联网搜索不可用。请告知用户，继续普通对话，不再承诺查询。";
                    unavailable=true;
                    return true;
                }
                return e.optString("client_event_id","").startsWith("pin_search_");
            }
            default:return false;
        }
    }
    boolean waiting(){return pending!=null;}
    String poll(long now){
        if(pending!=null && now>=deadline){
            pending=null;
            notice="本次联网查询等待超时。请立即说还没有查到结果，不要猜测或自动重试。";
        }
        if(notice==null)return null;
        try{
            return new JSONObject().put("type","session.instructions.append")
                .put("event_id","pin_search_"+(++seq)).put("delegation_id",JSONObject.NULL)
                .put("content",notice).toString();
        }catch(JSONException impossible){throw new IllegalStateException(impossible);}
        finally{notice=null;}
    }
    void close(){pending=null;notice=null;}
}
