package app.plume.install;

import android.content.*;
import android.content.pm.*;
import java.util.*;
import static app.plume.install.Verify.check;

public class VerifyDefaults {
    static ResolveInfo entry(String pkg,String cls,int match){
        ResolveInfo r=new ResolveInfo();
        r.activityInfo=new ActivityInfo();r.activityInfo.packageName=pkg;
        r.activityInfo.name=cls;r.match=match;return r;
    }
    static final ResolveInfo plume=entry("app.plume.install","app.plume.install.Sheet",0x608000);
    static final ResolveInfo other=entry("installer","installer.Main",0x608010);
    static class Slice {
        List<ResolveInfo> items=new ArrayList<>();
        public List<ResolveInfo> getList(){return items;}
    }
    static abstract class Fake extends PackageManager {
        List<IntentFilter> rules=new ArrayList<>();
        boolean different,missing,denied,unreadable,unavailable,override;
        int queries;
        Slice query(Intent intent,String mime,long flags,int user){
            queries++;
            check(user==10&&flags==MATCH_DEFAULT_ONLY);
            check(intent.getCategories().contains(Intent.CATEGORY_DEFAULT));
            check("application/vnd.android.package-archive".equals(mime)&&mime.equals(intent.getType()));
            Slice s=new Slice();
            boolean file="file".equals(intent.getData().getScheme());
            if(!(missing&&file))Collections.addAll(s.items,plume,plume);
            if(!(different&&file))s.items.add(other);
            s.items.add(null);s.items.add(new ResolveInfo());
            return s;
        }
        void save(IntentFilter rule,int match,ComponentName[] names,ComponentName target,int user){
            check(user==10&&target.equals(Defaults.TARGET));
            check(Defaults.APK.equals(rule.type)&&Intent.CATEGORY_DEFAULT.equals(rule.category));
            check(Intent.ACTION_VIEW.equals(rule.action)||Intent.ACTION_INSTALL_PACKAGE.equals(rule.action));
            boolean single=different&&"file".equals(rule.scheme);
            check(names.length==(single?1:2)&&match==(single?plume.match:other.match));
            if(denied&&Intent.ACTION_VIEW.equals(rule.action))throw new SecurityException();
            rules.removeIf(old->old.action.equals(rule.action)&&Objects.equals(old.scheme,rule.scheme));
            rules.add(rule);
        }
        public ResolveInfo resolveActivity(Intent i,int flags){
            if(unavailable)throw new SecurityException();
            return override&&Intent.ACTION_VIEW.equals(i.action)?other:plume;
        }
        public int getPreferredActivities(List<IntentFilter> filters,List<ComponentName> names,String pkg){
            if(unreadable)throw new SecurityException();
            check(pkg.equals(Defaults.PKG));
            for(IntentFilter f:rules){filters.add(f);names.add(Defaults.TARGET);}
            return 0;
        }
        String bind(){return Defaults.configure(this,getClass(),10);}
    }
    static class Legacy extends Fake {
        public Slice queryIntentActivities(Intent i,String t,int flags,int user){return query(i,t,flags,user);}
        public void addPreferredActivity(IntentFilter f,int m,ComponentName[] a,ComponentName c,int user){
            save(f,m,a,c,user);
        }
    }
    static class Modern extends Fake {
        public Slice queryIntentActivities(Intent i,String t,long flags,int user){return query(i,t,flags,user);}
        public void addPreferredActivity(IntentFilter f,int m,ComponentName[] a,ComponentName c,int user,boolean replace){
            check(replace);save(f,m,a,c,user);
        }
    }
    public static void main(String[] args){
        Fake legacy=new Legacy();
        check(legacy.bind().isEmpty()&&legacy.queries==4&&legacy.rules.size()==2);
        check(legacy.rules.get(0).scheme==null&&Defaults.inspect(legacy).locked==4);
        Fake pm=new Modern();
        check(Defaults.inspect(pm).title().equals("当前为轻羽"));
        pm.different=true;
        check(pm.bind().isEmpty()&&pm.queries==4&&pm.rules.size()==4);
        check(pm.bind().isEmpty()&&pm.rules.size()==4);
        check(Defaults.inspect(pm).title().equals("已锁定"));
        pm.override=true;
        check(Defaults.inspect(pm).saved==4&&Defaults.inspect(pm).locked==2);
        check(Defaults.inspect(pm).title().equals("部分锁定")&&Defaults.inspect(pm).resolved==2);
        pm.unreadable=true;
        check(Defaults.inspect(pm).locked==0);
        check(!Defaults.inspect(pm).preferencesKnown);
        pm.unavailable=true;
        check(Defaults.inspect(pm).title().equals("检测不全"));
        Fake partial=new Modern();partial.missing=true;
        check(partial.bind().contains("file")&&partial.rules.size()==2);
        check(Defaults.inspect(partial).locked==2&&Defaults.inspect(partial).title().equals("部分锁定"));
        Fake denied=new Modern();denied.denied=true;
        check(denied.bind().contains("系统拒绝")&&denied.rules.size()==1);
        check(Defaults.inspect(denied).locked==2);
        denied.rules.clear();
        check(Defaults.inspect(denied).saved==0&&Defaults.inspect(denied).locked==0);
        System.out.println("PASS: "+Verify.checks+" default installer checks");
    }
}
