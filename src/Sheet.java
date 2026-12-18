package app.plume.install;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import android.animation.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import java.util.function.Consumer;
import android.view.animation.*;
import java.io.*;
import java.util.Arrays;

public class Sheet extends UI {
    LinearLayout card;
    ScrollView sc;
    int headerCount;
    FrameLayout inline;
    TextView more,change,prompt;
    ValueAnimator fold;
    int opened;
    StatusRing ring;
    TextView status;
    File apk;
    boolean busy;
    boolean closing;
    boolean entering;
    Boolean blurState;
    Runnable afterEntry;
    int topClip;
    ValueAnimator exitMotion;
    PackageInfo info,old;
    String name,route;
    android.graphics.drawable.Drawable icon;

    protected void onCreate(Bundle b){
        super.onCreate(b);
        overridePendingTransition(0,0);
        FrameLayout root=new FrameLayout(this);
        root.setClipToPadding(false);
        root.setPadding(dp(16),dp(16),dp(16),dp(14));
        root.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(dp(16)+insets.getSystemWindowInsetLeft(),
                dp(16)+insets.getSystemWindowInsetTop(),
                dp(16)+insets.getSystemWindowInsetRight(),
                dp(14)+insets.getSystemWindowInsetBottom());
            return insets;
        });
        sc=new ScrollView(this);
        sc.setClipToOutline(true);
        sc.setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View view,Outline outline){
                outline.setRoundRect(0,topClip,view.getWidth(),view.getHeight(),dp(27));
            }
        });
        card=box(false);sc.addView(card,-1,-2);
        int width=Math.min(dp(330),getResources().getDisplayMetrics().widthPixels-dp(32));
        root.addView(sc,new FrameLayout.LayoutParams(width,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
        setContentView(root);
        if(Build.VERSION.SDK_INT>=31)observeBlur();
        else stylePanel(false);
        if(b==null&&ValueAnimator.areAnimatorsEnabled()){
            entering=true;
            sc.setAlpha(0f);
            sc.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                public boolean onPreDraw(){
                    sc.getViewTreeObserver().removeOnPreDrawListener(this);
                    sc.setTranslationY(root.getHeight()-sc.getTop());
                    sc.animate().translationY(0f).alpha(1f)
                        .setInterpolator(new PathInterpolator(.2f,.55f,.25f,1f))
                        .setDuration(200).withEndAction(()->{
                            entering=false;
                            if(afterEntry!=null){
                                Runnable next=afterEntry;afterEntry=null;
                                sc.postOnAnimation(next);
                            }
                        }).start();
                    return true;
                }
            });
        }
        card.setMinimumHeight(dp(318));
        loading("正在读取安装包");
        new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            try{parse();whenReady(this::confirm);}
            catch(Exception e){whenReady(()->error("无法读取安装包",e));}
            finally{if(isDestroyed()&&apk!=null)apk.delete();}
        }).start();
    }
    void whenReady(Runnable render){
        runOnUiThread(()->{
            Runnable display=()->{
                if(isDestroyed()||isFinishing()||closing)return;
                render.run();
                reveal(card);
            };
            if(entering)afterEntry=display;
            else display.run();
        });
    }
    void stylePanel(boolean glass){
        if(!glass){
            sc.setBackground(round((paper&0xffffff)|0xf5000000,27));
            return;
        }
        int[] tint=dark?new int[]{0xb9292a30,0xc41b1c21}:new int[]{0xceffffff,0xc3f7f9ff};
        GradientDrawable panel=new GradientDrawable(GradientDrawable.Orientation.TL_BR,tint);
        panel.setCornerRadius(dp(27));
        panel.setStroke(Math.max(1,dp(1)/2),dark?0x36ffffff:0xb0ffffff);
        sc.setBackground(panel);
    }
    @android.annotation.TargetApi(31)
    void observeBlur(){
        WindowManager manager=getWindowManager();
        Consumer<Boolean> update=enabled->{
            if(closing||isDestroyed()||isFinishing())return;
            if(enabled.equals(blurState))return;
            blurState=enabled;
            Window window=getWindow();
            WindowManager.LayoutParams params=window.getAttributes();
            params.flags|=WindowManager.LayoutParams.FLAG_DIM_BEHIND;
            if(enabled)params.flags|=WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            else params.flags&=~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            params.setBlurBehindRadius(enabled?Math.min(dp(13),54):0);
            params.dimAmount=enabled?(dark?.15f:.09f):.28f;
            window.setAttributes(params);
            stylePanel(enabled);
        };
        update.accept(manager.isCrossWindowBlurEnabled());
        sc.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){manager.addCrossWindowBlurEnabledListener(update);}
            public void onViewDetachedFromWindow(View v){manager.removeCrossWindowBlurEnabledListener(update);}
        });
    }
    public void finish(){super.finish();overridePendingTransition(0,0);}
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        return closing||super.dispatchTouchEvent(event);
    }
    void dismissPanel(){
        if(closing||busy||isFinishing()||isDestroyed())return;
        closing=true;
        stopFold();
        sc.animate().cancel();
        if(!ValueAnimator.areAnimatorsEnabled()||!sc.isAttachedToWindow()){
            finish();return;
        }
        float startY=sc.getTranslationY(),opacity=sc.getAlpha();
        float endY=((View)sc.getParent()).getHeight()-sc.getTop();
        Window window=getWindow();
        WindowManager.LayoutParams attrs=window.getAttributes();
        float dim=attrs.dimAmount;
        int radius=Build.VERSION.SDK_INT>=31?attrs.getBlurBehindRadius():0;
        exitMotion=ValueAnimator.ofFloat(1f,0f);
        exitMotion.setDuration(170);
        exitMotion.setInterpolator(new PathInterpolator(.32f,0f,.68f,1f));
        exitMotion.addUpdateListener(anim->{
            float remaining=(float)anim.getAnimatedValue();
            sc.setTranslationY(startY+(endY-startY)*(1f-remaining));
            sc.setAlpha(opacity*remaining);
            attrs.dimAmount=dim*remaining;
            if(Build.VERSION.SDK_INT>=31&&radius>0)
                attrs.setBlurBehindRadius(Math.round(radius*remaining));
            window.setAttributes(attrs);
        });
        exitMotion.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator a){
                if(!isDestroyed()&&!isFinishing())finish();
            }
        });
        exitMotion.start();
    }
    void parse()throws Exception{
        Uri uri=getIntent().getData();
        if(Intent.ACTION_SEND.equals(getIntent().getAction()))uri=getIntent().getParcelableExtra(Intent.EXTRA_STREAM);
        if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("请从文件管理器选择 APK");
        apk=File.createTempFile("plume-", ".apk",getCacheDir());
        try(InputStream src=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(apk)){
            byte[] buf=new byte[131072];long count=0;
            for(int n;(n=src.read(buf))!=-1;){
                if(isFinishing()||isDestroyed())throw new IOException("已取消");
                count+=n;
                if(count>2147483648L||getCacheDir().getUsableSpace()<33554432L)throw new IOException("文件超过 2 GB 或存储空间不足");
                out.write(buf,0,n);
            }
        }
        PackageManager pm=getPackageManager();
        info=pm.getPackageArchiveInfo(apk.getPath(),PackageManager.GET_SIGNATURES|PackageManager.GET_PERMISSIONS);
        if(info==null||info.signatures==null)throw new IOException("APK 损坏、签名无效或缺少基础包");
        info.applicationInfo.sourceDir=info.applicationInfo.publicSourceDir=apk.getPath();
        name=info.applicationInfo.loadLabel(pm).toString().replaceAll("[\\p{C}]","").trim();
        icon=info.applicationInfo.loadIcon(pm);
        try{old=pm.getPackageInfo(info.packageName,PackageManager.GET_SIGNATURES);}catch(PackageManager.NameNotFoundException ignored){}
    }
    long version(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    void message(String s,int size,int color,boolean bold){
        TextView t=label(s,size,color,bold);t.setPadding(dp(18),dp(4),dp(18),dp(4));card.addView(t,-1,-2);
    }
    void loading(String s){
        card.removeAllViews();gap(card,30);ring=new StatusRing();card.addView(ring,dp(34),dp(34));
        gap(card,12);message(s,16,ink,true);gap(card,28);
    }
    void reveal(View v){
        if(!ValueAnimator.areAnimatorsEnabled())return;
        v.setAlpha(0);v.setTranslationY(dp(5));
        v.animate().alpha(1).translationY(0).setDuration(155)
            .setInterpolator(new DecelerateInterpolator()).start();
    }
    final class StatusRing extends View{
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final ObjectAnimator spin;
        final Path tick=new Path();
        StatusRing(){
            super(Sheet.this);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(2.4f);
            spin=ObjectAnimator.ofFloat(this,"rotation",0,360);
            spin.setInterpolator(new LinearInterpolator());
            spin.setDuration(1050);
            spin.setRepeatCount(ValueAnimator.INFINITE);
        }
        boolean done;
        protected void onDraw(Canvas c){
            float scale=getWidth()/36f;
            c.scale(scale,scale);
            if(done){
                paint.setColor(dark?0xff54d99c:0xff139961);
                c.drawCircle(18,18,15,paint);
                tick.rewind();tick.moveTo(11,18);tick.lineTo(16,23);tick.lineTo(25,13);
                c.drawPath(tick,paint);
            }else{
                paint.setColor(rule);c.drawCircle(18,18,15,paint);
                paint.setColor(blue);c.drawArc(3,3,33,33,-90,105,false,paint);
            }
        }
        public void onVisibilityAggregated(boolean visible){
            super.onVisibilityAggregated(visible);
            if(spin==null)return;
            if(!visible)spin.cancel();
            else if(!done&&!spin.isStarted()&&ValueAnimator.areAnimatorsEnabled())spin.start();
        }
        protected void onDetachedFromWindow(){spin.cancel();super.onDetachedFromWindow();}
        void complete(){
            spin.cancel();setRotation(0);done=true;invalidate();
            if(ValueAnimator.areAnimatorsEnabled()){
                setScaleX(.8f);setScaleY(.8f);
                animate().scaleX(1).scaleY(1).setDuration(180).setInterpolator(new DecelerateInterpolator()).start();
            }
        }
    }
    void showProgress(){
        int height=sc.getHeight();
        int top=card.getChildAt(headerCount).getTop();
        sc.scrollTo(0,0);
        card.removeViews(headerCount,card.getChildCount()-headerCount);
        LinearLayout panel=box(false);
        panel.setMinimumHeight(Math.max(dp(112),height-top-dp(66)-1));
        ring=new StatusRing();panel.addView(ring,dp(36),dp(36));
        gap(panel,12);
        status=label("正在使用 "+route+" 安装",16,ink,true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        panel.addView(status,-1,-2);
        card.addView(panel,-1,-2);
        gap(card,66);reveal(panel);
    }
    void buttons(String left,String right,Runnable next){
        gap(card,12);line(card);
        LinearLayout bar=box(true);
        TextView cancel=label(left,17,blue,false);action(cancel,this::dismissPanel);
        bar.addView(cancel,new LinearLayout.LayoutParams(0,-1,1));
        if(next!=null){
            View sep=new View(this);sep.setBackgroundColor(rule);bar.addView(sep,1,-1);
            TextView ok=label(right,17,blue,true);action(ok,next);
            bar.addView(ok,new LinearLayout.LayoutParams(0,-1,1));
        }
        card.addView(bar,-1,dp(54));
    }
    void stopFold(){
        if(fold!=null)fold.end();
    }
    void clipFold(int offset){
        topClip=offset;
        sc.invalidateOutline();
        for(int i=0;i<card.getChildCount()&&card.getChildAt(i)!=inline;i++)
            card.getChildAt(i).setTranslationY(offset);
        inline.setClipBounds(offset==0?null:new Rect(0,offset,card.getWidth(),Math.max(offset,inline.getLayoutParams().height)));
    }
    void showInline(int kind,View content){
        if(busy||closing)return;
        stopFold();
        int start=inline.getHeight();
        opened=kind;
        more.setText(kind==1?"收起详情  ⌃":"查看详情  ﹀");
        if(change!=null)change.setText(kind==2?"收起安装方式  ⌃":"切换安装方式  ﹀");
        int end=0;
        if(content!=null){
            inline.removeAllViews();
            int width=card.getWidth();
            content.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            end=content.getMeasuredHeight();
            inline.addView(content,new FrameLayout.LayoutParams(-1,end,Gravity.BOTTOM));
        }
        int target=end;
        int extent=Math.max(start,target);
        View parent=(View)sc.getParent();
        boolean fits=sc.getScrollY()==0&&card.getHeight()-start+extent<=parent.getHeight()-parent.getPaddingTop()-parent.getPaddingBottom();
        if(fits){
            inline.getLayoutParams().height=extent;
            inline.requestLayout();
            clipFold(extent-start);
        }
        float alpha=content==null?inline.getAlpha():0f;
        fold=ValueAnimator.ofFloat(0f,1f);
        fold.setDuration(ValueAnimator.areAnimatorsEnabled()?(kind==0?145:190):0);
        fold.setInterpolator(new PathInterpolator(.2f,.7f,.25f,1f));
        fold.addUpdateListener(a->{
            float t=(float)a.getAnimatedValue();
            int height=Math.round(start+(target-start)*t);
            if(fits)clipFold(extent-height);
            else if(inline.getLayoutParams().height!=height){
                inline.getLayoutParams().height=height;
                inline.requestLayout();
            }
            inline.setAlpha(kind==0?alpha*(1-t):t);
            inline.setTranslationY(dp(9)*(kind==0?t:1-t));
        });
        fold.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator a){
                if(fits)clipFold(0);
                if(kind==0){
                    inline.removeAllViews();
                    inline.getLayoutParams().height=0;
                    inline.requestLayout();
                }
                else{
                    inline.getChildAt(0).getLayoutParams().height=-2;
                    inline.getLayoutParams().height=-2;
                    inline.requestLayout();
                }
                fold=null;
            }
        });
        fold.start();
    }
    void toggleModes(String type){
        if(opened==2){showInline(0,null);return;}
        LinearLayout choices=box(false);
        choices.setPadding(dp(18),0,dp(18),0);
        for(String choice:new String[]{"自动","Root","Shizuku","系统"}){
            boolean selected=choice.equals(mode());
            TextView option=label(choice+(selected?"    ✓":""),16,selected?blue:ink,selected);
            option.setSelected(selected);
            if(selected)option.setBackground(round(0x160078ff,12));
            action(option,()->{
                if(opened!=2||closing||busy)return;
                prefs.edit().putString("mode",choice).apply();
                route=selectedRoute();
                prompt.setText("使用 "+route+" "+type+"此应用？");
                showInline(0,null);
            });
            choices.addView(option,-1,dp(46));
        }
        showInline(2,choices);
    }
    void toggleDetails(boolean conflict){
        if(opened==1){showInline(0,null);return;}
        String[] ps=info.requestedPermissions;
        String details="版本代码  "+version(info)+"\n最低 SDK  "+info.applicationInfo.minSdkVersion+"    目标 SDK  "+info.applicationInfo.targetSdkVersion
            +(old==null?"":conflict?"\n签名不同":"\n签名一致")+"\n声明权限  "+(ps==null?0:ps.length)
            +(ps==null?"":"\n"+String.join("\n",ps).replace("android.permission.",""));
        TextView text=label(details,14,muted,false);
        text.setLineSpacing(dp(5),1);
        text.setPadding(dp(18),dp(8),dp(18),dp(8));
        ScrollView list=new ScrollView(this){
            protected void onMeasure(int w,int h){
                super.onMeasure(w,MeasureSpec.makeMeasureSpec(dp(190),MeasureSpec.AT_MOST));
            }
            public boolean onTouchEvent(MotionEvent event){
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN&&(canScrollVertically(1)||canScrollVertically(-1)))
                    getParent().requestDisallowInterceptTouchEvent(true);
                return super.onTouchEvent(event);
            }
        };
        list.addView(text,-1,-2);
        showInline(1,list);
    }
    void confirm(){
        stopFold();opened=0;change=null;
        route=selectedRoute();
        card.removeAllViews();gap(card,24);
        ImageView im=new ImageView(this);im.setImageDrawable(icon);card.addView(im,dp(62),dp(62));gap(card,9);
        TextView title=label(name,21,ink,true);title.setMaxLines(2);title.setPadding(dp(16),0,dp(16),0);card.addView(title);
        message(info.packageName,12,muted,false);
        String type=old==null?"安装":version(info)>version(old)?"更新":version(info)==version(old)?"重新安装":"降级";
        String ver=(old==null?"":old.versionName+" → ")+info.versionName;
        message(ver+"  ·  "+android.text.format.Formatter.formatFileSize(this,apk.length()),14,muted,false);
        gap(card,8);
        headerCount=card.getChildCount();
        boolean conflict=old!=null&&!Arrays.equals(info.signatures,old.signatures);
        boolean incompatible=info.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT;
        boolean block=conflict||incompatible||type.equals("降级");
        message(conflict?"签名不一致，已停止安装":incompatible?"需要更高版本的 Android":block?"暂不支持降级":"使用 "+route+" "+type+"此应用？",16,block?0xffe34a43:ink,true);
        prompt=(TextView)card.getChildAt(headerCount);
        prompt.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout tabs=box(true);
        if(!block){
            change=label("切换安装方式  ﹀",14,blue,false);
            action(change,()->toggleModes(type));
            tabs.addView(change,new LinearLayout.LayoutParams(0,-1,1));
        }
        more=label("查看详情  ﹀",14,blue,false);
        action(more,()->toggleDetails(conflict));
        tabs.addView(more,new LinearLayout.LayoutParams(0,-1,1));
        card.addView(tabs,-1,dp(48));
        inline=new FrameLayout(this);card.addView(inline,-1,0);
        buttons(block?"关闭":"取消",type,block?null:this::startInstall);
    }
    void startInstall(){
        if(busy||closing)return;
        if(!route.equals(selectedRoute())){confirm();toast("安装方式已变更，请重新确认");return;}
        if(route.equals("系统")&&!getPackageManager().canRequestPackageInstalls()){
            toast("请允许轻羽安装应用，返回后再次确认");
            launch(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));return;
        }
        stopFold();busy=true;showProgress();
        new Thread(()->{
            try{
                if(route.equals("系统")){systemInstall();runOnUiThread(this::finish);}
                else{
                    Bridge.submit(this,apk,route.equals("Root"));
                    log(this,"成功 · "+route+"   "+info.packageName);
                    Intent launchIntent=null;
                    try{launchIntent=getPackageManager().getLaunchIntentForPackage(info.packageName);}catch(RuntimeException ignored){}
                    final Intent i=launchIntent;
                    runOnUiThread(()->{
                        busy=false;if(isDestroyed()||isFinishing())return;
                        ring.complete();status.setText("安装完成");
                        card.removeViewAt(card.getChildCount()-1);
                        buttons("完成","打开",i==null?null:()->{launch(i);finish();});
                        reveal(card.getChildAt(card.getChildCount()-1));
                    });
                }
            }catch(Exception e){
                log(this,"失败 · "+route+"   "+info.packageName);
                runOnUiThread(()->error(route+" 安装失败",e));
            }finally{apk.delete();}
        }).start();
    }
    void systemInstall()throws Exception{
        PackageInstaller pi=getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setSize(apk.length());
        int id=pi.createSession(p);
        try(PackageInstaller.Session session=pi.openSession(id)){
            try(InputStream in=new FileInputStream(apk);OutputStream out=session.openWrite("base.apk",0,apk.length())){
                Bridge.copy(in,out);session.fsync(out);
            }
            Intent callback=new Intent(this,Result.class).putExtra("pkg",info.packageName);
            int flags=PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0);
            Bundle options=Build.VERSION.SDK_INT>=35?ActivityOptions.makeBasic().setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle():null;
            session.commit(PendingIntent.getActivity(this,id,callback,flags,options).getIntentSender());
        }catch(Exception e){pi.abandonSession(id);throw e;}
    }
    void error(String s,Exception e){
        if(isDestroyed()||isFinishing())return;
        if(busy){
            card.setMinimumHeight(sc.getHeight());
            card.removeViews(headerCount,card.getChildCount()-headerCount);
        }else card.removeAllViews();
        busy=false;gap(card,24);message(s,20,ink,true);
        message(String.valueOf(e.getMessage()),14,muted,false);
        if("Root".equals(route))message("可在首页切换到系统安装或已授权的 Shizuku 后重试。",13,muted,false);
        buttons("关闭","",null);
        reveal(card.getChildAt(headerCount+1));
    }
    protected void onDestroy(){
        afterEntry=null;
        stopFold();
        if(exitMotion!=null){exitMotion.removeAllListeners();exitMotion.cancel();}
        if(!busy&&apk!=null)apk.delete();
        super.onDestroy();
    }
}
