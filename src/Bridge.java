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
        int count=in.readInt();
        if(count<1||count>96)throw new SecurityException();
        IBinder callback=in.readStrongBinder();
        InputStream[] streams=new InputStream[count];
        long[] sizes=new long[count];
        try{
            for(int i=0;i<count;i++){
                sizes[i]=in.readLong();
                streams[i]=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.CREATOR.createFromParcel(in));
            }
            SessionWriter.write(user,sizes,streams,(args,src)->run(("/system/bin/pm "+args).split(" "),src),new Packages.Progress(){
                long last;
                public void send(long value){
                    if(value>=0&&value-last<131072&&last!=0)return;
                    last=value;
                    Parcel msg=Parcel.obtain();
                    try{msg.writeLong(value);callback.transact(1,msg,null,IBinder.FLAG_ONEWAY);}
                    catch(RemoteException ignored){}finally{msg.recycle();}
                }
            });
            out.writeNoException();out.writeString("Success");
        }catch(Exception e){out.writeException(new IllegalStateException(e.toString()));}
        finally{close(streams);}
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
    static void close(InputStream[] sources){
        for(InputStream src:sources)if(src!=null)try{src.close();}catch(IOException ignored){}
    }
    static void submit(Context c,Packages files,boolean root,Packages.Progress progress)throws Exception{
        int user=android.os.Process.myUid()/100000;
        if(!root){service(c,files,user,progress);return;}
        if(!"0".equals(run(new String[]{"su","-c","id -u"},null)))throw new IOException("请在 Root 管理器中授权轻羽");
        int n=files.parts.size();
        InputStream[] sources=new InputStream[n];
        long[] sizes=new long[n];
        try{
            for(int i=0;i<n;i++){
                File f=files.parts.get(i);sizes[i]=f.length();sources[i]=new FileInputStream(f);
            }
            SessionWriter.write(user,sizes,sources,(args,src)->run(new String[]{"su","-c","/system/bin/pm "+args},src),progress);
        }finally{close(sources);}
    }
    static String service(Context c,Packages files,int user,Packages.Progress progress)throws Exception{
        if(!granted())throw new IOException("请在轻羽首页授权 Shizuku");
        ArrayBlockingQueue<IBinder> queue=new ArrayBlockingQueue<>(1);
        ServiceConnection conn=new ServiceConnection(){
            public void onServiceConnected(ComponentName n,IBinder b){queue.offer(b);}
            public void onServiceDisconnected(ComponentName n){}
        };
        Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName(c,Bridge.class))
            .daemon(false).processNameSuffix("installer").version(13);
        Shizuku.bindUserService(args,conn);
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            IBinder binder=queue.poll(20,TimeUnit.SECONDS);
            if(binder==null)throw new IOException("Shizuku 服务连接超时");
            in.writeInterfaceToken(TOKEN);
            in.writeInt(user);
            if(files==null){
                if(!binder.transact(2,in,out,0))throw new IOException("绑定服务不可用");
                out.readException();
                return out.readString();
            }
            in.writeInt(files.parts.size());
            in.writeStrongBinder(new Binder(){
                protected boolean onTransact(int code,Parcel data,Parcel reply,int flags){
                    if(code!=1)return false;
                    try{progress.send(data.readLong());}catch(IOException ignored){}
                    return true;
                }
            });
            for(File file:files.parts){
                in.writeLong(file.length());
                try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)){
                    fd.writeToParcel(in,0);
                }
            }
            if(!binder.transact(1,in,out,0))throw new IOException("服务不可用");
            out.readException();
            return out.readString();
        }finally{
            in.recycle();out.recycle();
            try{Shizuku.unbindUserService(args,conn,false);}catch(Exception ignored){}
        }
    }
}
