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
    static final String[] SCHEMES={"content","file"};
    static final String[] LABELS={"打开 APK","请求安装"};
    static Intent probe(String action,String scheme){
        String uri="file".equals(scheme)?"file:///storage/emulated/0/Download/sample.apk":
            "content://app.plume.install.test/sample.apk";
        return new Intent(action).addCategory(Intent.CATEGORY_DEFAULT).setDataAndType(Uri.parse(uri),APK);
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
        IBinder service=(IBinder)Class.forName("android.os.ServiceManager")
            .getMethod("getService",String.class).invoke(null,"package");
        if(service==null)throw new IllegalStateException("系统包管理服务不可用");
        Object pm=Class.forName("android.content.pm.IPackageManager$Stub")
            .getMethod("asInterface",IBinder.class).invoke(null,service);
        Class<?> api=Class.forName("android.content.pm.IPackageManager");
        return configure(pm,api,user);
    }
    static String configure(Object pm,Class<?> api,int user){
        List<String> issues=new ArrayList<>();
        for(int i=0;i<ACTIONS.length;i++){
            String action=ACTIONS[i];
            Candidates[] entries=new Candidates[SCHEMES.length];
            for(int j=0;j<entries.length;j++){
                try{entries[j]=candidates(pm,api,user,probe(action,SCHEMES[j]));}
                catch(Exception e){issues.add(LABELS[i]+" · "+SCHEMES[j]+" · "+failure(e));}
            }
            // A MIME-only preference covers both content and file. Android checks
            // the stored candidate set when resolving, so split differing sets.
            Candidates a=entries[0],b=entries[1];
            boolean shared=a!=null&&b!=null&&a.match==b.match&&a.all.equals(b.all);
            for(int j=0;j<entries.length;j++){
                if(entries[j]==null)continue;
                try{set(pm,api,user,action,shared?null:SCHEMES[j],entries[j]);}
                catch(Exception e){
                    issues.add(LABELS[i]+(shared?"":" · "+SCHEMES[j])+" · "+failure(e));
                }
                if(shared)break;
            }
        }
        return String.join("\n",issues);
    }
    static String failure(Throwable t){
        while(t instanceof InvocationTargetException&&t.getCause()!=null)t=t.getCause();
        if(t instanceof SecurityException)return "系统拒绝修改默认应用，请检查授权或尝试另一种方式";
        if(t instanceof NoSuchMethodException)return "此系统缺少所需的包管理接口";
        return t instanceof IllegalStateException&&t.getMessage()!=null?t.getMessage():reason(t);
    }
    static class Status {
        final String[] handlers=new String[ACTIONS.length*SCHEMES.length];
        int saved,locked,resolved,failed;
        boolean preferencesKnown;
        String title(){
            if(locked==handlers.length)return "已锁定";
            if(locked>0)return "部分锁定";
            if(failed>0)return "检测不全";
            if(resolved==handlers.length)return "当前为轻羽";
            return resolved>0?"部分由轻羽打开":"去锁定";
        }
    }
    static Status inspect(PackageManager pm){
        Status state=new Status();
        List<IntentFilter> filters=new ArrayList<>();
        List<ComponentName> components=new ArrayList<>();
        try{
            pm.getPreferredActivities(filters,components,PKG);
            state.preferencesKnown=true;
        }catch(RuntimeException ignored){filters.clear();components.clear();}
        int index=0;
        for(String action:ACTIONS)for(String scheme:SCHEMES){
            Intent intent=probe(action,scheme);
            try{
                ResolveInfo r=pm.resolveActivity(intent,PackageManager.MATCH_DEFAULT_ONLY);
                boolean saved=false;
                for(int k=0;k<Math.min(filters.size(),components.size());k++){
                    IntentFilter f=filters.get(k);
                    if(TARGET.equals(components.get(k))&&f.match(action,APK,scheme,intent.getData(),
                            intent.getCategories(),"Plume")>=0){
                        saved=true;state.saved++;break;
                    }
                }
                if(ours(r)){
                    state.resolved++;
                    if(saved)state.locked++;
                    state.handlers[index]=saved?"轻羽 · 已锁定":"轻羽";
                }else if(r==null||r.activityInfo==null)state.handlers[index]="未找到";
                else if("android".equals(r.activityInfo.packageName))state.handlers[index]="系统选择器";
                else state.handlers[index]=r.loadLabel(pm).toString();
            }catch(RuntimeException e){state.handlers[index]="检测失败";state.failed++;}
            index++;
        }
        return state;
    }
    static class Candidates {
        final Set<ComponentName> all=new LinkedHashSet<>();
        int match;
    }
    static final ComponentName TARGET=new ComponentName(PKG,PKG+".Sheet");
    static Candidates candidates(Object pm,Class<?> api,int user,Intent intent)throws Exception{
        Method query;
        Object flags;
        try{
            query=api.getMethod("queryIntentActivities",Intent.class,String.class,long.class,int.class);
            flags=Long.valueOf(PackageManager.MATCH_DEFAULT_ONLY);
        }catch(NoSuchMethodException older){
            query=api.getMethod("queryIntentActivities",Intent.class,String.class,int.class,int.class);
            flags=Integer.valueOf(PackageManager.MATCH_DEFAULT_ONLY);
        }
        Object slice=query.invoke(pm,intent,intent.getType(),flags,user);
        if(slice==null)throw new IllegalStateException("系统未返回安装器列表");
        List<?> list=(List<?>)slice.getClass().getMethod("getList").invoke(slice);
        Candidates found=new Candidates();
        for(Object item:list){
            if(!(item instanceof ResolveInfo))continue;
            ResolveInfo r=(ResolveInfo)item;
            ActivityInfo a=r.activityInfo;
            if(a==null||a.packageName==null||a.name==null)continue;
            found.all.add(new ComponentName(a.packageName,a.name));
            found.match=Math.max(found.match,r.match);
        }
        if(!found.all.contains(TARGET))throw new IllegalStateException("系统未将轻羽列为候选安装器");
        return found;
    }
    static void set(Object pm,Class<?> api,int user,String action,String scheme,Candidates found)throws Exception{
        IntentFilter filter=new IntentFilter(action);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        filter.addDataType(APK);
        if(scheme!=null)filter.addDataScheme(scheme);
        ComponentName[] candidates=found.all.toArray(new ComponentName[0]);
        // Android rejects typed filters in replacePreferredActivity. Only replace
        // the matching preferred filter, never all defaults of a competing app.
        try{
            Method add=api.getMethod("addPreferredActivity",IntentFilter.class,int.class,ComponentName[].class,ComponentName.class,int.class,boolean.class);
            add.invoke(pm,filter,found.match,candidates,TARGET,user,true);
        }catch(NoSuchMethodException older){
            Method add=api.getMethod("addPreferredActivity",IntentFilter.class,int.class,ComponentName[].class,ComponentName.class,int.class);
            add.invoke(pm,filter,found.match,candidates,TARGET,user);
        }
    }
}
