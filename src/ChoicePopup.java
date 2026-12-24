package app.plume.install;

import android.animation.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

final class ChoicePopup {
    static void show(UI host,View anchor,String[] names,int selected,java.util.function.IntConsumer done){
        LinearLayout panel=host.box(false);panel.setPadding(host.dp(10),host.dp(9),host.dp(10),host.dp(9));
        panel.setBackground(Visuals.glass(host,23,30,host.prefs.getInt("blur",18)>0));
        int width=Math.min(host.dp(380),host.getResources().getDisplayMetrics().widthPixels-host.dp(28));
        PopupWindow popup=new PopupWindow(panel,width,-2,true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);popup.setElevation(host.dp(18));
        for(int i=0;i<names.length;i++){
            final int index=i;
            TextView row=host.label((i==selected?"●   ":"○   ")+names[i],15,i==selected?host.blue:host.ink,i==selected);
            row.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);row.setPadding(host.dp(14),0,host.dp(14),0);
            if(i==selected)row.setBackground(host.round(Motion.tint(host.paper,host.blue,12,255),14));
            host.action(row,()->{if(popup.isShowing())popup.dismiss();done.accept(index);});
            panel.addView(row,-1,host.dp(44));
        }
        popup.setOnDismissListener(()->panel.animate().cancel());
        popup.showAsDropDown(anchor,(anchor.getWidth()-width)/2,host.dp(5));
        panel.setAlpha(0);panel.setScaleX(.97f);panel.setScaleY(.97f);
        panel.animate().alpha(1).scaleX(1).scaleY(1)
            .setInterpolator(new android.view.animation.DecelerateInterpolator())
            .setDuration(Motion.duration(145,host.prefs.getInt("speed",1))).start();
    }
    static String[] METHODS={"自动","系统","Shizuku","Root"};
    static final class PermissionSlider extends View{
        final UI host;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        int choice;
        float display;
        final Path track=new Path();
        final Matrix shift=new Matrix();
        final LinearGradient[] gradients=new LinearGradient[4];
        static final int[][] COLORS={
            {0xff427fe8,0xffa05de0,0xff36b7c4,0xffe8aa4e,0xff427fe8},
            {0xff858593,0xff858593},
            {0xff58358f,0xff9153ce,0xffbc91ee,0xff58358f},
            {0xff306ddd,0xff6355db,0xffa348cb,0xff306ddd}
        };
        ValueAnimator motion;
        java.util.function.IntConsumer changed;
        PermissionSlider(UI h,int initial,java.util.function.IntConsumer listener){
            super(h);host=h;choice=Math.max(0,Math.min(3,initial));display=choice;changed=listener;
            setMinimumHeight(h.dp(75));
            setContentDescription("安装权限："+METHODS[choice]);
            setFocusable(true);
            setWillNotDraw(false);
        }
        float x(float i){return Motion.stopX(getWidth(),host.dp(23),i);}
        int hit(float px){return Math.max(0,Math.min(3,Math.round((px-x(0))*3f/Math.max(1,x(3)-x(0)))));}
        protected void onSizeChanged(int w,int h,int oldW,int oldH){
            int y=host.dp(23),r=host.dp(11);
            track.rewind();
            track.addRoundRect(0,y-r,w,y+r,r,r,Path.Direction.CW);
            for(int i=0;i<4;i++)gradients[i]=new LinearGradient(0,y,Math.max(1,w),y,COLORS[i],null,Shader.TileMode.REPEAT);
        }
        protected void onDraw(Canvas c){
            super.onDraw(c);
            float left=0,right=getWidth(),y=host.dp(23),hx=x(display);
            boolean moving=choice!=1&&ValueAnimator.areAnimatorsEnabled();
            float flow=moving?(SystemClock.uptimeMillis()%3200L)/3200f:0;
            c.save();c.clipPath(track);paint.setStyle(Paint.Style.FILL);
            shift.setTranslate(right*flow,0);
            gradients[choice].setLocalMatrix(shift);
            paint.setShader(gradients[choice]);paint.setAlpha(255);
            c.drawPath(track,paint);paint.setShader(null);
            if(choice==3){
                float density=getResources().getDisplayMetrics().density;
                for(int i=0;i<13;i++){
                    float f=((i/13f+flow)%1f),sx=left+f*(right-left);
                    float sy=y+((i*7%5)-2)*2.2f*density,star=(i%4==0?1.35f:.8f)*density;
                    paint.setColor(i%3==0?0xfff0ecff:0xffd8eaff);
                    paint.setAlpha((int)(135+100*(.5f+.5f*(float)Math.sin(flow*6.283f+i))));
                    if(i%4==0){paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(.65f*density);
                        c.drawLine(sx-star*1.7f,sy,sx+star*1.7f,sy,paint);c.drawLine(sx,sy-star*1.7f,sx,sy+star*1.7f,paint);
                    }else{paint.setStyle(Paint.Style.FILL);c.drawCircle(sx,sy,star,paint);}
                }
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xdfffffff);
            for(int i=0;i<4;i++)c.drawCircle(x(i),y,host.dp(2),paint);
            paint.setColor(Color.WHITE);c.drawCircle(hx,y,host.dp(8),paint);
            paint.setColor(COLORS[choice][0]);c.drawCircle(hx,y,host.dp(3),paint);
            c.restore();
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(Math.min(12*getResources().getDisplayMetrics().scaledDensity,host.dp(16)));
            for(int i=0;i<4;i++){
                paint.setTypeface(i==choice?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
                paint.setColor(i==choice?host.ink:host.muted);
                float pad=paint.measureText(METHODS[i])/2+1;
                c.drawText(METHODS[i],Math.max(pad,Math.min(getWidth()-pad,x(i))),host.dp(59),paint);
            }
            if(moving&&isShown())postInvalidateOnAnimation();
        }
        protected void onDetachedFromWindow(){
            if(motion!=null)motion.cancel();
            super.onDetachedFromWindow();
        }
        void select(int n){
            n=Math.max(0,Math.min(3,n));if(choice==n)return;
            choice=n;setContentDescription("安装权限："+METHODS[n]);
            if(motion!=null)motion.cancel();
            motion=ValueAnimator.ofFloat(display,n);motion.setDuration(ValueAnimator.areAnimatorsEnabled()?Motion.duration(245,host.prefs.getInt("speed",1)):0);
            motion.setInterpolator(new android.view.animation.PathInterpolator(.18f,.76f,.22f,1));
            motion.addUpdateListener(a->{display=(float)a.getAnimatedValue();invalidate();});
            changed.accept(choice);
            motion.start();if(host.prefs.getBoolean("haptic",true))performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
        public boolean onTouchEvent(android.view.MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){getParent().requestDisallowInterceptTouchEvent(true);return true;}
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE){select(hit(e.getX()));return true;}
            if(e.getActionMasked()==MotionEvent.ACTION_UP){select(hit(e.getX()));performClick();return true;}
            if(e.getActionMasked()==MotionEvent.ACTION_CANCEL){return true;}return true;
        }
        public boolean performClick(){super.performClick();return true;}
    }
    static void permission(UI host,View anchor,String current,java.util.function.Consumer<String> done){
        int index=java.util.Arrays.asList(METHODS).indexOf(current);
        LinearLayout panel=host.box(false);panel.setPadding(host.dp(18),host.dp(14),host.dp(18),host.dp(12));
        panel.setBackground(Visuals.glass(host,24,30,host.prefs.getInt("blur",18)>0));
        TextView heading=host.label("安装权限",16,host.ink,true);heading.setGravity(Gravity.START);
        panel.addView(heading,-1,host.dp(30));
        TextView hint=host.label("自动会选择当前可用的最高权限",12,host.muted,false);hint.setGravity(Gravity.START);
        panel.addView(hint,-1,host.dp(25));
        PermissionSlider slider=new PermissionSlider(host,index,n->{
            String value=METHODS[n];host.prefs.edit().putString("mode",value).apply();done.accept(value);
            hint.setText(value.equals("Root")&&!host.prefs.getBoolean("root",false)?"Root 需要设备已 Root 并授权":"当前选择："+value);
        });
        panel.addView(slider,-1,host.dp(78));
        int width=Math.min(host.dp(420),host.getResources().getDisplayMetrics().widthPixels-host.dp(24));
        PopupWindow popup=new PopupWindow(panel,width,-2,true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));popup.setOutsideTouchable(true);popup.setElevation(host.dp(20));
        popup.showAsDropDown(anchor,(anchor.getWidth()-width)/2,host.dp(6));
        panel.setAlpha(0);panel.setScaleX(.96f);panel.setScaleY(.96f);
        panel.animate().alpha(1).scaleX(1).scaleY(1).setDuration(Motion.duration(175,host.prefs.getInt("speed",1))).start();
    }
}
