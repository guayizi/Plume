package app.plume.install;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import java.lang.reflect.*;
import java.util.*;

public final class Defaults {
    static final String APK="application/vnd.android.package-archive";
    static final String PKG="app.plume.install";
    static final String[] ACTIONS={Intent.ACTION_VIEW,Intent.ACTION_INSTALL_PACKAGE};
    static Intent probe(String action){
        return new Intent(action).setDataAndType(Uri.parse("content://app.plume.install.test/sample.apk"),APK);
    }
    static boolean ours(ResolveInfo r){
        return r!=null&&r.activityInfo!=null&&PKG.equals(r.activityInfo.packageName)
            &&(PKG+".Sheet").equals(r.activityInfo.name);
    }
    static String apply(Context c,boolean root)throws Exception{
        int user=android.os.Process.myUid()/100000;
        if(!root)return Bridge.service(c,null,user,null);
        String apk=c.getApplicationInfo().sourceDir.replace("'","'\\''");
        String cmd="CLASSPATH='"+apk+"' /system/bin/app_process /system/bin app.plume.install.Defaults "+user;
        return Bridge.run(new String[]{"su","-c",cmd},null);
    }
    public static void main(String[] args){
        try{
            if(android.os.Process.myUid()!=0)throw new SecurityException("未获得 Root 权限");
            if(Looper.myLooper()==null)Looper.prepareMainLooper();
            System.out.println(bind(Integer.parseInt(args[0])));
        }catch(Throwable t){System.err.println(reason(t));System.exit(1);}
    }
    static String reason(Throwable t){
        while(t.getCause()!=null&&t.getCause()!=t)t=t.getCause();
        return t.toString();
    }
    static String bind(int user)throws Exception{
        if(user<0)throw new IllegalArgumentException();
        Object pm=Class.forName("android.app.AppGlobals").getMethod("getPackageManager").invoke(null);
        Class<?> api=Class.forName("android.content.pm.IPackageManager");
        StringBuilder issues=new StringBuilder();
        for(String action:ACTIONS){
            try{set(pm,api,user,action);}
            catch(Throwable e){issues.append(action.equals(Intent.ACTION_VIEW)?"打开 APK · ":"请求安装 · ").append(reason(e)).append("\n");}
        }
        return issues.toString().trim();
    }
    static void set(Object pm,Class<?> api,int user,String action)throws Exception{
        Intent intent=probe(action);
        Class<?> flagType=Build.VERSION.SDK_INT>=33?long.class:int.class;
        Object flags=Integer.valueOf(PackageManager.MATCH_DEFAULT_ONLY);
        if(flagType==long.class)flags=Long.valueOf(PackageManager.MATCH_DEFAULT_ONLY);
        Method query=api.getMethod("queryIntentActivities",Intent.class,String.class,flagType,int.class);
        Object slice=query.invoke(pm,intent,APK,flags,user);
        List<?> list=(List<?>)slice.getClass().getMethod("getList").invoke(slice);
        Set<ComponentName> all=new LinkedHashSet<>();
        ComponentName target=null;
        int match=0;
        for(Object item:list){
            ResolveInfo r=(ResolveInfo)item;
            ComponentName cn=new ComponentName(r.activityInfo.packageName,r.activityInfo.name);
            all.add(cn);
            if(ours(r))target=cn;
            match=Math.max(match,r.match);
        }
        if(target==null)throw new IllegalStateException("系统未将轻羽列为候选安装器");
        IntentFilter filter=new IntentFilter(action);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        filter.addDataType(APK);
        filter.addDataScheme("content");
        ComponentName[] candidates=all.toArray(new ComponentName[0]);
        // Replace a competing preference only for this APK action and user.
        try{
            Method replace=api.getMethod("replacePreferredActivity",IntentFilter.class,int.class,ComponentName[].class,ComponentName.class,int.class);
            replace.invoke(pm,filter,match,candidates,target,user);
            return;
        }catch(NoSuchMethodException unavailable){
            // Older vendor interfaces may only provide addPreferredActivity.
        }
        try{
            Method add=api.getMethod("addPreferredActivity",IntentFilter.class,int.class,ComponentName[].class,ComponentName.class,int.class,boolean.class);
            add.invoke(pm,filter,match,candidates,target,user,true);
        }catch(NoSuchMethodException older){
            Method add=api.getMethod("addPreferredActivity",IntentFilter.class,int.class,ComponentName[].class,ComponentName.class,int.class);
            add.invoke(pm,filter,match,candidates,target,user);
        }
    }
}
