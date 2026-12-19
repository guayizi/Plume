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
    boolean history,guide,binding,settings,testing;
    ScrollView sc;
    Preview preview;
    View defaultRow;
    void navigate(boolean open,boolean records){
        boolean forward=records||open&&!settings;
        page.animate().cancel();
        settings=open;history=records;draw();sc.scrollTo(0,0);
        if(android.animation.ValueAnimator.areAnimatorsEnabled()){
            page.setTranslationX(dp(forward?14:-10));page.setAlpha(.55f);
            page.animate().alpha(1).translationX(0)
                .setInterpolator(new android.view.animation.PathInterpolator(.18f,.72f,.25f,1))
                .setDuration(Motion.duration(190,prefs.getInt("speed",1))).start();
        }
    }
    TextView rootLabel,environment,methodLabel;
    void updateRoot(){
        if(isDestroyed())return;
        if(rootLabel!=null)rootLabel.setText(root+"  ›");
        if(environment!=null)environment.setText("  安装环境   ·   "+selectedRoute()+" 优先");
        if(methodLabel!=null)methodLabel.setText(("自动".equals(mode())?"自动 · ":"")+selectedRoute()+"  ›");
    }
    void probeRoot(){
        if(testing)return;
        testing=true;root="检测中";updateRoot();
        new Thread(()->{
            boolean ok=false;
            try{ok="0".equals(Bridge.run(new String[]{"su","-c","id -u"},null));}catch(Exception ignored){}
            prefs.edit().putBoolean("root",ok).apply();
            String state=ok?"已授权":"不可用或被拒绝";
            runOnUiThread(()->{testing=false;root=state;updateRoot();});
        }).start();
    }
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
        sc=new ScrollView(this);sc.setBackgroundColor(bg);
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
    protected void onResume(){super.onResume();draw();if(prefs.getBoolean("root",false))probeRoot();}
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
        TextView detailLabel=label(value,14,blue,false);
        if("Root".equals(name))rootLabel=detailLabel;
        if("安装方式".equals(name))methodLabel=detailLabel;
        item.addView(detailLabel);
        if(r!=null)action(item,r);group.addView(item,-1,-2);
    }
    void switchRow(String title,String key,boolean initial){
        boolean on=prefs.getBoolean(key,initial);
        row(title,on?"已开启":"已关闭",()->{prefs.edit().putBoolean(key,!on).apply();draw();});
    }
    void slider(String title,String key,int initial,int min,int max,String unit){
        int current=prefs.getInt(key,initial);
        LinearLayout line=box(true);
        TextView name=label(title,14,ink,false),value=label(current+unit,13,blue,false);
        line.addView(name,dp(82),-2);
        SeekBar seek=new SeekBar(this);seek.setMax(max-min);seek.setProgress(current-min);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(blue));seek.setThumbTintList(android.content.res.ColorStateList.valueOf(blue));
        seek.setContentDescription(title);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar v){}
            public void onStopTrackingTouch(SeekBar v){}
            public void onProgressChanged(SeekBar v,int p,boolean user){
                value.setText((min+p)+unit);prefs.edit().putInt(key,min+p).apply();preview.refresh();
            }
        });
        line.addView(seek,new LinearLayout.LayoutParams(0,-1,1));line.addView(value,dp(58),-2);
        group.addView(line,-1,dp(46));
    }
    void appearance(){
        preview=new Preview(this);page.addView(preview,-1,dp(204));gap(page,12);
        group=box(false);group.setBackground(round(paper,20));page.addView(group,-1,-2);
        row("外观预设",themes[theme]+"  ›",()->new android.app.AlertDialog.Builder(this,dark?4:5)
            .setTitle("外观预设").setSingleChoiceItems(themes,theme,(d,i)->{
                prefs.edit().putInt("theme",i).putInt("blur",new int[]{15,23,18,0,13,0}[i])
                    .putInt("glass",new int[]{12,32,22,0,22,0}[i]).putInt("corners",new int[]{26,31,26,23,27,18}[i])
                    .putBoolean("accent",i==4).putInt("speed",i==5?0:1).apply();
                d.dismiss();palette();sc.setBackgroundColor(bg);draw();
            }).show());
        slider("磨砂半径","blur",13,0,24," dp");
        slider("透明度","glass",22,0,36,"%");
        slider("圆角","corners",27,0,40," dp");
        String[] speeds={"快速","标准","舒缓"};
        int speed=prefs.getInt("speed",1);
        row("动画速度",speeds[speed]+"  ›",()->new android.app.AlertDialog.Builder(this,dark?4:5)
            .setTitle("动画速度").setSingleChoiceItems(speeds,speed,(d,i)->{
                prefs.edit().putInt("speed",i).apply();d.dismiss();draw();preview.play();
            }).show());
        if(theme==4)switchRow("跟随应用图标取色","accent",true);
    }
    void draw(){
        if(isDestroyed()||page==null)return;
        rootLabel=environment=methodLabel=null;
        page.removeAllViews();
        if(history){
            TextView back=label("‹  轻羽",17,blue,false);back.setGravity(Gravity.START);action(back,()->navigate(settings,false));page.addView(back,-1,dp(44));
            left("安装记录",32,ink);section("最近 50 次");
            String h=prefs.getString("history","");
            if(h.isEmpty())row("暂无记录","",null);
            else for(String s:h.split("\n"))row(s,"",null);
            return;
        }
        if(settings){
            TextView back=label("‹   轻羽",17,blue,false);back.setGravity(Gravity.START);action(back,()->navigate(false,false));page.addView(back,-1,dp(44));
            appearance();
        }else{
        LinearLayout head=box(true);
        TextView title=label("轻羽",34,ink,true);title.setGravity(Gravity.START);
        head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView options=label("设置  ›",16,blue,false);action(options,()->navigate(true,false));
        head.addView(options,dp(72),dp(48));page.addView(head,-1,-2);gap(page,18);
        LinearLayout hero=box(false);hero.setBackground(round(paper,24));gap(hero,23);
        ImageView icon=new ImageView(this);icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        action(icon,()->{
            android.animation.ObjectAnimator.ofPropertyValuesHolder(icon,
                android.animation.PropertyValuesHolder.ofFloat(View.ROTATION,0,-14,8,0),
                android.animation.PropertyValuesHolder.ofFloat(View.TRANSLATION_Y,0,-dp(9),0)).setDuration(620).start();
        });icon.setContentDescription("轻羽");
        hero.addView(icon,dp(62),dp(62));gap(hero,14);
        hero.addView(label("选择一个或多个安装包",19,ink,true));gap(hero,6);
        hero.addView(label("APK · APKS · XAPK · APKM",14,muted,false));gap(hero,20);
        TextView pick=label("选择安装包",17,0xffffffff,true);pick.setBackground(round(primary(),24));
        action(pick,()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION),7);}catch(Exception e){toast("请通过文件管理器打开 APK");}});
        hero.addView(pick,dp(210),dp(48));gap(hero,22);page.addView(hero,-1,-2);
        gap(page,14);LinearLayout tools=box(true);tools.setBackground(round(paper,18));
        for(String s:new String[]{"安装包管理","应用提取","安装记录"}){
            TextView tool=label(s,14,blue,true);
            action(tool,()->{if(s.equals("安装记录"))navigate(false,true);
                else launch(new Intent(this,Library.class).putExtra("extract",s.equals("应用提取")));});
            tools.addView(tool,new LinearLayout.LayoutParams(0,-1,1));
        }
        page.addView(tools,-1,dp(62));section("安装环境   ·   "+selectedRoute()+" 优先");
        environment=(TextView)page.getChildAt(page.getChildCount()-3);
        row("Root",root+"  ›",this::probeRoot);
        row("Shizuku",Bridge.granted()?"已授权":Shizuku.pingBinder()?"待授权":"未连接",()->navigate(true,false));
        row("系统安装",getPackageManager().canRequestPackageInstalls()?"已允许":"待授权",()->navigate(true,false));
        row("默认安装器",defaultState()+"  ›",()->{guide=true;navigate(true,false);
            sc.post(()->{if(defaultRow!=null)sc.smoothScrollTo(0,defaultRow.getTop()+((View)defaultRow.getParent()).getTop());});});
        String historyText=prefs.getString("history","");
        if(!historyText.isEmpty()){
            String[] items=historyText.split("\n");
            section("最近安装   ·   "+items.length+" 条记录");
            Visuals.roll((TextView)page.getChildAt(page.getChildCount()-3),"0",""+items.length,prefs.getInt("speed",1));
            for(int i=0;i<Math.min(items.length,3);i++)row(items[i],"›",()->navigate(false,true));
        }
        return;
        }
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
        row("Root",root+"  ›",this::probeRoot);
        row("系统安装",getPackageManager().canRequestPackageInstalls()?"已允许":"去设置  ›",()->launch(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName()))));
        section("偏好设置");
        row("安装方式",("自动".equals(mode())?"自动 · ":"")+selectedRoute()+"  ›",()->chooseMode(this::draw));
        row("默认安装器",binding?"绑定中…":defaultState()+"  ›",()->{guide=!guide;draw();});
        defaultRow=group.getChildAt(group.getChildCount()-1);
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
        int delay=prefs.getInt("delay",0);
        row("安装成功后自动关闭",delay==0?"关闭  ›":delay+" 秒  ›",()->{
            int[] seconds={0,1,2,3,5};
            new android.app.AlertDialog.Builder(this,dark?4:5).setTitle("安装成功后自动关闭")
                .setItems(new String[]{"关闭","1 秒","2 秒","3 秒","5 秒"},(d,i)->{
                    prefs.edit().putInt("delay",seconds[i]).apply();draw();
                }).show();
        });
        row("安装记录","查看  ›",()->navigate(true,true));
        section("视觉与交互");
        switchRow("极简模式","minimal",false);
        switchRow("下滑关闭","swipe",true);
        switchRow("触觉反馈","haptic",true);
        gap(page,16);
        left("磨砂效果需系统支持。极简模式保留安装风险提示，隐藏详情和原文件删除选项。",13,muted);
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
        if(code!=7||result!=RESULT_OK||data==null)return;
        java.util.Set<Uri> items=new java.util.LinkedHashSet<>();
        ClipData clip=data.getClipData();
        if(clip!=null)for(int i=0;i<clip.getItemCount();i++)items.add(clip.getItemAt(i).getUri());
        if(data.getData()!=null)items.add(data.getData());
        install(items);
    }
    public void onBackPressed(){if(history)navigate(settings,false);else if(settings)navigate(false,false);else super.onBackPressed();}
}
