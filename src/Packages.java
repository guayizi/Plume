package app.plume.install;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.security.*;

final class Packages {
    static final long LIMIT=2147483648L;
    final List<File> parts=new ArrayList<>();
    final Set<String> abis=new LinkedHashSet<>();
    final File source;
    final Apks device;
    boolean indexed;
    byte[] digest;
    long total;
    static boolean supportedName(String name){
        return name!=null&&name.toLowerCase(Locale.ROOT).matches(".*\\.(apk|apks|apkm|xapk|apk\\.1)$");
    }
    Packages(File dir,Apks device)throws IOException{
        source=File.createTempFile("plume-", ".apk",dir);this.device=device;
    }
    void read(InputStream input)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(OutputStream out=new DigestOutputStream(new FileOutputStream(source),hash)){
            transfer(input,out,LIMIT,null);
        }
        digest=hash.digest();
        try(ZipFile z=new ZipFile(source)){
            if(z.getEntry("AndroidManifest.xml")!=null){
                parts.add(source);total=source.length();
            }else{
                if(z.size()>4096)throw new IOException("压缩包条目过多");
                ZipEntry toc=z.getEntry("toc.pb");
                indexed=toc!=null;
                Set<String> selected=indexed?device.select(z,toc):null;
                Set<String> seen=new HashSet<>();
                Enumeration<? extends ZipEntry> entries=z.entries();
                while(entries.hasMoreElements()){
                    ZipEntry e=entries.nextElement();
                    String name=e.getName().toLowerCase(Locale.ROOT);
                    if(name.endsWith(".obb"))throw new IOException("此 XAPK 包含 OBB 数据，请使用原发行渠道安装");
                    if(e.isDirectory()||!name.endsWith(".apk"))continue;
                    if(!seen.add(e.getName()))throw new IOException("压缩包内有重复的 APK 路径");
                    if(indexed&&!selected.contains(e.getName()))continue;
                    if(parts.size()>=96)throw new IOException("分包数量超过 96");
                    if(e.getSize()>LIMIT-total)throw new IOException("解压后超过 2 GB");
                    File f=File.createTempFile("plume-part-", ".apk",source.getParentFile());
                    parts.add(f);
                    try(InputStream in=z.getInputStream(e);OutputStream out=new FileOutputStream(f)){
                        total+=transfer(in,out,LIMIT-total,null);
                    }
                }
                if(indexed&&parts.size()!=selected.size())throw Apks.invalid();
            }
        }
        if(parts.isEmpty())throw new IOException("未找到 APK，请选择未加密的 APK、APK.1、APKS、APKM 或 XAPK");
        SplitManifest.sort(parts);
        for(File f:parts)try(ZipFile zip=new ZipFile(f)){
            if(zip.getEntry("AndroidManifest.xml")==null)throw new IOException("分包缺少 AndroidManifest.xml");
            Enumeration<? extends ZipEntry> it=zip.entries();
            while(it.hasMoreElements()){
                String path=it.nextElement().getName();
                if(path.startsWith("lib/")&&path.endsWith(".so")){
                    int i=path.indexOf('/',4);
                    if(i>4&&i<32)abis.add(path.substring(4,i));
                }
            }
        }
    }
    interface Progress { void send(long value)throws IOException; }
    static boolean mayRemove(int code,boolean checked,boolean writable){
        return code==0&&checked&&writable;
    }
    static boolean autoClose(int code,int delay,boolean retained){
        return code==0&&delay>0&&!retained;
    }
    static long transfer(InputStream in,OutputStream out,long max,Progress progress)throws IOException{
        if(in==null)throw new IOException("文件无法读取");
        byte[] buf=new byte[131072];
        long count=0;
        for(int n;(n=in.read(buf))!=-1;){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("已取消");
            count+=n;
            if(count>max)throw new IOException("安装包过大或长度不符");
            out.write(buf,0,n);
            if(progress!=null)progress.send(count);
        }
        return count;
    }
    boolean same(InputStream in)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(DigestInputStream data=new DigestInputStream(in,hash)){
            byte[] b=new byte[131072];long n=0;
            for(int r;(r=data.read(b))!=-1;)if((n+=r)>LIMIT)return false;
        }
        return MessageDigest.isEqual(digest,hash.digest());
    }
    void clear(){
        for(File f:parts)if(!f.equals(source))f.delete();
        source.delete();
    }
    static Set<String> added(String[] before,String[] after){
        Set<String> result=new TreeSet<>();
        if(after!=null)Collections.addAll(result,after);
        if(before!=null)result.removeAll(Arrays.asList(before));
        return result;
    }
    static String reason(String message,int code){
        String s=String.valueOf(message).toUpperCase(Locale.ROOT);
        if(code==3||s.contains("USER_CANCEL"))return "安装已取消，原文件已保留。";
        if(code==6||s.contains("STORAGE")||s.contains("ENOSPC")||s.contains("NO SPACE"))return "存储空间不足，请清理空间并为解压留出余量。";
        if(s.contains("DOWNGRADE"))return "版本低于已安装版本，请下载更高版本。";
        if(s.contains("SIGNATURE")||s.contains("UPDATE_INCOMPATIBLE")||s.contains("CERTIFICATE"))return "签名异常或与已安装应用不一致，请从原发行渠道下载。";
        if(s.contains("ABI"))return "处理器架构不匹配，请选择适合本机的分包或通用版。";
        if(s.contains("SPLIT"))return "分包缺失、重复或不匹配，请下载同版本的完整分包。";
        if(s.contains("OLDER_SDK"))return "当前 Android 版本过低，请选择兼容版本。";
        if(s.contains("UNKNOWN OPTION"))return "系统不支持该安装参数，请尝试系统安装。";
        if(code==2||s.contains("RESTRICTED")||s.contains("BLOCKED"))return "系统限制了安装，请检查安装来源授权和设备策略。";
        if(code==5)return "与已有应用冲突，请检查包名、版本和签名。";
        if(code==7)return "设备不兼容，请核对 Android 版本和处理器架构。";
        if(code==4||s.contains("INVALID_APK")||s.contains("ZIP")||s.contains("PARSE_FAILED"))return "安装包格式异常，请重新下载完整、未加密的安装包。";
        if(s.contains("PERMISSION DENIED")||s.contains("ERROR=13")||s.contains("ERROR=2")||s.contains("SECURITYEXCEPTION"))return "无法获得所需权限，请检查文件访问权限或安装方式授权。";
        if(s.contains("TIMEOUT")||s.contains("超时"))return "安装等待超时，请先确认应用是否已经安装。";
        return "操作未完成，请检查下方原因和所选安装方式。";
    }
}
