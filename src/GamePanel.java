package app.plume.install;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

/** Presentation of one game item. The Sheet still owns the install session and navigation. */
final class GamePanel {
    private final Sheet h;
    final boolean industrial;
    final int surface,ink,muted,accent,plate,divider,link,warning,radius;

    GamePanel(Sheet host,int game){
        h=host;
        industrial=game==GameStyle.ENDFIELD;
        surface=industrial?0xfff1f2ec:0xff101b25;
        ink=industrial?0xff191919:0xfff4faff;
        muted=industrial?0xff515653:0xffafc4d1;
        accent=industrial?0xfffffa00:0xff18d1ff;
        plate=industrial?0xffffffff:0xff1b2d3b;
        divider=industrial?0xffd5d8d2:0xff304554;
        link=industrial?ink:accent;
        warning=industrial?0xffa4201b:0xffff9992;
        radius=industrial?18:12;
    }
    void apply(){
        h.ink=ink;h.muted=muted;h.blue=link;h.rule=divider;h.paper=surface;
        h.sc.setBackground(h.round(surface,radius));
        h.grip.setBackground(h.round(industrial?0xff656965:0xffafc9d8,2));
    }
    GradientDrawable outlined(int fill,int border,int r){
        GradientDrawable shape=h.round(fill,r);
        shape.setStroke(Math.max(1,h.dp(1)),border);
        return shape;
    }
    void inset(View view,int vertical){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(h.dp(16),h.dp(vertical),h.dp(16),0);
        h.card.addView(view,lp);
    }
    LinearLayout header(){
        h.card.addView(new Scene(h,industrial),-1,-2);
        LinearLayout row=h.box(true);
        row.setPadding(h.dp(14),h.dp(14),h.dp(14),h.dp(14));
        row.setBackground(outlined(plate,divider,industrial?10:4));
        ImageView image=new ImageView(h);
        image.setImageDrawable(h.icon);
        LinearLayout meta=h.box(false);
        meta.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        if(!industrial)row.addView(image,h.dp(54),h.dp(54));
        meta.setPadding(industrial?0:h.dp(14),0,industrial?h.dp(14):0,0);
        row.addView(meta,new LinearLayout.LayoutParams(0,-2,1));
        if(industrial)row.addView(image,h.dp(54),h.dp(54));
        inset(row,14);
        h.gap(h.card,10);
        return meta;
    }
    void prompt(TextView text,boolean blocked){
        text.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        text.setPadding(h.dp(20),h.dp(4),h.dp(16),h.dp(8));
        text.setTextColor(blocked?warning:ink);
    }
    void controls(LinearLayout tabs){
        tabs.setBackground(outlined(plate,divider,industrial?10:4));
        if(tabs.getChildCount()==2){
            View rule=new View(h);rule.setBackgroundColor(divider);
            tabs.addView(rule,1,new LinearLayout.LayoutParams(h.dp(1),h.dp(20)));
        }
        tabs.setMinimumHeight(h.dp(48));
        inset(tabs,2);
    }
    void actions(LinearLayout cancel,TextView ok){
        cancel.setBackground(outlined(plate,divider,industrial?24:4));
        if(ok!=null){
            ok.setBackground(h.round(accent,industrial?24:4));
            ok.setTextColor(0xff101820);
        }
    }
    void details(LinearLayout page,LinearLayout top){
        top.setBackground(h.round(plate,industrial?10:4));
        View stripe=new View(h);stripe.setBackgroundColor(accent);
        page.addView(stripe,-1,h.dp(3));
        h.gap(page,8);
    }

    /** Fixed coordinates are shared by the illustration and its moving overlays. */
    static final class Scene extends View {
        private final boolean industrial;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Typeface condensed=Typeface.create("sans-serif-condensed",Typeface.BOLD);
        private final LinearGradient scan=new LinearGradient(-42,0,0,0,0x0018d1ff,0x5718d1ff,Shader.TileMode.CLAMP);
        private final int period;
        private boolean visible;
        Scene(Sheet host,boolean end){
            super(host);
            industrial=end;
            period=host.ms(end?3600:4800);
            setBackgroundResource(end?R.drawable.talos:R.drawable.terra);
            setContentDescription(end?"终末地工业 · 塔卫二":"罗德岛 · 泰拉");
        }
        @Override protected void onMeasure(int w,int h){
            int width=MeasureSpec.getSize(w);
            setMeasuredDimension(width,Math.round(width*136f/360));
        }
        @Override public void onVisibilityAggregated(boolean show){
            super.onVisibilityAggregated(show);visible=show;
            if(show)invalidate();
        }
        @Override protected void onDraw(Canvas c){
            c.save();
            c.scale(getWidth()/360f,getHeight()/136f);
            boolean animate=visible&&ValueAnimator.areAnimatorsEnabled();
            float t=animate?GameStyle.phase(SystemClock.uptimeMillis(),period):.37f;
            if(industrial)factory(c,t);else ship(c,t);
            c.restore();
            if(animate)postInvalidateOnAnimation();
        }
        void text(Canvas c,String value,float x,float y,float size,Typeface face,int color,float spacing){
            paint.setColor(color);paint.setTextSize(size);paint.setTypeface(face);paint.setLetterSpacing(spacing);
            c.drawText(value,x,y,paint);
        }
        void ship(Canvas c,float t){
            int cyan=0xff18d1ff;
            c.save();
            c.clipRect(148,0,360,136);
            c.translate(145+260*t,0);
            paint.setShader(scan);paint.setColor(Color.WHITE);
            c.drawRect(-42,0,0,136,paint);paint.setShader(null);
            paint.setColor(0x907af1ff);
            paint.setAlpha(Math.round(144*Motion.phase(t,0,.12f)*(1-Motion.phase(t,.72f,.83f))));
            c.drawRect(-.7f,0,0,136,paint);
            c.restore();
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.35f);
            paint.setColor(0xff93f2ff);
            for(int i=0;i<3;i++)c.drawArc(214,7,334,127,(360*t+i*120)%360,24,false,paint);
            paint.setStyle(Paint.Style.FILL);
            float pulse=(float)(.5+.5*Math.cos(t*6*Math.PI));
            paint.setColor(0xffabffff);c.drawCircle(278,12,1.15f,paint);
            paint.setAlpha((int)(85*pulse));c.drawCircle(278,12,4,paint);
            paint.setColor(cyan);c.drawRect(20,21,26,27,paint);
            text(c,"PRTS   /   TERRA",33,28,10,Typeface.MONOSPACE,cyan,.08f);
            text(c,"罗德岛",19,69,32,Typeface.DEFAULT_BOLD,Color.WHITE,.08f);
            text(c,"RHODES ISLAND",21,88,13,condensed,0xffc1dae8,.16f);
            paint.setColor(cyan);c.drawRect(20,112,68,114,paint);
            paint.setColor(0x5587c7d7);c.drawRect(68,112,138,114,paint);
            for(int i=0;i<3;i++){
                paint.setColor(cyan);paint.setAlpha(120+(int)(125*Math.cos((t*2-i/3f)*Math.PI*2)*.95f));
                c.drawRect(144+5*i,111,146+5*i,115,paint);
            }
        }
        void factory(Canvas c,float t){
            int black=0xff191919,yellow=0xfffffa00;
            c.save();c.clipRect(157,82,360,98);
            for(int i=0;i<5;i++){
                float u=102+56*(t+i);
                int alpha=(int)(255*Math.min(1,Math.max(0,(u-158)/32)));
                paint.setColor(black);paint.setAlpha(alpha);c.drawRect(u,87,u+16,97,paint);
                paint.setColor(yellow);paint.setAlpha(alpha);c.drawRect(u+1,88,u+15,96,paint);
                paint.setColor(black);paint.setAlpha(alpha);c.drawRect(u+4,88,u+6,96,paint);
            }
            c.restore();
            for(int i=0;i<4;i++){
                paint.setColor(yellow);
                paint.setAlpha(145+(int)(110*Math.cos(Math.PI*2*(t-i*.25f))));
                c.drawRect(287,67+i*4,291,68.5f+i*4,paint);
            }
            paint.setColor(black);c.drawRect(20,16,113,33,paint);
            text(c,"TALOS-II  /  AIC",26,28,9,Typeface.MONOSPACE,yellow,.005f);
            text(c,"终末地工业",18,69,28,Typeface.DEFAULT_BOLD,black,.01f);
            text(c,"ENDFIELD INDUSTRIES",20,88,12,condensed,black,.06f);
            paint.setColor(yellow);c.drawRect(20,108,124,116,paint);
            c.save();c.clipRect(20,108,124,116);
            paint.setColor(black);paint.setStrokeWidth(4);
            for(int i=14;i<133;i+=10)c.drawLine(i,117,i+7,107,paint);
            c.restore();
        }
    }
}
