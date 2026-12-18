package pin.live;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.util.Arrays;
import javax.crypto.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

public final class DirectTest {
    static final String SDP="v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\nm=application 9 UDP/DTLS/SCTP webrtc-datachannel\r\n";
    static final String TEST="sk-"+"fixture".repeat(5);
    static final class Mock extends HttpsURLConnection {
        ByteArrayOutputStream body=new ByteArrayOutputStream();
        int status=201;
        String response=new JSONObject().put("transport",new JSONObject().put("type","webrtc").put("sdp",SDP)).toString();
        boolean closed;
        Mock()throws Exception{super(new URL("https://api.openai.com/v1/live/sessions"));}
        public void connect(){throw new AssertionError();}
        public void disconnect(){closed=true;}
        public boolean usingProxy(){return false;}
        public String getCipherSuite(){return null;}
        public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
        public OutputStream getOutputStream(){return body;}
        public InputStream getInputStream(){return new ByteArrayInputStream(response.getBytes(StandardCharsets.UTF_8));}
        public int getResponseCode(){return status;}
    }
    interface Action{void run()throws Exception;}
    static void reject(Action a)throws Exception{
        try{a.run();throw new AssertionError("accepted invalid data");}
        catch(IOException|java.security.GeneralSecurityException expected){}
    }
    public static void main(String[] args)throws Exception{
        KeyGenerator gen=KeyGenerator.getInstance("AES");
        gen.init(256);
        SecretKey key=gen.generateKey();
        byte[] raw=SecretBox.encode(TEST);
        byte[] sealed=SecretBox.seal(key,raw);
        assert !Arrays.equals(sealed,SecretBox.seal(key,raw));
        assert !new String(sealed,StandardCharsets.ISO_8859_1).contains(TEST);
        assert Arrays.equals(raw,SecretBox.open(key,sealed));
        reject(()->SecretBox.open(gen.generateKey(),sealed));
        sealed[16]^=1;
        reject(()->SecretBox.open(key,sealed));
        reject(()->SecretBox.open(key,new byte[4]));
        for(String bad:new String[]{"",TEST+"\r\nBad: x",TEST+" ",TEST+"汉","a".repeat(513)})
            reject(()->SecretBox.encode(bad));
        Mock ok=new Mock();
        assert SDP.equals(DirectSession.exchange(ok,()->raw,SDP,()->false));
        assert ok.closed && !ok.getInstanceFollowRedirects() && !ok.getUseCaches();
        assert ok.getRequestMethod().equals("POST");
        assert ok.getRequestProperty("Authorization").equals("Bearer "+TEST);
        assert Arrays.equals(raw,new byte[raw.length]);
        String payload=ok.body.toString("UTF-8");
        JSONObject message=new JSONObject(payload);
        assert !payload.contains(TEST);
        JSONObject config=message.getJSONObject("session");
        assert config.has("delegation") : "Live session cannot query weather";
        JSONObject delegation=config.getJSONObject("delegation");
        assert delegation.getString("type").equals("responses");
        JSONObject backend=delegation.getJSONObject("responses");
        assert backend.getString("model").equals("gpt-6-luna");
        assert backend.getString("tool_choice").equals("required");
        assert backend.getJSONArray("tools").length()==1;
        assert backend.getJSONArray("tools").getJSONObject(0).getString("type").equals("web_search");
        assert !payload.contains("user_location");
        assert config.getString("instructions").contains("城市");
        assert config.getString("instructions").contains("新闻") && config.getString("instructions").contains("音量");
        assert !backend.getString("instructions").contains("仅为天气");
        assert message.getJSONObject("session").getString("model").equals("gpt-live-1.1");
        assert !message.getJSONObject("session").getBoolean("store");
        JSONObject seed=message.getJSONObject("session").getJSONArray("input").getJSONObject(0);
        assert seed.getString("role").equals("developer") && seed.getString("type").equals("message");
        JSONObject part=seed.getJSONArray("content").getJSONObject(0);
        assert part.getString("type").equals("input_text") && part.getString("text").contains("中文");
        assert message.getJSONObject("transport").getString("sdp").equals(SDP);
        for(int code:new int[]{302,307,401,403,429,500}){
            Mock bad=new Mock();bad.status=code;
            reject(()->DirectSession.exchange(bad,()->SecretBox.encode(TEST),SDP,()->false));
            assert bad.closed;
        }
        for(String answer:new String[]{"{}", "x".repeat(65537),ok.response.replace("m=audio","m=video"),ok.response.replace("webrtc","other")}){
            Mock bad=new Mock();bad.response=answer;
            reject(()->DirectSession.exchange(bad,()->SecretBox.encode(TEST),SDP,()->false));
        }
        Mock noTransportType=new Mock();
        noTransportType.response=new JSONObject().put("transport",new JSONObject().put("sdp",SDP)).toString();
        reject(()->DirectSession.exchange(noTransportType,()->SecretBox.encode(TEST),SDP,()->false));
        Mock interrupted=new Mock();
        byte[] local=SecretBox.encode(TEST);
        reject(()->DirectSession.exchange(interrupted,()->local,SDP,
            ()->interrupted.body.size()>0));
        assert interrupted.closed && Arrays.equals(local,new byte[local.length]);
        Mock cancelled=new Mock();
        reject(()->DirectSession.exchange(cancelled,()->{throw new AssertionError();},SDP,()->true));
        reject(()->DirectSession.exchange(new Mock(),()->{throw new AssertionError();},SDP+"m=video 9\r\n",()->false));
        assert cancelled.closed && cancelled.body.size()==0;
        System.out.println("Device credential encryption and standalone WebRTC negotiation (mock HTTPS) OK");
    }
}
