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
        if(prefs.contains("theme")){
            SharedPreferences.Editor edit=prefs.edit();
            int previous=prefs.getInt("theme",6);
            if(previous>=0&&previous<6){
                migratePreset(edit,"blur",new int[]{15,23,18,0,13,0}[previous],18);
                migratePreset(edit,"glass",new int[]{12,32,22,0,22,0}[previous],27);
                migratePreset(edit,"corners",new int[]{26,31,26,23,27,18}[previous],30);
            }
            edit.remove("theme").apply();
        }
        palette();
    }
    void migratePreset(SharedPreferences.Editor edit,String key,int oldValue,int value){
        if(prefs.getInt(key,-1)==oldValue)edit.putInt(key,value);
    }
    Packages newPackages()throws java.io.IOException{
        android.content.res.Configuration config=getResources().getConfiguration();
        java.util.Set<String> languages=new java.util.HashSet<>();
        for(int i=0;i<config.getLocales().size();i++)languages.add(config.getLocales().get(i).getLanguage());
        return new Packages(getCacheDir(),new Apks(Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS,
            getResources().getDisplayMetrics().densityDpi,languages));
    }
    void palette(){
        dark=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)
            ==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        ink=dark?0xfff5f2ff:0xff211c32;
        muted=dark?0xffc7c2dc:0xff5e5672;
        paper=dark?0xff211e31:0xffffffff;
        bg=dark?0xff100f1a:0xfff3f0fa;
        blue=dark?0xffc3afff:0xff643bd1;
        rule=dark?0xff403950:0xffe4def2;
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
    void chooseMode(View anchor,Runnable refresh){
        ChoicePopup.permission(this,anchor,mode(),route->refresh.run());
    }
    static synchronized void log(Context c,String entry){
        SharedPreferences p=c.getSharedPreferences("plume",0);
        String s=android.text.format.DateFormat.format("MM/dd HH:mm",System.currentTimeMillis())+"   "+entry;
        String[] old=p.getString("history","").split("\n");
        for(int i=0;i<Math.min(49,old.length);i++)if(!old[i].isEmpty())s+="\n"+old[i];
        p.edit().putString("history",s).apply();
    }
}
