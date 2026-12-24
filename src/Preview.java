package app.plume.install;

import android.animation.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.*;
import android.widget.*;

final class Preview extends FrameLayout {
    final Home h;
    final View scene;
    final LinearLayout panel;
    final TextView text;
    final FrameLayout slot;
    final Visuals.Halo light;
    ValueAnimator sample;
    Preview(Home host){
        super(host);h=host;
        setBackground(h.round(h.paper,22));setClipToOutline(true);
        scene=new View(h){
            final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
            protected void onDraw(Canvas c){
                long now=android.os.SystemClock.uptimeMillis();
                float phase=android.animation.ValueAnimator.areAnimatorsEnabled()?(now%5200L)/5200f:0f;
                float wave=(float)Math.sin(phase*6.2831853f);
                brush.setColor(h.blue);brush.setAlpha(44);
                float drift=(float)Math.cos(phase*6.2831853f);
                c.drawCircle(getWidth()*(.2f+.035f*wave),getHeight()*(.06f+.04f*drift),h.dp(82),brush);
                brush.setColor(h.dark?0xff977bff:0xffc881ea);brush.setAlpha(38);
                c.drawCircle(getWidth()*(.86f-.025f*wave),getHeight()*(.97f-.03f*drift),h.dp(96),brush);
                brush.setColor(h.blue);brush.setAlpha(85);
                for(int i=0;i<3;i++){
                    float x=getWidth()*(.18f+i*.32f+.055f*(float)Math.sin(phase*6.2831853f+i));
                    c.drawCircle(x,getHeight()*(.24f+i*.24f),h.dp(2+i%2),brush);
                }
                if(android.animation.ValueAnimator.areAnimatorsEnabled()&&isAttachedToWindow())postInvalidateOnAnimation();
            }
        };
        scene.setAlpha(.55f);addView(scene,-1,-1);
        panel=h.box(false);panel.setClipChildren(false);
        LayoutParams lp=new LayoutParams(-1,-2,Gravity.CENTER);lp.setMargins(h.dp(26),0,h.dp(26),0);addView(panel,lp);
        h.gap(panel,14);
        FrameLayout image=new FrameLayout(h);image.setClipChildren(false);
        light=new Visuals.Halo(h,null);
        image.addView(light,new LayoutParams(h.dp(144),h.dp(94),Gravity.CENTER));
        ImageView icon=new ImageView(h);icon.setImageDrawable(h.getApplicationInfo().loadIcon(h.getPackageManager()));
        image.addView(icon,new LayoutParams(h.dp(44),h.dp(44),Gravity.CENTER));
        panel.addView(image,-1,h.dp(44));h.gap(panel,8);
        text=h.label("轻羽  ·  安装器预览",16,h.ink,true);panel.addView(text);
        slot=new FrameLayout(h);slot.setClipChildren(false);panel.addView(slot,-1,h.dp(60));
        rest();refresh();h.action(this,this::play);
    }
    void rest(){
        slot.removeAllViews();slot.addView(h.label("点按模拟安装",15,h.blue,true),-1,-1);
        text.setText("轻羽");light.setAlpha(.32f);
    }
    void refresh(){
        int blur=h.prefs.getInt("blur",18);
        setBackground(Visuals.glass(h,h.prefs.getInt("corners",30),h.prefs.getInt("glass",27),blur>0));
        panel.setBackground(Visuals.glass(h,h.prefs.getInt("corners",30),h.prefs.getInt("glass",27),blur>0));
        if(Build.VERSION.SDK_INT>=31){
            float radius=h.dp(blur);
            scene.setRenderEffect(blur==0?null:RenderEffect.createBlurEffect(radius,radius,Shader.TileMode.CLAMP));
        }else scene.setAlpha(.7f-blur*.018f);
    }
    void play(){
        if(sample!=null)return;
        Visuals.Track track=new Visuals.Track(h);slot.removeAllViews();slot.addView(track,-1,-1);
        int speed=h.prefs.getInt("speed",1);
        text.setText("正在安装");light.breathe();
        sample=ValueAnimator.ofInt(0,100);sample.setDuration(Motion.duration(1350,speed));
        sample.addUpdateListener(a->track.update((Integer)a.getAnimatedValue()));
        sample.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator a){
                light.fade();
                track.complete(text,"安装完成",-h.dp(33),h.dp(36),()->{
                    postDelayed(()->{text.setTranslationY(0);rest();sample=null;},950);
                });
            }
        });sample.start();
    }
    protected void onDetachedFromWindow(){
        if(sample!=null){sample.removeAllListeners();sample.cancel();}
        super.onDetachedFromWindow();
    }
}
