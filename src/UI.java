package app.plume.install;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;

abstract class UI extends Activity {
    boolean dark;
    int ink,muted,paper,bg,blue,rule;
    SharedPreferences prefs;
    static final String MIME="application/vnd.android.package-archive";
    protected void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("plume",0);
        dark=(getResources().getConfiguration().uiMode&48)==32;
        palette();
    }
    int theme;
    static final String[] themes={"晨雾","凝露","暮色","极夜","随彩","素白"};
    void palette(){
        theme=prefs.getInt("theme",4);
        dark=theme==2||theme==3||theme==4&&(getResources().getConfiguration().uiMode&48)==32;
        ink=dark?0xfff7f7fb:0xff181923;
        muted=dark?0xffc7c7cf:0xff525360;
        paper=theme==3?0xff111111:dark?0xff24232c:Color.WHITE;
        bg=new int[]{0xfff6f4f0,0xffedf5fb,0xff171720,Color.BLACK,dark?0xff0b0b0d:0xfff2f3f8,0xfffafafa}[theme];
        blue=new int[]{0xff855a38,0xff006383,0xffc5baff,0xffeeeeee,dark?0xff85c5ff:0xff005abf,0xff212121}[theme];
        rule=dark?0xff414145:0xffdedee5;
        if(!(this instanceof Sheet)){
            getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
            getWindow().getDecorView().setSystemUiVisibility(dark?0:8208);
        }
    }
    int primary(){return dark?Motion.tint(0,blue,46,255):blue;}
    long version(android.content.pm.PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    void install(java.util.Collection<android.net.Uri> uris){
        ClipData clip=null;
        for(android.net.Uri uri:uris){
            if(uri==null||!"content".equals(uri.getScheme()))continue;
            if(clip==null)clip=ClipData.newRawUri("Plume",uri);
            else clip.addItem(new ClipData.Item(uri));
        }
        if(clip==null)return;
        Intent intent=new Intent(this,Sheet.class).setDataAndType(clip.getItemAt(0).getUri(),MIME);
        intent.setClipData(clip);launch(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(horizontal?0:1);l.setGravity(Gravity.CENTER);
        return l;
    }
    GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setGravity(Gravity.CENTER);t.setIncludeFontPadding(false);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    void action(View v,Runnable click){
        v.setFilterTouchesWhenObscured(true);
        v.setOnClickListener(x->click.run());
        android.animation.StateListAnimator press=new android.animation.StateListAnimator();
        for(boolean down:new boolean[]{true,false}){
            float scale=down?.96f:1;
            android.animation.ObjectAnimator a=android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,scale),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,scale));
            a.setDuration(Motion.duration(down?75:180,prefs.getInt("speed",1)));
            if(!down)a.setInterpolator(new android.view.animation.OvershootInterpolator(1.1f));
            press.addState(down?new int[]{android.R.attr.state_pressed}:new int[0],a);
        }
        v.setStateListAnimator(press);
        v.setForeground(new RippleDrawable(android.content.res.ColorStateList.valueOf((blue&0xffffff)|0x22000000),null,round(Color.WHITE,14)));
    }
    void gap(LinearLayout l,int n){l.addView(new Space(this),1,dp(n));}
    void line(LinearLayout l){View v=new View(this);v.setBackgroundColor(rule);l.addView(v,-1,1);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void launch(Intent i){try{startActivity(i);}catch(Exception e){toast("系统不支持此操作");}}
    String mode(){return prefs.getString("mode","自动");}
    String selectedRoute(){
        String choice=mode();
        if(!"自动".equals(choice))return choice;
        return prefs.getBoolean("root",false)?"Root":Bridge.granted()?"Shizuku":"系统";
    }
    void chooseMode(Runnable refresh){
        String[] choices={"自动","Root","Shizuku","系统"};
        new android.app.AlertDialog.Builder(this,dark?4:5).setTitle("安装方式（记住选择）")
            .setSingleChoiceItems(choices,java.util.Arrays.asList(choices).indexOf(mode()),(d,i)->{
                prefs.edit().putString("mode",choices[i]).apply();d.dismiss();refresh.run();
            }).show();
    }
    static synchronized void log(Context c,String entry){
        SharedPreferences p=c.getSharedPreferences("plume",0);
        String s=android.text.format.DateFormat.format("MM/dd HH:mm",System.currentTimeMillis())+"   "+entry;
        String[] old=p.getString("history","").split("\n");
        for(int i=0;i<Math.min(49,old.length);i++)if(!old[i].isEmpty())s+="\n"+old[i];
        p.edit().putString("history",s).apply();
    }
}
