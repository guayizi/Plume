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
        ink=dark?0xfff7f7fb:0xff181923;
        muted=dark?0xffacacb6:0xff686973;
        paper=dark?0xff202023:Color.WHITE;
        bg=dark?0xff0b0b0d:0xfff2f2f7;
        blue=dark?0xff52abff:0xff0069de;
        rule=dark?0xff414145:0xffdedee5;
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
        v.setForeground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x220078ff),null,round(Color.WHITE,14)));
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
