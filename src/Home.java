package app.plume.install;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import rikka.shizuku.Shizuku;

public class Home extends UI {
    LinearLayout page,group;
    boolean history,guide,binding;
    String detail="";
    String root;
    Shizuku.OnRequestPermissionResultListener result=(code,value)->runOnUiThread(()->{toast(value==0?"已授权 Shizuku":"未获得授权");draw();});
    Shizuku.OnBinderReceivedListener connected=()->runOnUiThread(this::draw);
    Shizuku.OnBinderDeadListener lost=()->runOnUiThread(this::draw);
    protected void onCreate(Bundle b){
        super.onCreate(b);
        root=prefs.getBoolean("root",false)?"曾授权":"申请授权";
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        if(!dark)getWindow().getDecorView().setSystemUiVisibility(8208);
        ScrollView sc=new ScrollView(this);sc.setBackgroundColor(bg);
        page=box(false);sc.addView(page,-1,-2);setContentView(sc);
        int x=Math.max(dp(20),(getResources().getDisplayMetrics().widthPixels-dp(540))/2);
        page.setPadding(x,dp(30),x,dp(38));
        sc.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;});
        Shizuku.addRequestPermissionResultListener(result);
        Shizuku.addBinderReceivedListenerSticky(connected);
        Shizuku.addBinderDeadListener(lost);
    }
    protected void onDestroy(){
        Shizuku.removeRequestPermissionResultListener(result);
        Shizuku.removeBinderReceivedListener(connected);
        Shizuku.removeBinderDeadListener(lost);super.onDestroy();
    }
    protected void onResume(){super.onResume();draw();}
    void left(String s,int size,int color){
        TextView t=label(s,size,color,size>20);t.setGravity(Gravity.START);page.addView(t,-1,-2);
    }
    void section(String s){
        gap(page,23);left("  "+s,13,muted);gap(page,8);
        group=box(false);group.setBackground(round(paper,18));page.addView(group,-1,-2);
    }
    void row(String name,String value,Runnable r){
        if(group.getChildCount()>0)line(group);
        LinearLayout item=box(true);item.setPadding(dp(16),dp(16),dp(16),dp(16));
        TextView n=label(name,16,ink,false);n.setGravity(Gravity.START);
        item.addView(n,new LinearLayout.LayoutParams(0,-2,1));
        item.addView(label(value,14,blue,false));
        if(r!=null)action(item,r);group.addView(item,-1,-2);
    }
    void draw(){
        if(isDestroyed())return;
        page.removeAllViews();
        if(history){
            TextView back=label("‹  轻羽",17,blue,false);back.setGravity(Gravity.START);action(back,()->{history=false;draw();});page.addView(back,-1,dp(44));
            left("安装记录",32,ink);section("最近 50 次");
            String h=prefs.getString("history","");
            if(h.isEmpty())row("暂无记录","",null);
            else for(String s:h.split("\n"))row(s,"",null);
            return;
        }
        left("轻羽",34,ink);gap(page,18);
        LinearLayout hero=box(false);hero.setBackground(round(paper,24));gap(hero,23);
        ImageView icon=new ImageView(this);icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        hero.addView(icon,dp(62),dp(62));gap(hero,14);
        hero.addView(label("安装应用",21,ink,true));gap(hero,6);
        hero.addView(label("从文件中选取一个 APK",14,muted,false));gap(hero,20);
        TextView pick=label("选择安装包",17,0xffffffff,true);pick.setBackground(round(0xff076feb,16));
        action(pick,()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(MIME),7);}catch(Exception e){toast("请通过文件管理器打开 APK");}});
        hero.addView(pick,dp(210),dp(48));gap(hero,22);page.addView(hero,-1,-2);
        section("安装权限");
        row("Shizuku",Bridge.granted()?"已授权":Shizuku.pingBinder()?"申请授权  ›":"未连接  ›",()->{
            try{
                if(!Shizuku.pingBinder()){
                    Intent i=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
                    if(i!=null)launch(i);else toast("请先安装并启动 Shizuku");
                }else if(!Bridge.granted())Shizuku.requestPermission(1);
                else toast("Shizuku 已就绪");
            }catch(Exception e){toast("请在 Shizuku 中管理授权");}
        });
        row("Root",root+"  ›",()->{
            if(root.equals("请求中"))return;
            root="请求中";draw();
            new Thread(()->{
                boolean ok=false;
                try{ok="0".equals(Bridge.run(new String[]{"su","-c","id -u"},null));}catch(Exception ignored){}
                prefs.edit().putBoolean("root",ok).apply();
                String state=ok?"已授权":"不可用或被拒绝";
                runOnUiThread(()->{root=state;draw();});
            }).start();
        });
        row("系统安装",getPackageManager().canRequestPackageInstalls()?"已允许":"去设置  ›",()->launch(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName()))));
        section("偏好设置");
        row("安装方式",("自动".equals(mode())?"自动 · ":"")+selectedRoute()+"  ›",()->chooseMode(this::draw));
        row("默认安装器",binding?"绑定中…":defaultState()+"  ›",()->{guide=!guide;draw();});
        if(guide){
            row("打开 APK",handler(0),null);
            row("请求安装",handler(1),null);
            row("使用 Root 绑定","绑定  ›",()->bindDefault(true));
            row("使用 Shizuku 绑定","绑定  ›",()->bindDefault(false));
            row("解除轻羽的默认绑定","解除  ›",()->{
                if(binding)return;
                try{getPackageManager().clearPackagePreferredActivities(getPackageName());detail="已请求清除，以上为系统当前结果。";}
                catch(Exception e){detail=e.toString();}
                draw();
            });
            if(!detail.isEmpty())row(detail,"",null);
            row("绑定只决定谁打开 APK。安装权限请在「安装方式」中选择。若文件管理器指定了系统安装器，可分享 APK 到轻羽，或在首页选择安装包。","",null);
        }
        row("安装记录","查看  ›",()->{history=true;draw();});
        gap(page,12);left("自动模式优先使用曾授权的 Root，其次为已授权的 Shizuku，最后使用系统安装。手动选择后不会自动切换。",13,muted);
    }
    ResolveInfo resolve(int i){
        return getPackageManager().resolveActivity(Defaults.probe(Defaults.ACTIONS[i]),PackageManager.MATCH_DEFAULT_ONLY);
    }
    String handler(int i){
        ResolveInfo r=resolve(i);
        if(Defaults.ours(r))return "轻羽";
        if(r==null||r.activityInfo==null)return "未找到";
        if("android".equals(r.activityInfo.packageName))return "系统选择器";
        return r.activityInfo.applicationInfo.loadLabel(getPackageManager()).toString();
    }
    String defaultState(){
        boolean view=Defaults.ours(resolve(0)),install=Defaults.ours(resolve(1));
        return view&&install?"已绑定":view||install?"部分绑定":"去绑定";
    }
    void bindDefault(boolean root){
        if(binding)return;
        binding=true;detail="正在设置并检查系统默认应用…";draw();
        new Thread(()->{
            String result;
            try{result=Defaults.apply(this,root);}catch(Throwable t){result=Defaults.reason(t);}
            final String response=result;
            page.postDelayed(()->{
                if(isDestroyed())return;
                binding=false;
                String status=defaultState();
                detail=status.equals("已绑定")?"两个入口均已验证为轻羽。":
                    "打开 APK → "+handler(0)+"\n请求安装 → "+handler(1)+"\n"+
                    (response.isEmpty()?"若有选择框，请选轻羽并设为始终。若仍跳转，可用「分享」或首页选包。":response);
                draw();
            },450);
        }).start();
    }
    protected void onActivityResult(int code,int result,Intent data){
        if(code==7&&result==RESULT_OK&&data!=null&&data.getData()!=null)
            launch(new Intent(this,Sheet.class).setDataAndType(data.getData(),MIME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }
    public void onBackPressed(){if(history){history=false;draw();}else super.onBackPressed();}
}
