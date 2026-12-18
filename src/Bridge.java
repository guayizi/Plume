package app.plume.install;

import android.content.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;

public final class Bridge extends Binder {
    static final String TOKEN="app.plume.install.privileged";
    public Bridge(){}
    protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
        if(code==16777115){System.exit(0);return true;}
        if(code==2){
            in.enforceInterface(TOKEN);
            int profile=in.readInt();
            long identity=Binder.clearCallingIdentity();
            try{
                String result=Defaults.bind(profile);
                out.writeNoException();out.writeString(result);
            }catch(Throwable e){out.writeException(new IllegalStateException(e.toString()));}
            finally{Binder.restoreCallingIdentity(identity);}
            return true;
        }
        if(code!=1)return super.onTransact(code,in,out,flags);
        in.enforceInterface(TOKEN);
        int user=in.readInt();
        long bytes=in.readLong();
        try(InputStream src=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.CREATOR.createFromParcel(in))){
            String result=install(src,bytes,user);
            out.writeNoException();
            out.writeString(result);
        }catch(Exception e){out.writeException(new IllegalStateException(e.toString()));}
        return true;
    }
    static boolean granted(){
        try{return Shizuku.pingBinder() && Shizuku.checkSelfPermission()==0;}
        catch(Exception e){return false;}
    }
    static String run(String[] args,InputStream src)throws Exception{
        java.lang.Process p=new ProcessBuilder(args).redirectErrorStream(true).start();
        FutureTask<String> reader=new FutureTask<>(()->{
            BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()));
            StringBuilder b=new StringBuilder();
            for(String line;(line=r.readLine())!=null;)if(b.length()<4096)b.append(line).append('\n');
            return b.toString().trim();
        });
        new Thread(reader).start();
        try{
            IOException writeError=null;
            try(OutputStream os=p.getOutputStream()){if(src!=null)copy(src,os);}
            catch(IOException e){writeError=e;}
            if(!p.waitFor(150,TimeUnit.SECONDS))throw new IOException("操作超时，请检查安装状态");
            String s=reader.get(5,TimeUnit.SECONDS);
            if(p.exitValue()!=0)throw new IOException(s.isEmpty()?"授权或安装失败，退出码 "+p.exitValue():s);
            if(writeError!=null&&src!=null)throw new IOException(s.isEmpty()?writeError.getMessage():s);
            return s;
        }finally{p.destroy();}
    }
    static void copy(InputStream src,OutputStream dst)throws IOException{
        byte[] buf=new byte[131072];
        for(int n;(n=src.read(buf))!=-1;)dst.write(buf,0,n);
    }
    static String install(InputStream src,long bytes,int user)throws Exception{
        if(user<0||bytes<=0)throw new IOException("安装参数无效");
        String s=run(new String[]{"/system/bin/pm","install","-r","--user",String.valueOf(user),"-S",String.valueOf(bytes)},src);
        if(!s.endsWith("Success"))throw new IOException(s);
        return s;
    }
    static void submit(Context c,File f,boolean root)throws Exception{
        int user=android.os.Process.myUid()/100000;
        if(root){
            String result=run(new String[]{"su","-c",RootCommand.script(f.getAbsolutePath(),user)},null);
            if(!result.endsWith("Success"))throw new IOException(result.isEmpty()?"系统没有返回安装结果":result);
            return;
        }
        service(c,f,user);
    }
    static String service(Context c,File f,int user)throws Exception{
        if(!granted())throw new IOException("请在轻羽首页授权 Shizuku");
        ArrayBlockingQueue<IBinder> queue=new ArrayBlockingQueue<>(1);
        ServiceConnection conn=new ServiceConnection(){
            public void onServiceConnected(ComponentName n,IBinder b){queue.offer(b);}
            public void onServiceDisconnected(ComponentName n){}
        };
        Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName(c,Bridge.class))
            .daemon(false).processNameSuffix("installer").version(4);
        Shizuku.bindUserService(args,conn);
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try(ParcelFileDescriptor fd=f==null?null:ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY)){
            IBinder binder=queue.poll(20,TimeUnit.SECONDS);
            if(binder==null)throw new IOException("Shizuku 服务连接超时");
            in.writeInterfaceToken(TOKEN);
            in.writeInt(user);
            if(f==null){
                if(!binder.transact(2,in,out,0))throw new IOException("绑定服务不可用");
                out.readException();
                return out.readString();
            }
            in.writeLong(f.length());
            fd.writeToParcel(in,0);
            if(!binder.transact(1,in,out,0))throw new IOException("服务不可用");
            out.readException();
            return out.readString();
        }finally{
            in.recycle();out.recycle();
            try{Shizuku.unbindUserService(args,conn,false);}catch(Exception ignored){}
        }
    }
}
