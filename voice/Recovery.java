package pin.live;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.provider.Settings;

/** Resolve public system settings only. Existence of an activity never proves successful rollback. */
final class Recovery {
    private Recovery(){}
    static Intent defaults(Context context){
        return resolve(context,new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
    }
    static Intent details(Context context){
        return resolve(context,new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package",context.getPackageName(),null)));
    }
    static boolean available(Context context){return defaults(context)!=null && details(context)!=null;}
    private static Intent resolve(Context context,Intent action){
        try{
            PackageManager pm=context.getPackageManager();
            for(ResolveInfo target:pm.queryIntentActivities(action,
                    PackageManager.MATCH_DEFAULT_ONLY|PackageManager.MATCH_SYSTEM_ONLY)){
                ActivityInfo info=target.activityInfo;
                if(info==null || !info.exported || !info.enabled || info.applicationInfo==null
                    || !info.applicationInfo.enabled || (info.applicationInfo.flags&ApplicationInfo.FLAG_SYSTEM)==0)continue;
                if(info.permission!=null && context.checkSelfPermission(info.permission)!=PackageManager.PERMISSION_GRANTED)continue;
                return action.setComponent(new ComponentName(info.packageName,info.name));
            }
        }catch(SecurityException unavailable){return null;}
        return null;
    }
}
