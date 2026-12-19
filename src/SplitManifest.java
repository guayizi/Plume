package app.plume.install;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

// Read only the root manifest attributes. PackageManager still verifies the signed APK.
final class SplitManifest {
    final ByteBuffer b;
    int pool,end;
    String pkg,split="";
    int version,major;
    SplitManifest(ZipFile z)throws IOException{
        ZipEntry e=z.getEntry("AndroidManifest.xml");
        if(e==null||e.getSize()>8388608)throw new IOException("清单缺失或过大");
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        try(InputStream in=z.getInputStream(e)){Packages.transfer(in,data,8388608,null);}
        b=ByteBuffer.wrap(data.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
        try{
            if(u16(0)!=3)throw new IOException("清单不是 Android 二进制 XML");
            for(int p=u16(2);p<=b.limit()-8;){
                int type=u16(p),size=b.getInt(p+4);
                if(size<8||size>b.limit()-p)break;
                if(type==1){pool=p;end=p+size;}
                if(type==258){
                    int root=p+u16(p+2);
                    if(!"manifest".equals(str(b.getInt(root+4))))break;
                    int attr=root+u16(root+8),width=u16(root+10);
                    if(width<20)break;
                    for(int i=0;i<u16(root+12);i++,attr+=width){
                        String key=str(b.getInt(attr+4));
                        int value=b.getInt(attr+16);
                        if(key.equals("package"))pkg=str(value);
                        if(key.equals("split"))split=str(value);
                        if(key.equals("versionCode"))version=value;
                        if(key.equals("versionCodeMajor"))major=value;
                    }
                    if(pkg!=null&&!pkg.isEmpty())return;
                    break;
                }
                p+=size;
            }
        }catch(IndexOutOfBoundsException ignored){}
        throw new IOException("无法解析分包清单");
    }
    int u16(int p){return b.getShort(p)&65535;}
    String str(int i)throws IOException{
        if(pool==0||i<0||i>=b.getInt(pool+8)||i>b.limit()/4)throw new IOException("分包清单索引异常");
        int pos=pool+b.getInt(pool+20)+b.getInt(pool+u16(pool+2)+4*i);
        boolean utf8=(b.getInt(pool+16)&256)!=0;
        int len;
        if(utf8){
            pos+=(b.get(pos)&128)==0?1:2;
            len=b.get(pos++)&255;
            if(len>=128)len=((len&127)<<8)|(b.get(pos++)&255);
        }else{
            len=u16(pos);pos+=2;
            if(len>=32768)throw new IOException("清单文本过长");
            len*=2;
        }
        if(pos<pool||pos>end-len)throw new IOException("清单长度异常");
        return new String(b.array(),pos,len,utf8?StandardCharsets.UTF_8:StandardCharsets.UTF_16LE);
    }
    static void sort(List<File> files)throws IOException{
        String identity=null;
        int base=-1;
        Set<String> names=new HashSet<>();
        for(int i=0;i<files.size();i++)try(ZipFile zip=new ZipFile(files.get(i))){
            SplitManifest part=new SplitManifest(zip);
            String key=part.pkg+"#"+part.major+"#"+part.version;
            if(identity!=null&&!identity.equals(key))throw new IOException("分包的包名或版本不一致");
            identity=key;
            if(!names.add(part.split))throw new IOException("包含重复分包或多套 APK，请选择适用于本机的单套分包");
            if(part.split.isEmpty())base=i;
        }
        if(base<0)throw new IOException("缺少基础 APK，请选择完整分包");
        Collections.swap(files,base,0);
    }
}
