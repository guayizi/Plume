package app.plume.install;

import java.io.*;
import java.util.*;
import java.util.zip.*;

final class Batch<T> {
    final ArrayDeque<T> waiting=new ArrayDeque<>();
    final Set<T> seen=new HashSet<>();
    final Map<T,byte[]> approved=new HashMap<>();
    final List<String> results=new ArrayList<>();
    String route;
    int successes;
    boolean add(T key){
        if(key==null||!seen.add(key))return false;
        waiting.add(key);return true;
    }
    boolean matches(T key,byte[] digest,String method){
        return method.equals(route)&&digest!=null&&Arrays.equals(approved.get(key),digest);
    }
    void record(String name,boolean ok){
        results.add((ok?"✓  ":"－  ")+name);
        if(ok)successes++;
    }
    static String category(long installed,long candidate){
        return installed<0?"未安装":installed>candidate?"旧版本":installed==candidate?"已安装":"可更新";
    }
    static void export(File[] files,OutputStream output)throws IOException{
        if(output==null)throw new IOException("无法写入所选位置");
        try(OutputStream out=new BufferedOutputStream(output)){
            if(files.length==1){
                copy(files[0],out);
            }else try(ZipOutputStream zip=new ZipOutputStream(out)){
                zip.setLevel(0);
                for(int i=0;i<files.length;i++){
                    zip.putNextEntry(new ZipEntry(i==0?"base.apk":"split"+i+".apk"));
                    copy(files[i],zip);
                    zip.closeEntry();
                }
            }
        }
    }
    static void copy(File file,OutputStream out)throws IOException{
        try(InputStream in=new FileInputStream(file)){
            long size=file.length();
            if(size==0||Packages.transfer(in,out,size,null)!=size)throw new IOException("安装文件读取不完整");
        }
    }
}
