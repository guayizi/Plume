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
    ScrollView scroll;
    ViewGroup sc;
    FrameLayout root;
    View grip;
    LinearLayout detailsPage;
    float detailFraction;
    ValueAnimator detailMotion;
    boolean detailsOpen,detailEdge,detailDragging,leavingDetails,modeExpanded;
    float modeReveal;
    ValueAnimator modeMotion;
    float detailDownX,detailDownY;
    int headerCount,navInset;
    LinearLayout modePanel;
    TextView more,change,prompt;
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
        revealClip=0;grip.setTranslationY(topClip);sc.invalidateOutline();
    }
    void grow(int delta){
        stopResize();
        if(delta<=0||!ValueAnimator.areAnimatorsEnabled())return;
        resize=ValueAnimator.ofInt(delta,0);
        resize.setDuration(ms(175));resize.setInterpolator(new DecelerateInterpolator());
        resize.addUpdateListener(a->{revealClip=(int)a.getAnimatedValue();grip.setTranslationY(revealClip);sc.invalidateOutline();});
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
    GamePanel game;
    int sideInset;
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
        corners=prefs.getInt("corners",30);
        blur=prefs.getInt("blur",18);
        transparency=prefs.getInt("glass",27);
        overridePendingTransition(0,0);
        Window sheetWindow=getWindow();
        sheetWindow.setStatusBarColor(Color.TRANSPARENT);sheetWindow.setNavigationBarColor(Color.TRANSPARENT);
        if(Build.VERSION.SDK_INT>=29){
            sheetWindow.setStatusBarContrastEnforced(false);sheetWindow.setNavigationBarContrastEnforced(false);
        }
        updateBars();
        root=new FrameLayout(this);
        // One surface owns the grip and both pages. Only the confirmation content
        // determines height, regardless of how many permissions the APK requests.
        sc=new ViewGroup(this){
            protected void onMeasure(int w,int h){
                int width=MeasureSpec.getSize(w),limit=MeasureSpec.getSize(h);
                if(game!=null)width=GameStyle.width(width,dp(12),dp(520));
                int base=game==null?Motion.sheetHeight(limit,0):0;
                int reserve=dp(21)+(game==null?navInset:0);
                int target=Math.max(0,base-reserve)+(modePanel==null?0:dp(106));
                if(card.getMinimumHeight()!=target)card.setMinimumHeight(target);
                int exact=MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY);
                grip.measure(MeasureSpec.makeMeasureSpec(dp(38),MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(dp(4),MeasureSpec.EXACTLY));
                scroll.measure(exact,MeasureSpec.makeMeasureSpec(Math.max(0,limit-reserve),MeasureSpec.AT_MOST));
                if(detailsPage!=null)detailsPage.measure(exact,MeasureSpec.makeMeasureSpec(scroll.getMeasuredHeight(),MeasureSpec.EXACTLY));
                setMeasuredDimension(width,Math.min(limit,reserve+scroll.getMeasuredHeight()));
            }
            protected void onLayout(boolean changed,int l,int t,int r,int b){
                int x=(getWidth()-grip.getMeasuredWidth())/2;
                grip.layout(x,dp(8),x+grip.getMeasuredWidth(),dp(8)+grip.getMeasuredHeight());
                int bottom=dp(21)+scroll.getMeasuredHeight();
                scroll.layout(0,dp(21),getWidth(),bottom);
                if(detailsPage!=null){
                    detailsPage.layout(0,dp(21),getWidth(),bottom);
                    positionDetails(detailFraction);
                }
            }
        };
        sc.setOnApplyWindowInsetsListener((v,insets)->{
            int bottom=insets.getSystemWindowInsetBottom();
            int side=Math.max(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetRight());
            root.setPadding(0,insets.getSystemWindowInsetTop(),0,0);
            if(navInset!=bottom||sideInset!=side){
                navInset=bottom;sideInset=side;
                layoutPanel();
            }
            return insets;
        });
        sc.setClipToOutline(true);
        sc.setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View v,Outline outline){
                int top=Math.max(revealClip,topClip);
                int radius=Math.max(0,Math.min(dp(game==null?corners:game.radius),(v.getHeight()-top)/2));
                outline.setRoundRect(0,top,v.getWidth(),v.getHeight()+(game==null?radius:0),radius);
            }
        });
        sc.addOnLayoutChangeListener((v,l,t,r,bottom,ol,ot,or,ob)->{
            if(entering&&!closing)placeEntry(root);
            if(!closing&&ob>ot&&modePanel==null&&!busy&&topClip==0){
                int delta=(bottom-t)-(ob-ot);
                if(delta>dp(2))grow(Math.round(delta*entryFraction));
            }
        });
        grip=new View(this);
        styleGrip();
        scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        card=box(false);scroll.addView(card,-1,-2);
        sc.addView(scroll);sc.addView(grip);
        root.addView(sc,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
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
        enqueue(getIntent());
        if(batch.waiting.isEmpty()){
            gap(card,26);
            message("请重新选择安装包",20,ink,true);
            message("分享内容没有可读取的安装包。请重新选取 APK 或 APKS 文件。",15,muted,false);
            buttons("取消","选择安装包",()->{
                try{
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),8);
                }catch(ActivityNotFoundException e){toast("请从文件管理器分享 APK 到轻羽");}
            });
            return;
        }
        if(batch.waiting.size()>1)review();
        else advance();
    }
    void layoutPanel(){
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)sc.getLayoutParams();
        lp.width=game==null?-1:-2;
        int side=game==null?0:sideInset;
        lp.setMargins(side,0,side,game==null?0:navInset+dp(12));
        sc.setLayoutParams(lp);
        sc.setElevation(game==null?0:dp(12));
        sc.invalidateOutline();
    }
    void resetPanel(){
        game=null;accent=0;colors=null;halo=null;icon=null;
        palette();themeColor=blue;
        styleGrip();layoutPanel();stylePanel(Boolean.TRUE.equals(blurState));
    }
    void updateBars(){
        int flags=View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if(!dark)flags|=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        boolean night=(config.uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)
            ==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        if(dark==night||closing)return;
        int oldInk=ink,oldMuted=muted,oldBlue=blue;
        palette();themeColor=blue;
        if(icon!=null&&accent!=0){
            colors=Visuals.palette(icon,dark,blue);accent=colors[0];
        }
        updateBars();styleGrip();
        boolean glass=Boolean.TRUE.equals(blurState);
        dimStart=glass?(dark?.15f:.09f):.28f;
        backdrop(entryFraction);stylePanel(glass);
        if(game==null)recolor(sc,oldInk,oldMuted,oldBlue);
    }
    // Preserve active installation sessions, the selection and both scroll positions.
    void recolor(View view,int oldInk,int oldMuted,int oldBlue){
        if(view instanceof TextView){
            TextView text=(TextView)view;
            int color=text.getCurrentTextColor();
            if(color==oldInk)text.setTextColor(ink);
            else if(color==oldMuted)text.setTextColor(muted);
            else if(color==oldBlue)text.setTextColor(blue);
            else if(color==Color.WHITE&&text.isClickable())text.setBackground(round(primary(),23));
            if(text instanceof CheckBox)styleDeleteBox((CheckBox)text);
        }
        if(view instanceof LinearLayout&&view.isClickable()&&view.getBackground()!=null)
            view.setBackground(round(rule,23));
        if(view instanceof ViewGroup){
            ViewGroup parent=(ViewGroup)view;
            for(int i=0;i<parent.getChildCount();i++)recolor(parent.getChildAt(i),oldInk,oldMuted,oldBlue);
        }
        view.invalidate();
    }
    void enqueue(Intent intent){
        ClipData clip=intent.getClipData();
        if(clip!=null)for(int i=0;i<clip.getItemCount();i++)addUri(clip.getItemAt(i).getUri());
        addUri(intent.getData());
        if(Intent.ACTION_SEND.equals(intent.getAction())||Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction())){
            try{
                Bundle extras=intent.getExtras();
                Object stream=extras==null?null:extras.get(Intent.EXTRA_STREAM);
                if(stream instanceof Uri)addUri((Uri)stream);
                else if(stream instanceof java.util.List<?>)for(Object item:(java.util.List<?>)stream)
                    if(item instanceof Uri)addUri((Uri)item);
            }catch(BadParcelableException ignored){} // Other senders may still supply valid ClipData.
        }
    }
    void addUri(Uri uri){
        if(uri!=null&&"content".equals(uri.getScheme()))batch.add(uri);
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=8||result!=RESULT_OK||data==null||closing||!batch.seen.isEmpty())return;
        addUri(data.getData());
        if(batch.waiting.isEmpty()){toast("请选取可读取的安装包");return;}
        advance();
    }
    protected void onNewIntent(Intent i){
        super.onNewIntent(i);
        if(closing){toast("窗口正在关闭，请重新打开文件");return;}
        int n=batch.seen.size();enqueue(i);
        if(n==batch.seen.size()){
            toast("file".equals(i.getScheme())?"旧式链接需要从文件管理器分享或在首页重新选取":"该文件已在队列中");
            return;
        }
        sc.removeCallbacks(closeLater);
        if(n==0||finishedItem||summary)advance();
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
                    p=newPackages();p.read(in);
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
        stopFold();scroll.scrollTo(0,0);
        if(files!=null)files.clear();
        files=null;old=info=null;name=null;previousSize=0;original=null;retryRoute=null;
        headerCount=seconds=0;resetPanel();
        completing=false;showActions=null;deleteBox=null;
        actionsReady=landed=submitted=removeSource=deletable=finishedItem=summary=autoPending=false;
        percent=-1;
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
    public void onBackPressed(){if(detailsOpen)closeDetails();else if(modeExpanded)animateMode(false,null);else if(!busy)dismissPanel();}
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
        for(int i=0;i<card.getChildCount();i++){
            View child=card.getChildAt(i);
            if(child instanceof Space)continue;
            child.setAlpha(0);
            if(i==0&&game==null){child.setScaleX(.78f);child.setScaleY(.78f);}
            ObjectAnimator a=ObjectAnimator.ofPropertyValuesHolder(child,PropertyValuesHolder.ofFloat(View.ALPHA,1),
                PropertyValuesHolder.ofFloat(View.SCALE_X,1),PropertyValuesHolder.ofFloat(View.SCALE_Y,1));
            a.setStartDelay(ms(i==0?30:i<headerCount?60:90));a.setDuration(ms(155));a.start();
        }
    }
    void styleGrip(){
        GradientDrawable mark=round(dark?0xc0ffffff:0xfaffffff,3);
        mark.setStroke(Math.max(1,dp(1)/2),dark?0x38ffffff:0x509387b2);
        grip.setBackground(mark);
    }
    void stylePanel(boolean glass){
        if(game!=null){game.apply();return;}
        int density=glass?transparency:Math.min(8,transparency);
        // Keep labels readable even over the opposite extreme of wallpaper brightness.
        int contrast=Math.max(0,density-10);
        int pole=dark?0xffffff:0;
        muted=Motion.tint(dark?0xc7c2dc:0x5e5672,pole,contrast*2,255);
        blue=Motion.tint(accent==0?themeColor:accent,pole,contrast,255);
        GradientDrawable surface=Visuals.glass(this,corners,transparency,glass);
        surface.setCornerRadii(new float[]{dp(corners),dp(corners),dp(corners),dp(corners),0,0,0,0});
        sc.setBackground(surface);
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
        if(detailsOpen){
            if(detailMotion!=null)return true;
            int a=event.getActionMasked();
            float dx=event.getX()-detailDownX,dy=Math.abs(event.getY()-detailDownY);
            if(a==MotionEvent.ACTION_DOWN){
                detailDownX=event.getX();detailDownY=event.getY();
                detailEdge=detailDownY>=sc.getTop();
            }else if(a==MotionEvent.ACTION_MOVE&&detailEdge){
                if(dy>dp(10)&&dy>Math.abs(dx)||event.getPointerCount()!=1)detailEdge=false;
                else if(dx>dp(10)&&dx>dy*1.5f){
                    detailEdge=false;detailDragging=true;
                    MotionEvent cancel=MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
                    scroll.setVisibility(View.VISIBLE);
                }
            }else if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL)detailEdge=false;
            if(detailDragging){
                if(a==MotionEvent.ACTION_MOVE)
                    positionDetails(1-Math.max(0,Math.min(1,(dx-dp(10))/Math.max(1f,sc.getWidth()))));
                if(a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_UP){
                    detailDragging=false;
                    slideDetails(a==MotionEvent.ACTION_UP&&dx>Math.min(dp(84),sc.getWidth()*.25f)?0:1);
                }
                return true;
            }
            return super.dispatchTouchEvent(event);
        }
        if(!swipe||busy||entering||reviewing||autoPending||headerCount==0&&!summary||rebound!=null)return super.dispatchTouchEvent(event);
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            if(velocity==null)velocity=VelocityTracker.obtain();
            velocity.clear();velocity.addMovement(event);
            downY=event.getY();downX=event.getX();
            Rect bounds=new Rect();sc.getGlobalVisibleRect(bounds);
            tracking=bounds.contains((int)event.getRawX(),(int)event.getRawY())&&!scroll.canScrollVertically(-1);
            if(modePanel!=null&&modePanel.getGlobalVisibleRect(bounds)&&bounds.contains((int)event.getRawX(),(int)event.getRawY()))tracking=false;
        }
        if(!tracking)return super.dispatchTouchEvent(event);
        velocity.addMovement(event);
        float dy=event.getY()-downY;
        int slop=ViewConfiguration.get(this).getScaledTouchSlop();
        if(!dragging&&action==MotionEvent.ACTION_MOVE){
            if((dy< -slop&&scroll.canScrollVertically(1))||Math.abs(event.getX()-downX)>slop||event.getPointerCount()!=1)tracking=false;
            else if(Math.abs(dy)>slop){
                dragging=true;
                MotionEvent cancel=MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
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
        if(modeMotion!=null){modeMotion.removeAllListeners();modeMotion.cancel();modeMotion=null;}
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
        files=newPackages();
        try(InputStream in=getContentResolver().openInputStream(uri)){files.read(in);}
        PackageManager pm=getPackageManager();
        apk=files.parts.get(0);
        info=pm.getPackageArchiveInfo(apk.getPath(),PackageManager.GET_SIGNATURES|PackageManager.GET_PERMISSIONS);
        if(info==null||info.signatures==null)throw new IOException("无法解析基础 APK，请检查签名或补齐分包");
        deletable=canRemove();
        info.applicationInfo.sourceDir=info.applicationInfo.publicSourceDir=apk.getPath();
        if(files.parts.size()>1){
            String[] splits=new String[files.parts.size()-1];
            for(int i=0;i<splits.length;i++)splits[i]=files.parts.get(i+1).getPath();
            info.applicationInfo.splitSourceDirs=info.applicationInfo.splitPublicSourceDirs=splits;
        }
        name=info.applicationInfo.loadLabel(pm).toString().replaceAll("[\\p{C}]","").trim();
        icon=info.applicationInfo.loadIcon(pm);
        if(GameStyle.detect(info.packageName,name)==GameStyle.NONE&&prefs.getBoolean("accent",true)){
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
        int height=scroll.getHeight();
        int top=card.getChildAt(headerCount).getTop()-card.getChildAt(0).getTop();
        scroll.scrollTo(0,0);
        card.removeViews(headerCount,card.getChildCount()-headerCount);
        LinearLayout panel=box(false);
        int footer=game==null?66:70;
        panel.setMinimumHeight(Math.max(dp(92),height-top-dp(footer)));

        panel.setClipChildren(false);
        card.setClipChildren(false);
        track=new Visuals.Track(this,game);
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
        gap(card,footer);
        status.setAlpha(0);
        status.animate().alpha(1).setDuration(ms(145)).start();
        sc.post(()->scroll.fullScroll(View.FOCUS_DOWN));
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
        TextView ok=null;
        if(next!=null){
            bar.addView(new Space(this),dp(10),1);
            ok=label(right,17,0xffffffff,true);ok.setBackground(round(primary(),23));action(ok,next);
            bar.addView(ok,new LinearLayout.LayoutParams(0,-1,game==null?1:1.45f));
        }
        if(game!=null)game.actions(cancel,ok);
        card.addView(bar,-1,dp(game==null?58:62));
    }
    void stopFold(){
        if(modeMotion!=null){
            modeMotion.removeAllListeners();modeMotion.cancel();modeMotion=null;
        }
        if(modePanel!=null){
            placeMode(1);
            card.removeView(modePanel);modePanel=null;
        }
        modeExpanded=false;modeReveal=0;awaitingCollapse=false;
    }
    void toggleModes(){
        if(busy||closing||change==null||awaitingCollapse||detailsOpen)return;
        if(modePanel!=null){animateMode(!modeExpanded,null);return;}
        stopResize();feedback(0);
        LinearLayout panel=box(false);
        panel.setPadding(dp(18),0,dp(18),0);
        TextView caption=label("安装方式   ·   "+(mode().equals("自动")?"自动选择最高可用权限":"当前手动选择"),12,muted,false);
        caption.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);panel.addView(caption,-1,dp(26));
        ChoicePopup.PermissionSlider slider=new ChoicePopup.PermissionSlider(this,
            Math.max(0,java.util.Arrays.asList(ChoicePopup.METHODS).indexOf(mode())),selected->{
                String choice=ChoicePopup.METHODS[selected];
                retryRoute=null;prefs.edit().putString("mode",choice).apply();
                route=selectedRoute();change.setText(route+"  ⌃");
                caption.setText("安装方式   ·   "+(choice.equals("自动")?"自动选择最高可用权限":"当前选择 "+choice));
            });
        panel.addView(slider,-1,dp(80));
        modePanel=panel;modeExpanded=true;modeReveal=0;
        card.addView(panel,card.indexOfChild((View)change.getParent())+1,new LinearLayout.LayoutParams(-1,dp(106)));
        panel.setAlpha(0);
        panel.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
            public boolean onPreDraw(){
                sc.getViewTreeObserver().removeOnPreDrawListener(this);
                if(modePanel==panel&&modeExpanded&&modeMotion==null){placeMode(0);animateMode(true,null);}
                return true;
            }
        });
    }
    final Rect modeClip=new Rect();
    void placeMode(float fraction){
        modeReveal=fraction;
        int h=modePanel.getHeight(),index=card.indexOfChild(modePanel);
        int top=Motion.foldTop(h,scroll.getHeight(),card.getHeight());
        int overflow=Math.max(0,card.getHeight()-scroll.getHeight()-h);
        int shift=top+Math.max(0,scroll.getScrollY()-overflow);
        int above=Math.round(shift*(1-fraction)),below=above-Math.round(h*(1-fraction));
        topClip=Math.round(top*(1-fraction));
        grip.setTranslationY(topClip);sc.invalidateOutline();
        for(int i=0;i<card.getChildCount();i++){
            if(i!=index)card.getChildAt(i).setTranslationY(i<index?above:below);
        }
        modeClip.set(0,above,modePanel.getWidth(),Math.max(above,h+below));
        modePanel.setClipBounds(fraction==1?null:modeClip);
        modePanel.setAlpha(Motion.phase(fraction,.12f,.85f));
    }
    void animateMode(boolean expand,Runnable next){
        if(modeMotion!=null){modeMotion.removeAllListeners();modeMotion.cancel();}
        modeExpanded=expand;
        awaitingCollapse=next!=null;
        change.setText(route+(expand?"  ⌃":"  ﹀"));
        float target=expand?1:0;
        modeMotion=ValueAnimator.ofFloat(modeReveal,target);
        modeMotion.setInterpolator(new PathInterpolator(.2f,.72f,.24f,1));
        modeMotion.setDuration(ValueAnimator.areAnimatorsEnabled()?ms(Math.round((expand?230:195)*Math.abs(target-modeReveal))):0);
        modeMotion.addUpdateListener(a->placeMode((float)a.getAnimatedValue()));
        modeMotion.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator a){
                modeMotion=null;
                if(expand)return;
                stopFold();
                if(next!=null){
                    awaitingCollapse=true;
                    sc.postOnAnimation(()->{
                        awaitingCollapse=false;
                        if(!closing&&!isFinishing()&&!isDestroyed()&&hasWindowFocus())next.run();
                    });
                }
            }
        });
        modeMotion.start();
    }
    void openDetails(boolean conflict){
        if(detailsOpen||closing||busy)return;
        String[] ps=info.requestedPermissions;
        StringBuilder details=new StringBuilder();
        details.append("应用包名\n").append(info.packageName).append("\n\n版本\n");
        if(old!=null)details.append(old.versionName).append("  →  ");
        details.append(info.versionName).append("  ·  版本代码 ").append(version(info));
        details.append("\n\nAndroid 兼容性\n最低 Android ").append(info.applicationInfo.minSdkVersion)
            .append("  ·  目标 Android ").append(info.applicationInfo.targetSdkVersion);
        details.append("\n\n安装包校验\n签名 ").append(old==null?"已读取":"已对比")
            .append(conflict?"  ·  与当前安装版不一致":"").append("\nSHA-256  ").append(hex(files.digest));
        if(old!=null)details.append("\n\n权限变化\n新增 ")
            .append(Packages.added(old.requestedPermissions,ps).size()).append(" 项  ·  移除 ")
            .append(Packages.added(ps,old.requestedPermissions).size()).append(" 项");
        if(ps!=null&&ps.length>0)details.append("\n\n声明权限\n")
            .append(String.join("\n",ps).replace("android.permission.",""));
        if(files.indexed)details.append("\n\nAPKS  ·  为本机选取了 ").append(files.parts.size()).append(" 个 APK");
        if(files.parts.size()>1)details.append("\n\n分包权限和签名预检以基础 APK 为准，最终由 Android 校验。");
        LinearLayout page=box(false);page.setGravity(Gravity.TOP);page.setPadding(dp(20),0,dp(20),dp(12));
        LinearLayout top=box(true);TextView back=label("‹",32,blue,false);
        back.setContentDescription("返回安装确认");action(back,this::closeDetails);top.addView(back,dp(42),dp(48));
        TextView title=label("安装详情",20,ink,true);title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        top.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));page.addView(top,-1,dp(48));gap(page,8);
        if(game!=null)game.details(page,top);
        ScrollView body=new ScrollView(this);
        TextView text=label(details.toString(),14,muted,false);text.setGravity(Gravity.START);
        text.setLineSpacing(dp(5),1);text.setTextIsSelectable(true);body.addView(text,-1,-2);
        page.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        detailsPage=page;detailsOpen=true;tracking=false;
        sc.addView(page);positionDetails(0);
        scroll.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        slideDetails(1);
    }
    void positionDetails(float fraction){
        detailFraction=fraction;
        int offset=Math.round(sc.getWidth()*fraction);
        scroll.setTranslationX(-offset);
        detailsPage.setTranslationX(sc.getWidth()-offset);
    }
    void slideDetails(float target){
        if(detailMotion!=null){detailMotion.removeAllListeners();detailMotion.cancel();}
        detailDragging=false;detailEdge=false;leavingDetails=target==0;
        scroll.setVisibility(View.VISIBLE);
        detailMotion=ValueAnimator.ofFloat(detailFraction,target);
        detailMotion.setDuration(ValueAnimator.areAnimatorsEnabled()?ms(Math.round(235*Math.abs(target-detailFraction))):0);
        detailMotion.setInterpolator(new PathInterpolator(.2f,.72f,.22f,1));
        detailMotion.addUpdateListener(a->positionDetails((float)a.getAnimatedValue()));
        detailMotion.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator a){
                detailMotion=null;
                if(target==1){scroll.setVisibility(View.INVISIBLE);return;}
                sc.removeView(detailsPage);detailsPage=null;
                scroll.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
                detailsOpen=detailEdge=leavingDetails=false;
            }
        });
        detailMotion.start();
    }
    String hex(byte[] bytes){
        StringBuilder out=new StringBuilder();
        for(byte b:bytes)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return out.toString();
    }
    void closeDetails(){
        if(detailsOpen&&!leavingDetails)slideDetails(0);
    }
    void toggleDetails(boolean conflict){
        if(modePanel!=null)animateMode(false,()->openDetails(conflict));
        else openDetails(conflict);
    }
    void styleDeleteBox(CheckBox box){
        box.setButtonTintList(new android.content.res.ColorStateList(
            new int[][]{{android.R.attr.state_checked},{}},new int[]{blue,muted}));
        box.setTextColor(muted);
    }
    TextView metaLine(LinearLayout meta,String value,int sp,int color,boolean bold){
        TextView line=label(value,sp,color,bold);line.setGravity(Gravity.START);
        if(meta.getChildCount()>0)line.setPadding(0,dp(2),0,0);
        meta.addView(line,-1,-2);return line;
    }
    LinearLayout standardHeader(){
        FrameLayout image=new FrameLayout(this);image.setClipChildren(false);card.setClipChildren(false);
        halo=new Visuals.Halo(this,colors);
        image.addView(halo,new FrameLayout.LayoutParams(dp(144),dp(94),Gravity.CENTER));
        ImageView im=new ImageView(this);im.setImageDrawable(icon);
        LinearLayout header=box(true);
        header.setPadding(dp(20),0,dp(18),dp(6));header.setClipChildren(false);
        image.addView(im,new FrameLayout.LayoutParams(dp(56),dp(56),Gravity.CENTER));
        header.addView(image,dp(56),dp(56));header.addView(new Space(this),dp(16),1);
        LinearLayout meta=box(false);meta.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        header.addView(meta,new LinearLayout.LayoutParams(0,-2,1));card.addView(header,-1,-2);
        return meta;
    }
    void confirm(){
        stopFold();change=null;deleteBox=null;autoPending=false;
        route=retryRoute==null?selectedRoute():retryRoute;
        card.removeAllViews();
        int style=GameStyle.detect(info.packageName,name);
        if(style!=GameStyle.NONE&&game==null){
            game=new GamePanel(this,style);
            game.apply();layoutPanel();
        }
        LinearLayout meta=game==null?standardHeader():game.header();
        metaLine(meta,name,19,ink,true);
        if(game!=null||!minimal||batch.seen.size()>1)metaLine(meta,info.packageName,12,muted,false);
        String type=old==null?"安装":version(info)>version(old)?"更新":version(info)==version(old)?"重新安装":"降级";
        String ver=(old==null?"":old.versionName+" → ")+info.versionName;
        Visuals.roll(metaLine(meta,ver,14,ink,true),old==null?"":String.valueOf(old.versionName),String.valueOf(info.versionName),speed);
        if(!minimal){
            String abi=files.abis.isEmpty()?"":"  ·  "+String.join(" / ",files.abis);
            String details=(previousSize>0?size(previousSize)+" → ":"")+size(files.total)+abi+(files.indexed?"  ·  APKS 已选 "+files.parts.size()+" 个":files.parts.size()>1?"  ·  "+files.parts.size()+" 个 APK":"");
            Visuals.roll(metaLine(meta,details,12,muted,false),previousSize==0?"":size(previousSize),size(files.total),speed);
        }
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
        if(game!=null)game.prompt(prompt,block);
        prompt.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout tabs=box(true);
        if(!block){
            change=label(route+"  ﹀",14,blue,false);
            action(change,this::toggleModes);
            tabs.addView(change,new LinearLayout.LayoutParams(0,-1,1));
        }
        more=label("查看详情  ›",14,blue,false);
        action(more,()->toggleDetails(conflict));
        tabs.addView(more,new LinearLayout.LayoutParams(0,-1,1));
        if(game!=null)game.controls(tabs);
        else card.addView(tabs,-1,dp(44));
        if(!block){
            deleteBox=new CheckBox(this);deleteBox.setText(deletable?"安装成功后删除原文件":"来源只读 · 保留原文件");
            styleDeleteBox(deleteBox);deleteBox.setTextSize(13);deleteBox.setEnabled(deletable);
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
        if(busy||closing||awaitingCollapse||detailsOpen)return;
        if(modePanel!=null){animateMode(false,this::startInstall);return;}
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
                final String lockedRoute=route;
                if(!lockedRoute.equals(route))throw new IOException("安装方式已改变，请重新确认");
                if(lockedRoute.equals("系统"))systemInstall();
                else{
                    Bridge.submit(this,files,lockedRoute.equals("Root"),this::progress);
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
            card.removeViewAt(card.getChildCount()-1);
            if(batch.seen.size()>1){
                buttons("关闭","继续队列",this::advance);return;
            }
            int delay=prefs.getInt("delay",0);
            seconds=Packages.autoClose(code,delay,retained)?delay:0;
            buttons("完成","打开",i==null?null:()->{launch(i);finish();});
            reveal(card.getChildAt(card.getChildCount()-1));
            sc.post(()->scroll.fullScroll(View.FOCUS_DOWN));
            };
            if(landed)showActions.run();
        });
    }
    void systemInstall()throws Exception{
        PackageInstaller pi=getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(info.packageName);p.setSize(files.total);
        if(Build.VERSION.SDK_INT>=34)p.setInstallerPackageName(getPackageName());
        if(Build.VERSION.SDK_INT>=31)p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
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
        reveal(card);sc.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }
    void retry(){
        if(busy||closing)return;
        retryDigest=headerCount>0&&files!=null?files.digest:null;
        if(retryDigest!=null)retryRoute=route;
        if(files!=null)files.clear();
        files=null;name=null;old=info=null;previousSize=0;deleteBox=null;
        submitted=deletable=removeSource=false;percent=-1;headerCount=0;
        resetPanel();scroll.scrollTo(0,0);readItem();
    }
    protected void onDestroy(){
        if(entry!=null)entry.cancel();
        if(detailMotion!=null){detailMotion.removeAllListeners();detailMotion.cancel();}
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
