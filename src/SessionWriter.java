package app.plume.install;
import java.io.*;
import java.util.regex.*;

final class SessionWriter {
    interface Runner { String run(String args,InputStream input)throws Exception; }
    static String success(String result)throws IOException{
        if(!result.matches("(?s).*\\bSuccess(?:$|:.*)"))throw new IOException(result);
        return result;
    }
    static void write(int user,long[] sizes,InputStream[] sources,Runner runner,Packages.Progress progress)throws Exception{
        if(user<0||sizes.length==0||sizes.length>96||sizes.length!=sources.length)throw new IOException("分包参数无效");
        long total=0;
        for(long n:sizes){
            if(n<=0||n>Packages.LIMIT-total)throw new IOException("分包大小无效");
            total+=n;
        }
        String result=runner.run("install-create -r --user "+user+" -S "+total,null);
        Matcher m=Pattern.compile("Success.*?\\[(\\d+)\\]").matcher(result);
        if(!m.find())throw new IOException(result);
        String id=m.group(1);
        boolean done=false;
        try{
            long offset=0;
            for(int i=0;i<sizes.length;i++){
                final long start=offset;
                final long limit=sizes[i];
                class Meter extends FilterInputStream {
                    long written;
                    Meter(InputStream in){super(in);}
                    public int read(byte[] b,int off,int len)throws IOException{
                        int n=super.read(b,off,len);
                        if(n>0){written+=n;progress.send(start+written);}
                        return n;
                    }
                }
                Meter input=new Meter(sources[i]);
                String file=i==0?"base.apk":"part"+i+".apk";
                success(runner.run("install-write -S "+limit+" "+id+" "+file+" -",input));
                if(input.written!=limit)throw new IOException("分包写入不完整");
                offset+=limit;
            }
            progress.send(-1);
            success(runner.run("install-commit "+id,null));
            done=true;
        }finally{
            if(!done)try{runner.run("install-abandon "+id,null);}catch(Exception ignored){}
        }
    }
}
