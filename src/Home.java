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
    android.animation.ObjectAnimator logoMotion;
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
        if(environment!=null)environment.setText("  当前最高可用权限   ·   "+highestRoute());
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
    static final java.util.concurrent.ExecutorService defaultWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    Defaults.Status status;
    TextView defaultLabel,defaultHint;
    TextView[] handlers=new TextView[Defaults.ACTIONS.length*Defaults.SCHEMES.length];
    String detail="";
    int generation;
    String highestRoute(){
        if(testing)return "正在检测";
        String route=Motion.highestPermission(prefs.getBoolean("root",false),Bridge.granted());
        if(route.equals("系统")&&!getPackageManager().canRequestPackageInstalls())return "系统（需开启安装权限）";
        return route;
    }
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
        if(logoMotion!=null){logoMotion.cancel();logoMotion=null;}
        Shizuku.removeRequestPermissionResultListener(result);
        Shizuku.removeBinderReceivedListener(connected);
        Shizuku.removeBinderDeadListener(lost);super.onDestroy();
    }
    protected void onResume(){super.onResume();root="正在检测";draw();probeRoot();refreshDefaults();}
    void left(String s,int size,int color){
        TextView t=label(s,size,color,size>20);t.setGravity(Gravity.START);page.addView(t,-1,-2);
    }
    TextView section(String s){
        gap(page,23);TextView heading=label("  "+s,13,muted,false);heading.setGravity(Gravity.START);page.addView(heading,-1,-2);gap(page,8);
        group=box(false);group.setBackground(round(paper,18));page.addView(group,-1,-2);return heading;
    }
    void rowPopup(String name,String value,java.util.function.Consumer<View> click){
        if(group.getChildCount()>0)line(group);
        LinearLayout item=box(true);item.setPadding(dp(16),dp(16),dp(16),dp(16));
        TextView title=label(name,16,ink,false);title.setGravity(Gravity.START);
        item.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        item.addView(label(value,14,blue,false));
        action(item,()->click.accept(item));group.addView(item,-1,-2);
    }
    void row(String name,String value,Runnable r){
        if(group.getChildCount()>0)line(group);
        LinearLayout item=box(true);item.setPadding(dp(16),dp(16),dp(16),dp(16));
        TextView n=label(name,16,ink,false);n.setGravity(Gravity.START);
        item.addView(n,new LinearLayout.LayoutParams(0,-2,1));
        TextView detailLabel=label(value,14,blue,false);
        if("Root".equals(name))rootLabel=detailLabel;
        if("安装方式".equals(name))methodLabel=detailLabel;
        if("默认安装器".equals(name))defaultLabel=detailLabel;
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
        row("星云",dark?"夜间 · 跟随系统":"日间 · 跟随系统",null);
        slider("磨砂半径","blur",18,0,24," dp");
        slider("透明度","glass",27,0,36,"%");
        slider("圆角","corners",30,0,40," dp");
        String[] speeds={"快速","标准","舒缓"};
        int speed=prefs.getInt("speed",1);
        rowPopup("动画速度",speeds[speed]+"  ›",anchor->ChoicePopup.show(this,anchor,speeds,speed,i->{
            prefs.edit().putInt("speed",i).apply();draw();preview.play();
        }));
        switchRow("跟随应用图标取色","accent",true);
    }
    void draw(){
        if(isDestroyed()||page==null)return;
        rootLabel=environment=methodLabel=null;
        defaultLabel=defaultHint=null;
        java.util.Arrays.fill(handlers,null);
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
        LinearLayout hero=box(false);hero.setBackground(Visuals.glass(this,24,prefs.getInt("glass",27),prefs.getInt("blur",18)>0));gap(hero,23);
        ImageView icon=new ImageView(this);icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        action(icon,()->{
            if(logoMotion!=null&&logoMotion.isRunning())return;
            logoMotion=android.animation.ObjectAnimator.ofPropertyValuesHolder(icon,
                android.animation.PropertyValuesHolder.ofFloat(View.ROTATION,0,-14,8,0),
                android.animation.PropertyValuesHolder.ofFloat(View.TRANSLATION_Y,0,-dp(9),0));
            logoMotion.setDuration(Motion.duration(620,prefs.getInt("speed",1)));
            logoMotion.setInterpolator(new android.view.animation.PathInterpolator(.3f,.1f,.2f,1f));
            logoMotion.start();
        });icon.setContentDescription("轻羽");
        hero.addView(icon,dp(62),dp(62));gap(hero,14);
        hero.addView(label("选择一个或多个安装包",19,ink,true));gap(hero,6);
        hero.addView(label("APK · APK.1 · APKS · XAPK · APKM",14,muted,false));gap(hero,20);
        TextView pick=label("选择安装包",17,0xffffffff,true);pick.setBackground(round(primary(),24));
        action(pick,()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION),7);}catch(Exception e){toast("请通过文件管理器打开 APK");}});
        hero.addView(pick,dp(210),dp(48));gap(hero,22);page.addView(hero,-1,-2);
        gap(page,14);LinearLayout tools=box(true);tools.setBackground(Visuals.glass(this,18,prefs.getInt("glass",27),prefs.getInt("blur",18)>0));
        for(String s:new String[]{"安装包管理","应用提取","安装记录"}){
            TextView tool=label(s,14,blue,true);
            action(tool,()->{if(s.equals("安装记录"))navigate(false,true);
                else launch(new Intent(this,Library.class).putExtra("extract",s.equals("应用提取")));});
            tools.addView(tool,new LinearLayout.LayoutParams(0,-1,1));
        }
        page.addView(tools,-1,dp(62));
        environment=section("当前最高可用权限   ·   "+highestRoute());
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
        row("安装方式",("自动".equals(mode())?"自动 · ":"")+selectedRoute()+"  ›",()->chooseMode(methodLabel,()->{
            if(methodLabel!=null)methodLabel.setText(("自动".equals(mode())?"自动 · ":"")+selectedRoute()+"  ›");
            updateRoot();
        }));
        row("默认安装器",defaultState()+"  ›",()->{guide=!guide;draw();});
        defaultRow=group.getChildAt(group.getChildCount()-1);
        if(guide){
            for(int i=0;i<handlers.length;i++){
                String title=Defaults.LABELS[i/Defaults.SCHEMES.length]+(i%Defaults.SCHEMES.length==0?"":" · 旧式");
                row(title,status==null?"检测中…":status.handlers[i],null);
                LinearLayout item=(LinearLayout)group.getChildAt(group.getChildCount()-1);
                handlers[i]=(TextView)item.getChildAt(1);
                handlers[i].setMaxWidth(dp(145));
                handlers[i].setMaxLines(2);
                handlers[i].setEllipsize(android.text.TextUtils.TruncateAt.END);
            }
            row("使用 Shizuku 锁定",Bridge.granted()?"锁定  ›":"需授权  ›",()->{
                if(!Bridge.granted()){toast("请先在安装权限中连接并授权 Shizuku");return;}
                changeDefault(false,false);
            });
            row("使用 Root 锁定","锁定  ›",()->changeDefault(true,false));
            row("重新检测","刷新  ›",this::refreshDefaults);
            row("解除轻羽的默认设置","解除  ›",()->changeDefault(false,true));
            defaultHint=label("",13,muted,false);
            defaultHint.setGravity(Gravity.START);
            defaultHint.setPadding(dp(16),dp(8),dp(16),dp(16));
            group.addView(defaultHint,-1,-2);
            showDefaults();
            row("仅锁定标准 APK。旧式链接需重新选取文件。文件管理器若指定了其他安装器，可分享给轻羽或从首页选包。","",null);
        }
        int delay=prefs.getInt("delay",0);
        int[] seconds={0,1,2,3,5};
        rowPopup("安装成功后自动关闭",delay==0?"关闭  ›":delay+" 秒  ›",anchor->
            ChoicePopup.show(this,anchor,new String[]{"关闭","1 秒","2 秒","3 秒","5 秒"},delay==0?0:delay==1?1:delay==2?2:delay==3?3:4,i->{
                prefs.edit().putInt("delay",seconds[i]).apply();draw();
            }));
        row("安装记录","查看  ›",()->navigate(true,true));
        section("视觉与交互");
        switchRow("极简模式","minimal",false);
        switchRow("下滑关闭","swipe",true);
        switchRow("触觉反馈","haptic",true);
        gap(page,16);
        left("磨砂效果需系统支持。极简模式保留安装风险提示，隐藏详情和原文件删除选项。",13,muted);
        gap(page,12);left("自动模式优先使用曾授权的 Root，其次为已授权的 Shizuku，最后使用系统安装。手动选择后不会自动切换。",13,muted);
    }
    String defaultState(){
        return binding?"处理中…":status==null?"检测中…":status.title();
    }
    void showDefaults(){
        if(defaultLabel!=null)defaultLabel.setText(defaultState()+"  ›");
        if(defaultHint==null)return;
        if(status!=null)for(int i=0;i<handlers.length;i++)handlers[i].setText(status.handlers[i]);
        String note=detail;
        if(!binding&&status!=null&&status.resolved>status.locked){
            note+=(note.isEmpty()?"":"\n")+"部分入口当前由轻羽打开，但未能确认系统保存了默认规则。";
        }
        defaultHint.setText(note);
        defaultHint.setVisibility(note.isEmpty()?View.GONE:View.VISIBLE);
    }
    void refreshDefaults(){
        if(binding)return;
        int request=++generation;
        detail="正在检查系统默认设置…";showDefaults();
        defaultWorker.execute(()->{
            Defaults.Status checked=Defaults.inspect(getPackageManager());
            runOnUiThread(()->{
                if(isDestroyed()||request!=generation)return;
                status=checked;detail="";showDefaults();
            });
        });
    }
    void changeDefault(boolean useRoot,boolean clear){
        if(binding)return;
        generation++;binding=true;
        detail=clear?"正在解除并检查默认设置…":"正在锁定并检查系统默认设置…";showDefaults();
        defaultWorker.execute(()->{
            String result="";
            try{
                if(clear)getPackageManager().clearPackagePreferredActivities(getPackageName());
                else result=Defaults.apply(this,useRoot);
            }catch(Exception|LinkageError e){result=Defaults.failure(e);}
            Defaults.Status checked=Defaults.inspect(getPackageManager());
            if(result.isEmpty()&&(clear?checked.saved>0:checked.locked<handlers.length)){
                SystemClock.sleep(350);
                checked=Defaults.inspect(getPackageManager());
            }
            final Defaults.Status verified=checked;
            final String response=result;
            runOnUiThread(()->{
                if(isDestroyed())return;
                binding=false;status=verified;
                if(!response.isEmpty())detail=response;
                else if(status.failed>0)detail="系统返回的结果不完整，请重新检测。";
                else if(clear)detail=status.saved>0?"系统仍保留轻羽的默认规则，请稍后重新检测。":
                    status.preferencesKnown?"已清除轻羽的默认设置。":"已请求解除，系统未返回默认规则。";
                else if(status.locked==handlers.length)detail="所有 APK 入口均已验证。";
                else detail="已确认 "+status.locked+" / "+handlers.length+" 项锁定。若仍出现选择框，请选择轻羽并点「始终」。";
                showDefaults();
            });
        });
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
