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
    Packages files;
    Uri original;
    boolean deletable,removeSource;
    CheckBox deleteBox;
    long previousSize;
    Visuals.Track track;
    boolean landed,actionsReady;
    Runnable showActions;
    boolean completing;
    int speed,corners,blur,transparency,accent,seconds;
    boolean minimal,haptic,swipe,tracking,dragging;
    float downX,downY,dimStart;
    VelocityTracker velocity;
    float entryFraction=1;
    ValueAnimator entry,resize;
    int revealClip;
    void placeEntry(View root){
        float left=1-entryFraction;
        sc.setPivotY(sc.getHeight());sc.setPivotX(sc.getWidth()/2f);
        sc.setTranslationY((root.getHeight()-sc.getTop())*left);
        sc.setScaleX(1-.025f*left);sc.setScaleY(1-.025f*left);
        sc.setAlpha(Motion.phase(entryFraction,0,.76f));
    }
    void stopResize(){
        if(resize!=null){resize.cancel();resize=null;}
        revealClip=0;sc.invalidateOutline();
    }
    void grow(int delta){
        stopResize();
        if(delta<=0||!ValueAnimator.areAnimatorsEnabled())return;
        resize=ValueAnimator.ofInt(delta,0);
        resize.setDuration(ms(175));resize.setInterpolator(new DecelerateInterpolator());
        resize.addUpdateListener(a->{revealClip=(int)a.getAnimatedValue();sc.invalidateOutline();});
        resize.start();
    }
    int radiusStart;
    ValueAnimator rebound;
    final Batch<Uri> batch=new Batch<>();
    boolean finishedItem,summary,reviewing,autoPending;
    String retryRoute;
    byte[] retryDigest;
    Visuals.Halo halo;
    int[] colors;
    int themeColor;
    int ms(int base){return Motion.duration(base,speed);}
    void feedback(int kind){
        if(!haptic)return;
        int effect=kind==0?HapticFeedbackConstants.VIRTUAL_KEY:
            Build.VERSION.SDK_INT>=30?(kind==1?HapticFeedbackConstants.CONFIRM:HapticFeedbackConstants.REJECT):
            kind==1?HapticFeedbackConstants.CLOCK_TICK:HapticFeedbackConstants.LONG_PRESS;
        sc.performHapticFeedback(effect);
    }
    int percent=-1;
    volatile boolean submitted;
    static final java.util.concurrent.ConcurrentHashMap<Integer,Sheet> pending=new java.util.concurrent.ConcurrentHashMap<>();
    Thread parser;
    final Runnable closeLater=()->{if(!isDestroyed()&&!isFinishing())dismissPanel();};
    boolean busy;
    boolean awaitingCollapse;
    boolean closing;
    boolean entering;
    Boolean blurState;
    int topClip;
    ValueAnimator exitMotion;
    PackageInfo info,old;
    String name,route;
    android.graphics.drawable.Drawable icon;

    protected void onCreate(Bundle b){
        super.onCreate(b);
        themeColor=blue;
        speed=prefs.getInt("speed",1);
        minimal=prefs.getBoolean("minimal",false);
        haptic=prefs.getBoolean("haptic",true);
        swipe=prefs.getBoolean("swipe",true);
        corners=prefs.getInt("corners",27);
        blur=prefs.getInt("blur",13);
        transparency=prefs.getInt("glass",22);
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
                outline.setRoundRect(0,Math.max(revealClip,topClip),view.getWidth(),view.getHeight(),dp(corners));
            }
        });
        sc.addOnLayoutChangeListener((v,l,t,r,bottom,ol,ot,or,ob)->{
            if(entering&&!closing)placeEntry(root);
            if(!closing&&ob>ot&&fold==null&&opened==0&&!busy&&topClip==0){
                int delta=(bottom-t)-(ob-ot);
                if(delta>dp(2))grow(Math.round(delta*entryFraction));
            }
        });
        card=box(false);sc.addView(card,-1,-2);
        int width=Math.min(dp(330),getResources().getDisplayMetrics().widthPixels-dp(32));
        root.addView(sc,new FrameLayout.LayoutParams(width,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
        setContentView(root);
        if(b==null&&ValueAnimator.areAnimatorsEnabled())entryFraction=0;
        if(Build.VERSION.SDK_INT>=31)observeBlur();
        else{stylePanel(false);dimStart=.28f;backdrop(entryFraction);}
        if(entryFraction==0){
            entering=true;sc.setAlpha(0);
            sc.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                public boolean onPreDraw(){
                    sc.getViewTreeObserver().removeOnPreDrawListener(this);
                    if(closing)return true;
                    entry=ValueAnimator.ofFloat(0,1);
                    entry.setDuration(ms(235));
                    entry.setInterpolator(new PathInterpolator(.18f,.72f,.25f,1));
                    entry.addUpdateListener(a->{
                        entryFraction=(float)a.getAnimatedValue();
                        placeEntry(root);backdrop(entryFraction);
                    });
                    entry.addListener(new AnimatorListenerAdapter(){
                        public void onAnimationEnd(Animator a){entering=false;}
                    });
                    entry.start();return true;
                }
            });
        }
        card.setMinimumHeight(dp(minimal?238:375));
        enqueue(getIntent());
        if(batch.waiting.size()>1)review();
        else advance();
    }
    void enqueue(Intent intent){
        ClipData clip=intent.getClipData();
        if(clip!=null)for(int i=0;i<clip.getItemCount();i++)addUri(clip.getItemAt(i).getUri());
        addUri(intent.getData());
        if(Intent.ACTION_SEND.equals(intent.getAction()))addUri(intent.getParcelableExtra(Intent.EXTRA_STREAM));
        if(Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction())){
            java.util.ArrayList<Uri> list=intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if(list!=null)for(Uri u:list)addUri(u);
        }
    }
    void addUri(Uri uri){
        if(uri!=null&&"content".equals(uri.getScheme()))batch.add(uri);
    }
    protected void onNewIntent(Intent i){
        super.onNewIntent(i);
        if(closing){toast("窗口正在关闭，请重新打开文件");return;}
        int n=batch.seen.size();enqueue(i);
        if(n==batch.seen.size()){toast("该文件已在队列中");return;}
        sc.removeCallbacks(closeLater);
        if(finishedItem||summary)advance();
        else toast("已加入等待队列，待确认 "+batch.waiting.size()+" 项");
    }
    void review(){
        reviewing=true;
        java.util.List<Uri> inputs=new java.util.ArrayList<>(batch.waiting);
        loading("正在核对 "+inputs.size()+" 个安装包");
        parser=new Thread(()->{
            StringBuilder list=new StringBuilder();
            java.util.Map<Uri,byte[]> checked=new java.util.HashMap<>();
            for(Uri uri:inputs){
                if(isDestroyed()||Thread.currentThread().isInterrupted())return;
                Packages p=null;
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    p=new Packages(getCacheDir());p.read(in);
                    PackageInfo item=getPackageManager().getPackageArchiveInfo(p.parts.get(0).getPath(),PackageManager.GET_SIGNATURES);
                    if(item==null||item.signatures==null)throw new IOException();
                    list.append(item.packageName).append("  ·  ").append(version(item)).append("\n");
                    checked.put(uri,p.digest);
                }catch(Exception ex){list.append("无法预检，将单独确认\n");}
                finally{if(p!=null)p.clear();}
            }
            whenReady(()->{
                card.removeAllViews();gap(card,24);
                message("批量安装",22,ink,true);
                String method=selectedRoute();
                message(method+"   ·   "+inputs.size()+" 项   ·   保留原文件",14,blue,true);
                message(list.toString().trim(),14,ink,false);
                message("请核对包名和版本代码，仅安装可信来源的文件。",13,muted,false);
                buttons("取消","依次安装",()->{
                    if(!reviewing)return;
                    reviewing=false;batch.route=method;batch.approved.putAll(checked);advance();
                });
            });
        });parser.start();
    }
    void advance(){
        if(closing||busy||isDestroyed()||isFinishing())return;
        sc.removeCallbacks(closeLater);
        stopFold();sc.scrollTo(0,0);
        if(files!=null)files.clear();
        files=null;old=info=null;name=null;previousSize=0;original=null;retryRoute=null;
        inline=null;headerCount=opened=seconds=accent=0;colors=null;halo=null;
        completing=false;showActions=null;deleteBox=null;
        actionsReady=landed=submitted=removeSource=deletable=finishedItem=summary=autoPending=false;
        percent=-1;palette();stylePanel(Boolean.TRUE.equals(blurState));
        card.setMinimumHeight(dp(minimal?238:375));
        if(batch.waiting.isEmpty()&&!batch.results.isEmpty()){
            summary=true;card.removeAllViews();gap(card,26);message("队列完成",22,ink,true);
            message("成功 "+batch.successes+" 项  ·  未安装 "+(batch.results.size()-batch.successes)+" 项",15,blue,true);
            message(String.join("\n",batch.results),14,ink,false);
            if(batch.successes==batch.results.size())seconds=prefs.getInt("delay",0);
            buttons("完成","",null);reveal(card);return;
        }
        original=batch.waiting.poll();
        readItem();
    }
    void readItem(){
        loading(batch.seen.size()>1?"正在读取   "+(batch.results.size()+1)+" / "+batch.seen.size():"正在读取安装包");
        parser=new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            try{parse();whenReady(this::confirm);}
            catch(Exception e){retryDigest=null;whenReady(()->error("无法读取安装包",e));}
            finally{if(isDestroyed()&&files!=null)files.clear();}
        });parser.start();
    }
    void skip(){
        batch.record(name==null?"无法读取":info.packageName,false);advance();
    }
    void resumeAuto(){
        if(autoPending&&hasWindowFocus()&&!closing&&!busy&&!isDestroyed()&&!isFinishing()){
            if(card.isLayoutRequested()){sc.postOnAnimation(this::resumeAuto);return;}
            autoPending=false;startInstall();
        }
    }
    public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);if(focused)resumeAuto();
    }
    public void onBackPressed(){if(!busy)dismissPanel();}
    void whenReady(Runnable render){
        runOnUiThread(()->{
            Runnable display=()->{
                if(isDestroyed()||isFinishing()||closing)return;
                if(accent!=0){
                    blue=accent;
                    rule=Motion.tint(dark?0x404040:0xe6e6e6,blue,12,255);
                    stylePanel(Boolean.TRUE.equals(blurState));
                }
                render.run();
                if(headerCount==0)reveal(card);
                else stagger();
            };
            display.run();
        });
    }
    void stagger(){
        if(!ValueAnimator.areAnimatorsEnabled())return;
        for(int i=3;i<card.getChildCount();i++){
            View child=card.getChildAt(i);
            if(child==inline||child instanceof Space)continue;
            child.setAlpha(0);
            if(i==3){child.setScaleX(.78f);child.setScaleY(.78f);}
            ObjectAnimator a=ObjectAnimator.ofPropertyValuesHolder(child,PropertyValuesHolder.ofFloat(View.ALPHA,1),
                PropertyValuesHolder.ofFloat(View.SCALE_X,1),PropertyValuesHolder.ofFloat(View.SCALE_Y,1));
            a.setStartDelay(ms(i==3?30:i<headerCount?60:90));a.setDuration(ms(155));a.start();
        }
    }
    void stylePanel(boolean glass){
        int density=glass?transparency:Math.min(8,transparency);
        // Keep labels readable even over the opposite extreme of wallpaper brightness.
        int contrast=Math.max(0,density-10);
        int pole=dark?0xffffff:0;
        muted=Motion.tint(dark?0xc7c7cf:0x525360,pole,contrast*2,255);
        blue=Motion.tint(accent==0?themeColor:accent,pole,contrast,255);
        sc.setBackground(Visuals.glass(this,corners,transparency,glass));
        if(theme==0)sc.setElevation(dp(7));
    }
    void backdrop(float f){
        Window window=getWindow();WindowManager.LayoutParams attrs=window.getAttributes();
        attrs.dimAmount=dimStart*f;
        if(Build.VERSION.SDK_INT>=31)attrs.setBlurBehindRadius(Math.round(radiusStart*f));
        window.setAttributes(attrs);
    }
    @android.annotation.TargetApi(31)
    void observeBlur(){
        WindowManager manager=getWindowManager();
        Consumer<Boolean> update=enabled->{
            if(closing||isDestroyed()||isFinishing())return;
            enabled=enabled&&blur>0;
            if(enabled.equals(blurState))return;
            blurState=enabled;
            Window window=getWindow();
            WindowManager.LayoutParams params=window.getAttributes();
            params.flags|=WindowManager.LayoutParams.FLAG_DIM_BEHIND;
            if(enabled)params.flags|=WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            else params.flags&=~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            radiusStart=enabled?Math.min(dp(blur),90):0;
            dimStart=enabled?(dark?.15f:.09f):.28f;
            backdrop(entryFraction);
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
        if(closing||awaitingCollapse)return true;
        if(!swipe||busy||entering||reviewing||autoPending||headerCount==0&&!summary||rebound!=null)return super.dispatchTouchEvent(event);
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            if(velocity==null)velocity=VelocityTracker.obtain();
            velocity.clear();velocity.addMovement(event);
            downY=event.getY();downX=event.getX();
            Rect bounds=new Rect();sc.getGlobalVisibleRect(bounds);
            tracking=bounds.contains((int)event.getRawX(),(int)event.getRawY())&&!sc.canScrollVertically(-1);
            if(inline!=null&&inline.getGlobalVisibleRect(bounds)&&bounds.contains((int)event.getRawX(),(int)event.getRawY()))tracking=false;
        }
        if(!tracking)return super.dispatchTouchEvent(event);
        velocity.addMovement(event);
        float dy=event.getY()-downY;
        int slop=ViewConfiguration.get(this).getScaledTouchSlop();
        if(!dragging&&action==MotionEvent.ACTION_MOVE){
            if((dy< -slop&&sc.canScrollVertically(1))||Math.abs(event.getX()-downX)>slop||event.getPointerCount()!=1)tracking=false;
            else if(Math.abs(dy)>slop){
                dragging=true;
                MotionEvent cancel=MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
                stopFold();
                WindowManager.LayoutParams attrs=getWindow().getAttributes();
                dimStart=attrs.dimAmount;
                radiusStart=Build.VERSION.SDK_INT>=31?attrs.getBlurBehindRadius():0;
            }
        }
        if(!dragging)return super.dispatchTouchEvent(event);
        if(action==MotionEvent.ACTION_MOVE)drag(dy<0?Math.max(-dp(21),(dy+slop)*.12f):Math.max(0,dy-slop));
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            tracking=dragging=false;
            float y=sc.getTranslationY();
            velocity.computeCurrentVelocity(1000);
            if(action==MotionEvent.ACTION_UP&&(Motion.dismiss(y,sc.getHeight(),getResources().getDisplayMetrics().density)||
                y>dp(14)&&velocity.getYVelocity()>dp(950)))dismissPanel();
            else{
                rebound=ValueAnimator.ofFloat(y,0);
                rebound.setDuration(ms(205));rebound.setInterpolator(new OvershootInterpolator(.85f));
                rebound.addUpdateListener(a->drag((Float)a.getAnimatedValue()));
                rebound.addListener(new AnimatorListenerAdapter(){public void onAnimationEnd(Animator a){rebound=null;}});
                rebound.start();
            }
        }
        return true;
    }
    void drag(float y){
        sc.setTranslationY(y);
        sc.setPivotY(sc.getHeight());sc.setScaleY(1+Math.max(0,-y)/Math.max(1,sc.getHeight())*.42f);
        backdrop(Math.max(0,1-Math.max(0,y)/Math.max(1,sc.getHeight())));
    }
    void dismissPanel(){
        if(closing||busy||isFinishing()||isDestroyed())return;
        closing=true;
        sc.removeCallbacks(closeLater);
        if(rebound!=null)rebound.cancel();
        stopFold();
        if(entry!=null)entry.cancel();
        sc.animate().cancel();
        if(!ValueAnimator.areAnimatorsEnabled()||!sc.isAttachedToWindow()){
            finish();return;
        }
        float startY=sc.getTranslationY(),opacity=sc.getAlpha();
        float sx=sc.getScaleX(),sy=sc.getScaleY();
        float endY=((View)sc.getParent()).getHeight()-sc.getTop();
        Window window=getWindow();
        WindowManager.LayoutParams attrs=window.getAttributes();
        float dim=attrs.dimAmount;
        int radius=Build.VERSION.SDK_INT>=31?attrs.getBlurBehindRadius():0;
        exitMotion=ValueAnimator.ofFloat(1f,0f);
        exitMotion.setDuration(ms(185));
        exitMotion.setInterpolator(new PathInterpolator(.32f,0f,.68f,1f));
        exitMotion.addUpdateListener(anim->{
            float remaining=(float)anim.getAnimatedValue();
            sc.setTranslationY(startY+(endY-startY)*(1f-remaining));
            sc.setScaleX(sx*(.975f+.025f*remaining));sc.setScaleY(sy*(.975f+.025f*remaining));
            sc.setAlpha(opacity*Motion.phase(remaining,.08f,.95f));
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
        Uri uri=original;
        if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("请从文件管理器选择 APK");
        original=uri;
        files=new Packages(getCacheDir());
        try(InputStream in=getContentResolver().openInputStream(uri)){files.read(in);}
        PackageManager pm=getPackageManager();
        apk=files.parts.get(0);
        info=pm.getPackageArchiveInfo(apk.getPath(),PackageManager.GET_SIGNATURES|PackageManager.GET_PERMISSIONS);
        if(info==null||info.signatures==null)throw new IOException("无法解析基础 APK，请检查签名或补齐分包");
        deletable=canRemove();
        info.applicationInfo.sourceDir=info.applicationInfo.publicSourceDir=apk.getPath();
        name=info.applicationInfo.loadLabel(pm).toString().replaceAll("[\\p{C}]","").trim();
        icon=info.applicationInfo.loadIcon(pm);
        if(theme==4&&prefs.getBoolean("accent",true)){
            colors=Visuals.palette(icon,dark,blue);accent=colors[0];
        }
        try{old=pm.getPackageInfo(info.packageName,PackageManager.GET_SIGNATURES|PackageManager.GET_PERMISSIONS);
            previousSize=new File(old.applicationInfo.sourceDir).length();
            if(old.applicationInfo.splitSourceDirs!=null)for(String f:old.applicationInfo.splitSourceDirs)previousSize+=new File(f).length();}catch(PackageManager.NameNotFoundException ignored){}
    }
    boolean canRemove(){
        try{
            if(!android.provider.DocumentsContract.isDocumentUri(this,original)||
                checkUriPermission(original,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_WRITE_URI_PERMISSION)!=PackageManager.PERMISSION_GRANTED)return false;
            try(android.database.Cursor c=getContentResolver().query(original,new String[]{"flags"},null,null,null)){
                return c!=null&&c.moveToFirst()&&(c.getInt(0)&android.provider.DocumentsContract.Document.FLAG_SUPPORTS_DELETE)!=0;
            }
        }catch(Exception ignored){return false;}
    }
    String size(long bytes){return android.text.format.Formatter.formatFileSize(this,bytes);}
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
        v.animate().alpha(1).translationY(0).setDuration(ms(155))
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
                animate().scaleX(1).scaleY(1).setDuration(ms(180)).setInterpolator(new DecelerateInterpolator()).start();
            }
        }
    }
    void showProgress(){
        if(halo!=null)halo.breathe();
        int height=sc.getHeight();
        int top=card.getChildAt(headerCount).getTop();
        sc.scrollTo(0,0);
        card.removeViews(headerCount,card.getChildCount()-headerCount);
        LinearLayout panel=box(false);
        panel.setMinimumHeight(Math.max(dp(92),height-top-dp(66)));

        panel.setClipChildren(false);
        card.setClipChildren(false);
        track=new Visuals.Track(this);
        panel.addView(track,-1,dp(66));
        panel.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(!landed&&!completing){
                track.setTranslationY(v.getHeight()-track.getTop()-dp(2));
                status.setTranslationY(-dp(33));
            }
        });
        status=label("正在使用 "+route+" 安装",16,ink,true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        panel.addView(status,-1,-2);
        card.addView(panel,-1,-2);
        gap(card,66);
        status.setAlpha(0);
        status.animate().alpha(1).setDuration(ms(145)).start();
        sc.post(()->sc.fullScroll(View.FOCUS_DOWN));
    }
    void landCheck(){
        landed=true;
        track.setTranslationY(0);status.setTranslationY(0);status.setAlpha(1);
        if(actionsReady)showActions.run();
    }
    void buttons(String left,String right,Runnable next){
        gap(card,8);
        LinearLayout bar=box(true);bar.setPadding(dp(16),0,dp(16),dp(12));
        LinearLayout cancel=box(true);cancel.addView(label(left,17,blue,false));
        if(seconds>0&&"完成".equals(left)){
            Visuals.Timer timer=new Visuals.Timer(this,seconds);
            cancel.addView(new Space(this),dp(8),1);cancel.addView(timer,dp(24),dp(24));
            sc.postDelayed(closeLater,Math.max(0,timer.end-SystemClock.elapsedRealtime()));
        }
        cancel.setBackground(round(rule,23));action(cancel,this::dismissPanel);
        bar.addView(cancel,new LinearLayout.LayoutParams(0,-1,1));
        if(next!=null){
            bar.addView(new Space(this),dp(10),1);
            TextView ok=label(right,17,0xffffffff,true);ok.setBackground(round(primary(),23));action(ok,next);
            bar.addView(ok,new LinearLayout.LayoutParams(0,-1,1));
        }
        card.addView(bar,-1,dp(58));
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
        stopResize();stopFold();
        int start=inline.getHeight();
        opened=kind;
        more.setText(kind==1?"收起详情  ⌃":"查看详情  ﹀");
        if(change!=null)change.setText(route+(kind==2?"  ⌃":"  ﹀"));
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
        fold.setDuration(ValueAnimator.areAnimatorsEnabled()?ms(kind==0?145:190):0);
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
            boolean selected=choice.equals(retryRoute==null?mode():retryRoute);
            TextView option=label(choice+(selected?"    ✓":""),16,selected?blue:ink,selected);
            option.setSelected(selected);
            if(selected)option.setBackground(round((blue&0xffffff)|0x20000000,12));
            action(option,()->{
                if(opened!=2||closing||busy)return;
                retryRoute=null;prefs.edit().putString("mode",choice).apply();
                route=selectedRoute();
                change.setText(route+"  ﹀");
                showInline(0,null);
            });
            choices.addView(option,-1,dp(46));
        }
        showInline(2,choices);
    }
    void toggleDetails(boolean conflict){
        if(opened==1){showInline(0,null);return;}
        String[] ps=info.requestedPermissions;
        String details="版本代码  "+(old==null?"":version(old)+" → ")+version(info)+"\n最低 SDK  "+info.applicationInfo.minSdkVersion+"    目标 SDK  "+info.applicationInfo.targetSdkVersion
            +(old==null?"":conflict?"\n签名不同":"\n签名一致")+"\n声明权限  "+(ps==null?0:ps.length)
            +(ps==null?"":"\n"+String.join("\n",ps).replace("android.permission.",""));
        if(old!=null){
            for(String p:Packages.added(old.requestedPermissions,ps))details+="\n＋ "+p;
            for(String p:Packages.added(ps,old.requestedPermissions))details+="\n－ "+p;
        }
        if(files.parts.size()>1)details+="\n权限和签名预检以基础 APK 为准，全部分包由系统最终校验。";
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
        stopFold();opened=0;change=null;deleteBox=null;inline=null;autoPending=false;
        route=retryRoute==null?selectedRoute():retryRoute;
        card.removeAllViews();gap(card,10);View handle=new View(this);handle.setBackground(round(rule,3));card.addView(handle,dp(36),dp(4));gap(card,14);
        FrameLayout image=new FrameLayout(this);image.setClipChildren(false);card.setClipChildren(false);
        if(theme!=3&&theme!=5){
            halo=new Visuals.Halo(this,colors);
            image.addView(halo,new FrameLayout.LayoutParams(dp(144),dp(94),Gravity.CENTER));
        }
        ImageView im=new ImageView(this);im.setImageDrawable(icon);
        image.addView(im,new FrameLayout.LayoutParams(dp(62),dp(62),Gravity.CENTER));card.addView(image,-1,dp(62));gap(card,9);
        TextView title=label(name,21,ink,true);title.setMaxLines(2);title.setPadding(dp(16),0,dp(16),0);card.addView(title);
        if(!minimal||batch.seen.size()>1)message(info.packageName,12,muted,false);
        String type=old==null?"安装":version(info)>version(old)?"更新":version(info)==version(old)?"重新安装":"降级";
        String ver=(old==null?"":old.versionName+" → ")+info.versionName;
        message(ver,16,ink,true);
        Visuals.roll((TextView)card.getChildAt(card.getChildCount()-1),old==null?"":String.valueOf(old.versionName),String.valueOf(info.versionName),speed);
        String abi=files.abis.isEmpty()?"": "  ·  "+String.join(" / ",files.abis);
        if(!minimal)message((previousSize>0?size(previousSize)+" → ":"")+size(files.total)+abi+(files.parts.size()>1?"  ·  "+files.parts.size()+" 个 APK":""),13,muted,false);
        if(!minimal)Visuals.roll((TextView)card.getChildAt(card.getChildCount()-1),previousSize==0?"":size(previousSize),size(files.total),speed);
        gap(card,8);
        headerCount=card.getChildCount();
        boolean conflict=old!=null&&!Arrays.equals(info.signatures,old.signatures);
        boolean incompatible=info.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT;
        boolean block=conflict||incompatible||type.equals("降级");
        if(batch.seen.size()>1)message("队列  "+(batch.results.size()+1)+" / "+batch.seen.size(),13,blue,false);
        boolean unchanged=retryDigest!=null&&Arrays.equals(retryDigest,files.digest);
        if(retryDigest!=null&&!unchanged)toast("文件内容有变化，请重新确认");
        retryDigest=null;
        if(!block&&(unchanged||batch.matches(original,files.digest,route))){
            message((unchanged?"正在重试  ·  ":"已核对批量清单  ·  ")+route,14,ink,true);
            autoPending=true;card.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                public boolean onPreDraw(){
                    card.getViewTreeObserver().removeOnPreDrawListener(this);
                    sc.postOnAnimation(Sheet.this::resumeAuto);return true;
                }
            });return;
        }
        if(minimal&&!block&&batch.seen.size()==1){
            buttons("取消",type,this::startInstall);return;
        }
        message(conflict?"签名不一致，已停止安装":incompatible?"需要更高版本的 Android":block?"暂不支持降级":old==null?"请确认安装来源可信":"✓ 签名一致   ·   新增 "+Packages.added(old.requestedPermissions,info.requestedPermissions).size()+" 项权限",14,block?0xffe34a43:ink,true);
        prompt=(TextView)card.getChildAt(card.getChildCount()-1);
        prompt.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout tabs=box(true);
        if(!block){
            change=label(route+"  ﹀",14,blue,false);
            action(change,()->toggleModes(type));
            tabs.addView(change,new LinearLayout.LayoutParams(0,-1,1));
        }
        more=label("查看详情  ﹀",14,blue,false);
        action(more,()->toggleDetails(conflict));
        tabs.addView(more,new LinearLayout.LayoutParams(0,-1,1));
        card.addView(tabs,-1,dp(48));
        inline=new FrameLayout(this);card.addView(inline,-1,0);
        if(!block){
            deleteBox=new CheckBox(this);deleteBox.setText(deletable?"安装成功后删除原文件":"来源只读 · 保留原文件");
            deleteBox.setButtonTintList(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked},{}},new int[]{blue,muted}));
            deleteBox.setTextColor(muted);deleteBox.setTextSize(13);deleteBox.setEnabled(deletable);
            deleteBox.setFilterTouchesWhenObscured(true);card.addView(deleteBox,-2,dp(44));
        }
        if(batch.seen.size()>1){
            if(!block)addSkip();
            buttons("结束队列",block?"跳过":type,block?this::skip:this::startInstall);
        }else buttons(block?"关闭":"取消",type,block?null:this::startInstall);
    }
    void addSkip(){
        TextView skip=label("跳过此项",15,blue,false);action(skip,this::skip);card.addView(skip,-1,dp(44));
    }
    void startInstall(){
        if(busy||closing||awaitingCollapse)return;
        if(inline!=null&&(opened!=0||fold!=null||inline.getHeight()>0)){
            awaitingCollapse=true;
            if(opened!=0)showInline(0,null);
            sc.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                public boolean onPreDraw(){
                    if(!Motion.collapsed(opened,fold!=null,inline.getHeight(),topClip))return true;
                    sc.getViewTreeObserver().removeOnPreDrawListener(this);
                    sc.postOnAnimation(()->{
                        awaitingCollapse=false;
                        if(!isFinishing()&&!isDestroyed()&&!closing&&hasWindowFocus())startInstall();
                    });
                    return true;
                }
            });
            sc.invalidate();
            return;
        }
        if(retryRoute==null&&!route.equals(selectedRoute())){batch.approved.remove(original);confirm();toast("安装方式已变更，请重新确认");return;}
        if(route.equals("系统")&&!getPackageManager().canRequestPackageInstalls()){
            batch.approved.remove(original);confirm();
            toast("请允许轻羽安装应用，返回后再次确认");
            launch(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));return;
        }
        removeSource=deleteBox!=null&&deletable&&deleteBox.isChecked();
        feedback(0);
        stopResize();stopFold();busy=true;showProgress();
        Packages current=files;
        new Thread(()->{
            try{
                if(route.equals("系统"))systemInstall();
                else{
                    Bridge.submit(this,files,route.equals("Root"),this::progress);
                    completed(0,"");
                }
            }catch(Exception e){completed(1,e.getMessage());}
            finally{current.clear();}
        }).start();
    }
    synchronized void progress(long bytes){
        int value=bytes<0?-1:(int)(bytes*100/files.total);
        if(submitted||(value>=0&&percent>=value))return;
        if(value<0)submitted=true;
        percent=value;
        runOnUiThread(()->{
            if(!busy||isDestroyed()||isFinishing())return;
            track.update(value);
            status.setText(value<0?"等待系统确认与校验":"正在写入安装包");
            track.setContentDescription(value<0?"等待确认":value+"%");
        });
    }
    void completed(int code,String reason){
        submitted=true;
        log(this,(code==0?"成功":code==3?"已取消":"失败")+" · "+route+"   "+info.packageName);
        if(code!=0){
            runOnUiThread(()->error(code==3?"安装已取消":route+" 安装失败",new IOException(reason),code));
            return;
        }
        runOnUiThread(()->{
            if(isDestroyed()||isFinishing())return;
            if(halo!=null)halo.fade();
            feedback(1);
            Runnable complete=()->{
                if(isDestroyed()||isFinishing())return;
                completing=true;
                track.complete(status,removeSource?"正在核对原文件":"安装完成",0,0,this::landCheck);
            };
            if(track.isLaidOut())complete.run();
            else track.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                public boolean onPreDraw(){
                    track.getViewTreeObserver().removeOnPreDrawListener(this);
                    track.postOnAnimation(complete);return true;
                }
            });
        });
        boolean removed=false;
        if(Packages.mayRemove(code,removeSource,removeSource&&canRemove())){
            try{
                if(files.same(getContentResolver().openInputStream(original)))
                    removed=android.provider.DocumentsContract.deleteDocument(getContentResolver(),original);
            }catch(Exception ignored){}
        }
        boolean retained=removeSource&&!removed;
        Intent launchIntent=null;
        try{launchIntent=getPackageManager().getLaunchIntentForPackage(info.packageName);}catch(RuntimeException ignored){}
        final Intent i=launchIntent;
        runOnUiThread(()->{
            if(isDestroyed()||isFinishing())return;
            actionsReady=true;
            showActions=()->{
            busy=false;if(isDestroyed()||isFinishing())return;
            status.setText(!removeSource?"安装完成":retained?"安装完成 · 原文件已保留":"安装完成 · 已删除原文件");
            batch.record(info.packageName,true);
            finishedItem=true;
            if(batch.seen.size()>1&&!retained){
                advance();return;
            }
            if(batch.seen.size()>1){
                buttons("关闭","继续队列",this::advance);return;
            }
            int delay=prefs.getInt("delay",0);
            seconds=Packages.autoClose(code,delay,retained)?delay:0;
            card.removeViewAt(card.getChildCount()-1);
            buttons("完成","打开",i==null?null:()->{launch(i);finish();});
            reveal(card.getChildAt(card.getChildCount()-1));
            sc.post(()->sc.fullScroll(View.FOCUS_DOWN));
            };
            if(landed)showActions.run();
        });
    }
    void systemInstall()throws Exception{
        PackageInstaller pi=getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(info.packageName);p.setSize(files.total);
        int id=pi.createSession(p);
        try(PackageInstaller.Session session=pi.openSession(id)){
            long written=0;
            for(int k=0;k<files.parts.size();k++){
                File part=files.parts.get(k);
                final long base=written;
                try(InputStream in=new FileInputStream(part);OutputStream out=session.openWrite(k==0?"base.apk":"part"+k+".apk",0,part.length())){
                    long n=Packages.transfer(in,out,part.length(),v->progress(base+v));
                    if(n!=part.length())throw new IOException("安装包写入不完整");
                    written+=n;session.fsync(out);
                }
            }
            progress(-1);
            Intent callback=new Intent(this,Result.class).putExtra("pkg",info.packageName).putExtra("session",id);
            int flags=PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0);
            Bundle options=Build.VERSION.SDK_INT>=35?ActivityOptions.makeBasic().setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle():null;
            pending.put(id,this);
            session.commit(PendingIntent.getActivity(this,id,callback,flags,options).getIntentSender());
        }catch(Exception e){pending.remove(id);pi.abandonSession(id);throw e;}
    }
    void error(String title,Exception e){error(title,e,1);}
    void error(String s,Exception e,int code){
        if(isDestroyed()||isFinishing())return;
        if(halo!=null)halo.fade();
        boolean busyBeforeError=busy;
        if(code!=3)feedback(2);
        if(busy){
            card.setMinimumHeight(sc.getHeight());
            card.removeViews(headerCount,card.getChildCount()-headerCount);
        }else card.removeAllViews();
        busy=false;gap(card,24);message(s,20,ink,true);
        String raw=String.valueOf(e.getMessage());
        message(Packages.reason(raw,code),15,ink,false);
        if(!raw.equals("null")&&code!=3)message(raw.split("\\n\\s*at ")[0],13,muted,false);
        batch.approved.remove(original);
        if(busyBeforeError){
            LinearLayout choices=box(true);
            for(String method:new String[]{"Root","Shizuku","系统"}){
                TextView option=label(method+(method.equals(route)?" ✓":""),14,method.equals(route)?blue:ink,true);
                action(option,()->{retryRoute=method;route=method;retry();});
                choices.addView(option,new LinearLayout.LayoutParams(0,-1,1));
            }
            message("点选安装方式即可重试",13,muted,false);card.addView(choices,-1,dp(48));
        }
        if(batch.seen.size()>1)addSkip();
        buttons(batch.seen.size()>1?"结束队列":"关闭","重试",original==null?null:this::retry);
        reveal(card);sc.post(()->sc.fullScroll(View.FOCUS_DOWN));
    }
    void retry(){
        if(busy||closing)return;
        retryDigest=headerCount>0&&files!=null?files.digest:null;
        if(retryDigest!=null)retryRoute=route;
        if(files!=null)files.clear();
        files=null;name=null;old=info=null;previousSize=0;inline=null;deleteBox=null;
        submitted=deletable=removeSource=false;percent=-1;headerCount=0;
        sc.scrollTo(0,0);readItem();
    }
    protected void onDestroy(){
        if(entry!=null)entry.cancel();
        stopResize();
        if(velocity!=null)velocity.recycle();
        stopFold();
        if(rebound!=null)rebound.cancel();
        if(exitMotion!=null){exitMotion.removeAllListeners();exitMotion.cancel();}
        sc.removeCallbacks(closeLater);
        pending.values().remove(this);
        if(parser!=null)parser.interrupt();
        if(!busy&&files!=null&&(parser==null||!parser.isAlive()))files.clear();
        super.onDestroy();
    }
}
