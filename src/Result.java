package app.plume.install;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;
public class Result extends Activity {
    protected void onCreate(android.os.Bundle b){
        super.onCreate(b);
        Intent i=getIntent();
        int status=i.getIntExtra(PackageInstaller.EXTRA_STATUS,1);
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
            Intent confirm=i.getParcelableExtra(Intent.EXTRA_INTENT);
            if(confirm!=null){
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
                try{startActivity(confirm);}catch(Exception e){
                    Toast.makeText(this,"系统安装确认界面无法打开，请重试或改用 Root / Shizuku",Toast.LENGTH_LONG).show();
                }
            }
        }else{
            Sheet sheet=Sheet.pending.remove(i.getIntExtra("session",-1));
            String reason=i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            if(sheet!=null){
                new Thread(()->sheet.completed(status,reason)).start();
                finish();return;
            }
            String s=status==0?"安装成功":status==3?"已取消":"安装失败";
            UI.log(this,s+" · 系统   "+i.getStringExtra("pkg"));
            Toast.makeText(this,status==0?s:Packages.reason(reason,status),Toast.LENGTH_LONG).show();
        }
        finish();
    }
}
