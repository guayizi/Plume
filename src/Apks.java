package app.plume.install;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

// Read the subset of bundletool commands.proto and targeting.proto used by
// ordinary install-time APK sets. No archive paths are used as output paths.
final class Apks {
    static final String[] ABI={"","armeabi","armeabi-v7a","arm64-v8a","x86","x86_64","mips","mips64","riscv64"};
    static final int[] DPI={0,0,120,160,213,240,320,480,640};
    final int sdk,density;
    final List<String> arch;
    final Set<String> languages;
    Apks(int sdk,String[] abis,int density,Set<String> languages){
        this.sdk=sdk;arch=Arrays.asList(abis);this.density=density;this.languages=languages;
    }
    static IOException invalid(){return new IOException("APKS 索引不完整或格式异常");}
    // Prefer downscaling at intermediate densities, as Android resource matching does.
    boolean betterDensity(int candidate,int current){
        if(candidate==current)return false;
        int low=Math.min(candidate,current),high=Math.max(candidate,current);
        boolean lower=density<=low||density<high&&(2L*low-density)*high>(long)density*density;
        return candidate==(lower?low:high);
    }
    static final class Proto {
        final byte[] data;
        int pos,end;
        final Map<Integer,List<byte[]>> fields=new HashMap<>();
        final Map<Integer,Integer> numbers=new HashMap<>();
        Proto(byte[] data)throws IOException{
            this.data=data;end=data.length;
            int count=0;
            while(pos<end){
                int tag=number(),key=tag>>>3;
                if(key==0||++count>8192)throw invalid();
                switch(tag&7){
                    case 0:numbers.put(key,number());break;
                    case 1:skip(8);break;
                    case 2:
                        int len=number(),start=pos;skip(len);
                        fields.computeIfAbsent(key,k->new ArrayList<>()).add(Arrays.copyOfRange(data,start,pos));
                        break;
                    case 5:skip(4);break;
                    default:throw invalid();
                }
            }
        }
        int number()throws IOException{
            int value=0;
            for(int shift=0;shift<=28&&pos<end;shift+=7){
                int b=data[pos++]&255;
                if(shift==28&&b>7)throw invalid();
                value|=(b&127)<<shift;
                if(b<128)return value;
            }
            throw invalid();
        }
        void skip(int len)throws IOException{if(len<0||len>end-pos)throw invalid();pos+=len;}
        int get(int key){return numbers.getOrDefault(key,0);}
        List<byte[]> all(int key){return fields.getOrDefault(key,Collections.emptyList());}
        byte[] first(int key){return all(key).isEmpty()?new byte[0]:all(key).get(0);}
        Proto child(int key)throws IOException{return new Proto(first(key));}
        String text(int key){return new String(first(key),StandardCharsets.UTF_8);}
    }
    // Compare against alternatives as well as the current value. A device may
    // support several ABIs, but a single compatible set must be installed.
    boolean matches(Proto target,boolean variant)throws IOException{
        int api=variant?1:5,abi=variant?2:1,dpi=variant?3:4;
        for(int key:target.fields.keySet()){
            Proto dim=target.child(key);
            if(key==api){
                int best=-1;boolean selected=false;
                for(int group=1;group<=2;group++)for(byte[] raw:dim.all(group)){
                    int min=new Proto(raw).child(1).get(1);
                    if(min<=sdk&&min>best){best=min;selected=group==1;}
                }
                if(best<0?!dim.all(1).isEmpty():!selected)return false;
            }else if(key==abi||key==dpi){
                int best=Integer.MAX_VALUE;boolean selected=false;
                for(int group=1;group<=2;group++)for(byte[] raw:dim.all(group)){
                    Proto value=new Proto(raw);
                    int id=value.get(1),rank;
                    if(key==abi){
                        rank=id>0&&id<ABI.length?arch.indexOf(ABI[id]):-1;
                        if(rank<0)continue;
                    }else{
                        int d=value.get(2);
                        if(d==0&&id<DPI.length)d=DPI[id];
                        if(d<=0||d>10000)continue;
                        rank=d;
                    }
                    if(best==Integer.MAX_VALUE||(key==abi?rank<best:betterDensity(rank,best))){
                        best=rank;selected=group==1;
                    }
                }
                if(best==Integer.MAX_VALUE?!dim.all(1).isEmpty():!selected)return false;
            }else if(!variant&&key==3){
                boolean selected=dim.all(1).isEmpty();
                for(byte[] raw:dim.all(1))selected|=languages.contains(new String(raw,StandardCharsets.UTF_8));
                if(!selected)return false;
            }else if(variant&&key==6){
                if(dim.get(1)!=0)return false;
            }else return false;
        }
        return true;
    }
    Set<String> select(ZipFile zip,ZipEntry toc)throws IOException{
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        try(InputStream in=zip.getInputStream(toc)){Packages.transfer(in,buffer,4*1024*1024,null);}
        Proto index=new Proto(buffer.toByteArray());
        if(index.all(1).isEmpty())throw invalid();
        if(!index.all(3).isEmpty())throw new IOException("暂不支持带独立资源包的 APKS，请选择完整安装包");
        Set<String> chosen=null;
        int best=-1;
        variants:for(byte[] raw:index.all(1)){
            Proto variant=new Proto(raw);
            if(!matches(variant.child(1),true)||variant.get(3)<=best)continue;
            Set<String> paths=new LinkedHashSet<>();
            boolean base=false;
            for(byte[] setData:variant.all(2)){
                Proto set=new Proto(setData),module=set.child(1);
                if(module.get(3)!=0||module.get(2)!=0||module.get(6)>1)continue;
                if(!module.all(5).isEmpty()){
                    Proto condition=module.child(5);
                    if(condition.fields.keySet().stream().anyMatch(k->k!=1))continue variants;
                    if(!matches(condition,true))continue;
                }
                boolean needsAbi=false,hasAbi=false;
                String moduleName=module.text(1);
                for(byte[] apkData:set.all(2)){
                    Proto apk=new Proto(apkData);
                    if(apk.all(3).isEmpty()&&apk.all(4).isEmpty())continue;
                    Proto targeting=apk.child(1);
                    for(int key:targeting.fields.keySet())if(key!=1&&key!=3&&key!=4&&key!=5)continue variants;
                    boolean byAbi=!targeting.all(1).isEmpty();
                    needsAbi|=byAbi;
                    if(!matches(targeting,false))continue;
                    hasAbi|=byAbi;
                    String path=apk.text(2);
                    if(!path.toLowerCase(Locale.ROOT).endsWith(".apk")||zip.getEntry(path)==null||!paths.add(path))throw invalid();
                    if(paths.size()>96)throw new IOException("分包数量超过 96");
                    base|="base".equals(moduleName)||!apk.all(4).isEmpty();
                }
                if(needsAbi&&!hasAbi)continue variants;
            }
            if(base){chosen=paths;best=variant.get(3);}
        }
        if(chosen==null)throw new IOException("此 APKS 没有适用于本机的常规分包，请检查 Android 版本、架构或资源要求");
        return chosen;
    }
}
