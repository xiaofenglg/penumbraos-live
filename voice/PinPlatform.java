package pin.live;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.provider.Settings;
import java.util.Arrays;

/** Reads only public version and capability metadata. No web requests and no audio access. */
final class PinPlatform {
    private static final String HOOK="com.penumbraos.hook", SERVER="com.penumbraos.server",
        BRIDGE="com.penumbraos.hook.injector", SYSTEM="com.penumbraos.systeminjector";
    private static final String RELEASE_SIGNER="d8a64e1c3a1afdc340c4b86feaacb88e2d81d66972afbd58e743b7c5b8d1cbdb";
    private final Context app;
    PinPlatform(Context context){app=context.getApplicationContext();}
    private String version(String pkg){
        try{return app.getPackageManager().getPackageInfo(pkg,0).versionName;}
        catch(PackageManager.NameNotFoundException|SecurityException error){return null;}
    }
    String system(){return version(SYSTEM);}
    String arcos(){
        try{return Settings.Global.getString(app.getContentResolver(),"penumbra.humane_display_version");}
        catch(SecurityException unavailable){return null;}
    }
    String issue(){
        if(!"Humane".equalsIgnoreCase(Build.MANUFACTURER)||!"Ai Pin".equalsIgnoreCase(Build.MODEL))
            return "系统未识别为 Humane Ai Pin";
        if(Build.VERSION.SDK_INT<31 || !android.os.Process.is64Bit()
            || !Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a"))return "需要 Android 12 以上的 ARM64 进程";
        if(arcos()==null)return "无法从系统读取 ARCOS 版本";
        if(!Release815.matches(arcos(),system(),version(HOOK),version(SERVER),version(BRIDGE)))
            return "系统版本或 PenumbraOS 组件不匹配";
        try{
            PackageManager pm=app.getPackageManager();
            byte[] digest=new byte[32];
            for(int i=0;i<digest.length;i++)digest[i]=(byte)Integer.parseInt(RELEASE_SIGNER.substring(i*2,i*2+2),16);
            for(String pkg:new String[]{HOOK,SERVER}){
                if(!pm.hasSigningCertificate(pkg,digest,PackageManager.CERT_INPUT_SHA256))
                    return "无法核对 Hook 或 Server 的发布签名";
            }
        }catch(SecurityException failure){return "系统不允许核验组件签名";}
        return null;
    }
    boolean network(){
        ConnectivityManager cm=app.getSystemService(ConnectivityManager.class);
        NetworkCapabilities cap=cm.getNetworkCapabilities(cm.getActiveNetwork());
        return cap!=null && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }
}
