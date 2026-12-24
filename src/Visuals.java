package app.plume.install;
import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

final class Visuals {
    static int[] palette(Drawable icon,boolean dark,int fallback){
        Rect previous=icon.copyBounds();
        try{
            Bitmap map=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888);
            icon.setBounds(0,0,32,32);icon.draw(new Canvas(map));
            float[] hsv=new float[3],votes=new float[24];
            for(int x=0;x<32;x++)for(int y=0;y<32;y++){
                int pixel=map.getPixel(x,y);
                if(Color.alpha(pixel)<160)continue;
                Color.colorToHSV(pixel,hsv);
                if(hsv[1]>.18f&&hsv[2]>.22f)votes[Math.round(hsv[0]/15)%24]+=hsv[1]*hsv[2];
            }
            int best=0;
            for(int i=1;i<24;i++)if(votes[i]>votes[best])best=i;
            if(votes[best]<8)return new int[]{fallback,fallback};
            int second=best;
            for(int i=0;i<24;i++){
                int d=Math.abs(i-best);
                if(d>=3&&d<=21&&(second==best||votes[i]>votes[second]))second=i;
            }
            int light=Color.HSVToColor(new float[]{best*15,.75f,.98f});
            int other=Color.HSVToColor(new float[]{votes[second]>3?second*15:best*15,.55f,.95f});
            hsv[0]=best*15;hsv[1]=dark?.42f:.67f;hsv[2]=dark?1f:.68f;
            int color=Color.HSVToColor(hsv);
            while(!dark&&Color.luminance(color)>.134f){hsv[2]-=.025f;color=Color.HSVToColor(hsv);}
            return new int[]{color,light,other};
        }catch(RuntimeException ex){return new int[]{fallback,fallback};}
        finally{icon.setBounds(previous);}
    }
    static android.graphics.drawable.GradientDrawable glass(UI h,int corners,int transparency,boolean blur){
        int a=Motion.alpha(blur?Math.min(h.dark?24:36,transparency):Math.min(8,transparency));
        int base=h.paper;
        int weight=h.dark?10:22;
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{
                Motion.tint(base,h.blue,weight/3,Math.min(255,a+18)),Motion.tint(base,h.blue,weight,a)});
        d.setCornerRadius(h.dp(corners));d.setStroke(Math.max(1,h.dp(1)/2),h.dark?0x44ffffff:0xdfffffff);
        return d;
    }
    static final class Halo extends View{
        final Paint left=new Paint(Paint.ANTI_ALIAS_FLAG),right=new Paint(Paint.ANTI_ALIAS_FLAG);
        final float radius;
        final UI h;
        Halo(UI host,int[] colors){
            super(host);h=host;radius=h.dp(47);
            int a=colors==null?h.blue:colors[1],b=colors==null?h.blue:colors[colors.length-1];
            left.setShader(soft(a));
            right.setShader(soft(b));
            setAlpha(.32f);
        }
        Shader soft(int color){
            int center=Color.argb(30,Color.red(color),Color.green(color),Color.blue(color));
            int middle=Color.argb(10,Color.red(color),Color.green(color),Color.blue(color));
            return new RadialGradient(0,0,radius,new int[]{center,middle,Color.TRANSPARENT},
                new float[]{0,.58f,1},Shader.TileMode.CLAMP);
        }
        android.animation.ObjectAnimator pulse;
        void breathe(){
            if(!ValueAnimator.areAnimatorsEnabled())return;
            pulse=android.animation.ObjectAnimator.ofFloat(this,"alpha",.32f,.58f,.32f);
            pulse.setRepeatCount(-1);pulse.setDuration(1900);pulse.start();
        }
        void fade(){if(pulse!=null)pulse.cancel();animate().alpha(0).setDuration(Motion.duration(265,h.prefs.getInt("speed",1))).start();}
        protected void onDetachedFromWindow(){if(pulse!=null)pulse.cancel();super.onDetachedFromWindow();}
        protected void onDraw(Canvas c){
            c.translate(getWidth()/2f-h.dp(21),getHeight()/2f);
            c.drawCircle(0,0,radius,left);c.translate(h.dp(42),0);c.drawCircle(0,0,radius,right);
        }
    }
    static void digits(Canvas c,Paint p,String old,String next,float x,float y,float t){
        float w=p.measureText("0"),height=p.getTextSize()*1.25f;
        int n=next.length();
        for(int i=0;i<n;i++){
            int j=old.length()-n+i;
            float cx=x+(i-(n-1)*.5f)*w;
            if(t<1&&(j<0||old.charAt(j)!=next.charAt(i))){
                c.save();c.clipRect(cx-w*.51f,y+p.ascent(),cx+w*.51f,y+p.descent());
                if(j>=0)c.drawText(old,j,j+1,cx,y-height*t,p);
                c.drawText(next,i,i+1,cx,y+height*(1-t),p);c.restore();
            }else c.drawText(next,i,i+1,cx,y,p);
        }
    }
    // Roll only numeral positions whose matching place changed.
    static void roll(android.widget.TextView label,String before,String after,int speed){
        if(!ValueAnimator.areAnimatorsEnabled()||before.equals(after)||after.length()>64)return;
        String full=label.getText().toString();
        int index=full.lastIndexOf(after);
        if(index<0)return;
        android.text.SpannableString display=new android.text.SpannableString(full);
        ValueAnimator animation=ValueAnimator.ofFloat(0,1);animation.setDuration(Motion.duration(205,speed));
        animation.setStartDelay(Motion.duration(45,speed));
        int j=before.length()-1;
        for(int i=after.length()-1;i>=0;i--){
            if(!Character.isDigit(after.charAt(i)))continue;
            while(j>=0&&!Character.isDigit(before.charAt(j)))j--;
            char previous=j<0?' ':before.charAt(j--);
            if(after.charAt(i)==previous)continue;
            display.setSpan(new android.text.style.ReplacementSpan(){
                public int getSize(Paint paint,CharSequence s,int start,int end,Paint.FontMetricsInt m){
                    return (int)Math.ceil(paint.measureText(s,start,end));
                }
                public void draw(Canvas c,CharSequence s,int start,int end,float x,int top,int y,int bottom,Paint p){
                    float t=animation.getAnimatedFraction(),step=p.descent()-p.ascent();
                    c.save();c.clipRect(x,y+p.ascent(),x+p.measureText(s,start,end)+1,y+p.descent());
                    if(t<1)c.drawText(String.valueOf(previous),x,y-step*t,p);
                    c.drawText(s,start,end,x,y+step*(1-t),p);c.restore();
                }
            },index+i,index+i+1,0);
        }
        label.setText(display);
        animation.addUpdateListener(a->label.invalidate());
        animation.start();
    }
    static final class Timer extends View {
        final Sheet host;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final long length,end;
        int last=-1;
        Timer(Sheet h,int seconds){
            super(h);host=h;length=seconds*1000L;end=SystemClock.elapsedRealtime()+length;
            p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setStrokeCap(Paint.Cap.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        protected void onDraw(Canvas c){
            long left=Math.max(0,end-SystemClock.elapsedRealtime());
            int number=Motion.seconds(left);
            float mid=getWidth()/2f,r=mid*.88f;
            p.setStrokeWidth(mid*.13f);p.setStyle(Paint.Style.STROKE);
            p.setColor(host.rule);c.drawCircle(mid,mid,r,p);
            p.setColor(host.blue);
            c.drawArc(mid-r,mid-r,mid+r,mid+r,-90,360*Motion.fraction(left,length),false,p);
            p.setStyle(Paint.Style.FILL);p.setTextSize(mid);
            float t=left>length-1000||!ValueAnimator.areAnimatorsEnabled()?1:Motion.fraction(number*1000L-left,host.ms(155));
            digits(c,p,""+(number+1),""+number,mid,mid-(p.ascent()+p.descent())/2,t);
            if(number!=last){
                last=number;((View)getParent()).setContentDescription("完成，"+number+" 秒后自动关闭");
            }
            if(left>0&&!host.closing)postInvalidateOnAnimation();
        }
    }
    static final class Track extends View {
        final UI h;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        float opening,finish;
        int amount=-1;
        final boolean animate=ValueAnimator.areAnimatorsEnabled();
        final long start=SystemClock.uptimeMillis();
        float success=-1;
        ValueAnimator transition;
        final int speed;
        float from;
        long changed;
        int shown,prior;
        long rolled;
        final Paint text=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint glow=new Paint(Paint.ANTI_ALIAS_FLAG);
        final GamePanel game;
        final Path fill=new Path();
        final String[] numbers=new String[101];
        Track(UI host){this(host,null);}
        Track(UI host,GamePanel panel){super(host);h=host;speed=h.prefs.getInt("speed",1);
            game=panel;
            for(int i=0;i<=100;i++)numbers[i]=Integer.toString(i);
            text.setTextSize(h.dp(14));text.setTypeface(Typeface.DEFAULT_BOLD);text.setTextAlign(Paint.Align.CENTER);
            glow.setShader(new RadialGradient(0,0,h.dp(24),0x70ffffff,0x00ffffff,Shader.TileMode.CLAMP));
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
        int ms(int n){return Motion.duration(n,speed);}
        float value(long now){return animate?from+(amount-from)*Motion.fraction(now-changed,ms(100)):amount;}
        void update(int n){
            long now=SystemClock.uptimeMillis();
            from=amount<0?0:value(now);amount=n;changed=now;invalidate();
        }
        void complete(android.widget.TextView label,String message,float targetY,float labelY,Runnable done){
            label.animate().cancel();
            float initial=getTranslationY(),opacity=label.getAlpha();
            transition=ValueAnimator.ofFloat(0,1);
            transition.setDuration(animate?ms(Motion.SUCCESS_MS):0);
            transition.setInterpolator(new android.view.animation.LinearInterpolator());
            transition.addUpdateListener(a->{
                float t=(float)a.getAnimatedValue();
                if(success<.28f&&t>=.28f)label.setText(message);
                success=t;
                setTranslationY(initial+(targetY-initial)*Motion.travel(t));
                if(t<.28f)label.setAlpha(opacity*(1-Motion.phase(t,0,.24f)));
                else{
                    float fade=Motion.caption(t);
                    label.setTranslationY(labelY+h.dp(5)*(1-fade));
                    label.setAlpha(fade);
                }
                invalidate();
            });
            transition.addListener(new android.animation.AnimatorListenerAdapter(){
                public void onAnimationEnd(android.animation.Animator a){done.run();}
            });
            transition.start();
        }
        protected void onDetachedFromWindow(){
            if(transition!=null){transition.removeAllListeners();transition.cancel();}
            super.onDetachedFromWindow();
        }
        protected void onDraw(Canvas c){
            long now=SystemClock.uptimeMillis();
            opening=animate&&success<0?1-Motion.phase(Motion.fraction(now-start,ms(165)),0,1):0;
            finish=Motion.shrink(success);
            float w=getWidth(),y=getHeight()/2f,mid=w/2;
            float half=(w/2-h.dp(16))*(1-finish)+h.dp(16)*finish;
            if(success>=0){
                // One silhouette for the entire morph. Never underpaint the tick with the track.
                float radius=Motion.successRadius(half,h.dp(24),h.dp(16),finish);
                float corner=game==null?radius:Math.min(radius,h.dp(5)+h.dp(19)*finish);
                p.setStyle(Paint.Style.FILL);p.setColor(0xff158254);
                c.drawRoundRect(mid-half,y-radius,mid+half,y+radius,corner,corner,p);
                if(finish>.48f)drawTick(c,mid,y);
                return;
            }
            float radius=h.dp(24)+h.dp(2)*opening;
            float corner=game==null?radius:h.dp(5);
            int progressColor=game==null?h.primary():game.accent;
            p.setStyle(Paint.Style.FILL);p.setColor(h.rule);
            float split=opening*h.dp(5);
            if(opening>0){
                c.drawRoundRect(mid-half,y-radius,mid-split,y+radius,corner,corner,p);
                p.setColor(progressColor);
                c.drawRoundRect(mid+split,y-radius,mid+half,y+radius,corner,corner,p);
                p.setColor(h.rule);
            }
            p.setAlpha(Math.round(255*(1-opening)));
            c.drawRoundRect(mid-half,y-radius,mid+half,y+radius,corner,corner,p);
            path.rewind();path.addRoundRect(mid-half,y-radius,mid+half,y+radius,corner,corner,Path.Direction.CW);
            c.save();c.clipPath(path);
            float v=Math.min(100,Math.max(0,value(now)));
            float edge=mid-half+2*half*v/100;
            p.setColor(progressColor);p.setAlpha(Math.round(255*(1-opening)));
            if(amount<0){
                edge=mid+half*.66f*(float)Math.sin((now-start)*.004);
                c.drawRoundRect(edge-half*.33f,y-radius,edge+half*.33f,y+radius,corner,corner,p);
            }else{
                float left=mid-half;
                float cap=Motion.fillRadius(edge-left,radius);
                fill.rewind();
                if(cap>0){
                    float r=Math.min(cap,corner),height=game==null?cap:radius;
                    fill.addRoundRect(left,y-height,edge,y+height,r,r,Path.Direction.CW);
                    c.drawPath(fill,p);
                }
                if(cap>0&&v<100){
                    glow.setAlpha(Math.round(145*(1-opening)*Math.min(1,cap/radius)*Math.min(1,(100-v)/6)));
                    c.save();c.clipPath(fill);c.translate(edge-cap*.42f,y);
                    c.drawCircle(0,0,h.dp(24),glow);c.restore();
                }
                if(Math.round(v)!=shown&&now-rolled>=ms(75)){prior=shown;shown=Math.round(v);rolled=now;}
                for(int i=0;i<2;i++){
                    if(i==0&&cap==0)continue;
                    c.save();
                    if(i==0)c.clipPath(fill);
                    else if(cap>0)c.clipOutPath(fill);
                    text.setColor(i==0?(game==null?Color.WHITE:0xff101820):h.ink);
                    text.setAlpha(Math.round(255*(1-opening)));
                    float baseline=y-(text.ascent()+text.descent())/2;
                    digits(c,text,numbers[prior],numbers[shown],mid-h.dp(6),baseline,animate?Motion.fraction(now-rolled,ms(72)):1);
                    c.drawText("%",mid-h.dp(6)+text.measureText(numbers[shown])/2+h.dp(8),baseline,text);
                    c.restore();
                }
            }
            c.restore();
            if(animate&&(opening>0||amount<0||now-changed<ms(270)))postInvalidateOnAnimation();
        }
        private void drawTick(Canvas c,float mid,float y){
            float t=Math.min(1,(finish-.48f)*2);
            p.setStyle(Paint.Style.STROKE);p.setColor(Color.WHITE);p.setStrokeWidth(h.dp(2));path.rewind();
            path.moveTo(mid-h.dp(7),y);
            float f=Math.min(1,t*3);path.lineTo(mid-h.dp(7)+h.dp(5)*f,y+h.dp(5)*f);
            if(t>1f/3){f=(t-1f/3)*1.5f;path.lineTo(mid-h.dp(2)+h.dp(9)*f,y+h.dp(5)-h.dp(10)*f);}
            c.drawPath(path,p);
        }
    }
}
