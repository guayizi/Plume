package app.plume.install;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

class Verify {
    static int checks;
    static void check(boolean b){if(!b)throw new AssertionError("check "+(checks+1));checks++;}
    static byte[] archive(byte[]... inputs)throws Exception{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(data)){
            int i=0;
            for(byte[] part:inputs){
                zip.putNextEntry(new ZipEntry("../folder/"+i+++".apk"));
                zip.write(part);zip.closeEntry();
            }
        }
        return data.toByteArray();
    }
    static void test(byte[] bytes,int count,String reason)throws Exception{
        Packages p=new Packages(new File("out"),new Apks(35,new String[]{"arm64-v8a","armeabi-v7a"},420,Collections.singleton("zh")));
        try{
            p.read(new ByteArrayInputStream(bytes));
            check(reason==null&&p.parts.size()==count);
            try(ZipFile base=new ZipFile(p.parts.get(0))){check(new SplitManifest(base).split.isEmpty());}
            check(p.same(new ByteArrayInputStream(bytes)));
            check(!p.same(new ByteArrayInputStream(new byte[]{0})));
        }catch(IOException e){if(reason==null)throw e;check(e.getMessage().contains(reason));}
        finally{p.clear();}
        check(!p.source.exists()&&p.parts.stream().noneMatch(File::exists));
    }
    // Index from a local bundletool 1.18.2 fixture with two SDK variants,
    // three architectures, seven density buckets and two translations.
    static byte[] indexed(byte[] index,byte[] base,byte[] split)throws Exception{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(data)){
            zip.putNextEntry(new ZipEntry("toc.pb"));zip.write(index);zip.closeEntry();
            for(String id:"master master_2 arm64_v8a armeabi_v7a x86_64 ldpi mdpi tvdpi hdpi xhdpi xxhdpi xxxhdpi zh fr".split(" ")){
                zip.putNextEntry(new ZipEntry("splits/base-"+id+".apk"));
                // Other entries deliberately invalid to ensure only selected files get parsed.
                zip.write(id.equals("master_2")?base:id.equals("zh")?split:new byte[]{1});
                zip.closeEntry();
            }
        }
        return data.toByteArray();
    }
    static void matchSet(ZipFile zip,int sdk,String abi,int dpi,String language,String expected)throws Exception{
        Apks device=new Apks(sdk,new String[]{abi},dpi,Collections.singleton(language));
        Set<String> paths=new HashSet<>();
        for(String id:expected.split(" "))paths.add("splits/base-"+id+".apk");
        check(device.select(zip,zip.getEntry("toc.pb")).equals(paths));
    }
    static void testIndex(byte[] base,byte[] split)throws Exception{
        byte[] index=Files.readAllBytes(Paths.get("tests/bundletool-toc.pb"));
        Path fixture=Paths.get("out/selection.apks");
        Files.write(fixture,indexed(index,base,split));
        try(ZipFile zip=new ZipFile(fixture.toFile())){
            matchSet(zip,26,"armeabi-v7a",320,"fr","master armeabi_v7a fr xhdpi");
            matchSet(zip,29,"x86_64",390,"en","master_2 x86_64 xxhdpi");
            matchSet(zip,35,"arm64-v8a",360,"zh","master_2 arm64_v8a zh xhdpi");
            matchSet(zip,32,"arm64-v8a",560,"fr","master_2 arm64_v8a fr xxxhdpi");
            matchSet(zip,35,"arm64-v8a",420,"zh","master_2 arm64_v8a zh xxhdpi");
            try{matchSet(zip,35,"mips",420,"zh","master");check(false);}
            catch(IOException expected){check(expected.getMessage().contains("本机"));}
        }
        test(indexed(new byte[]{10,127},base,split),0,"索引");
        test(indexed(new byte[0],base,split),0,"索引");
    }
    static void simulate(boolean fail)throws Exception{
        List<String> commands=new ArrayList<>();
        List<Long> updates=new ArrayList<>();
        try{
            SessionWriter.write(0,new long[]{2,4},new InputStream[]{new ByteArrayInputStream(new byte[2]),new ByteArrayInputStream(new byte[4])},
                (args,in)->{
                    commands.add(args);
                    if(args.startsWith("install-create"))return "Success: created install session [42]";
                    if(in!=null){
                        Packages.transfer(in,new ByteArrayOutputStream(),8,null);
                        if(fail&&args.contains("part1"))return "Failure [INSTALL_FAILED_INVALID_APK]";
                    }
                    return "Success";
                },updates::add);
            check(!fail);
        }catch(IOException e){check(fail&&e.getMessage().contains("INVALID_APK"));}
        check(commands.size()==4);
        check(commands.get(3).equals(fail?"install-abandon 42":"install-commit 42"));
        check(updates.equals(fail?Arrays.asList(2L,6L):Arrays.asList(2L,6L,-1L)));
    }
    public static void main(String[] args)throws Exception{
        byte[] base=Files.readAllBytes(Paths.get("out/aligned.apk")),split=Files.readAllBytes(Paths.get("out/testsplit.apk"));
        testIndex(base,split);
        Batch<String> q=new Batch<>();
        check(!q.add(null));check(q.add("A"));check(!q.add("A"));check(q.add("B"));
        q.route="Root";q.approved.put("A",base);
        check(q.matches("A",base.clone(),"Root"));
        check(!q.matches("A",split,"Root"));check(!q.matches("A",base,"系统"));
        check(!q.matches("B",base,"Root"));
        check("A".equals(q.waiting.remove()));check(q.add("C"));
        check(!q.matches("C",base,"Root"));
        q.approved.remove("A");check(!q.matches("A",base,"Root"));
        check("B".equals(q.waiting.remove()));check("C".equals(q.waiting.remove()));
        q.record("A",true);q.record("B",false);q.record("C",true);
        check(q.successes==2&&q.results.size()==3&&q.waiting.isEmpty());
        check(Batch.category(-1,0).equals("未安装"));check(Batch.category(1,1).equals("已安装"));
        check(Batch.category(3,1).equals("旧版本"));check(Batch.category(1,3).equals("可更新"));
        ByteArrayOutputStream target=new ByteArrayOutputStream();
        File apk=new File("out/aligned.apk");
        Batch.export(new File[]{apk},target);
        check(Arrays.equals(base,target.toByteArray()));
        target.reset();Batch.export(new File[]{apk,new File("out/testsplit.apk")},target);
        test(target.toByteArray(),2,null);
        try{Batch.export(new File[]{apk},null);check(false);}catch(IOException expected){check(true);}
        test(base,1,null);test(archive(split,base),2,null);
        test(archive(split),0,"缺少");test(archive(base,base),0,"重复");
        test(archive(base,Files.readAllBytes(Paths.get("out/mismatch.apk"))),0,"版本");
        check(Packages.mayRemove(0,true,true));
        check(!Packages.mayRemove(3,true,true));
        check(!Packages.mayRemove(1,true,true));
        check(!Packages.mayRemove(0,false,true));
        check(!Packages.mayRemove(0,true,false));
        check(Packages.autoClose(0,2,false));
        check(!Packages.autoClose(0,0,false));
        check(!Packages.autoClose(1,2,false));
        check(!Packages.autoClose(0,2,true));
        test(archive(),0,"未找到");
        simulate(true);simulate(false);
        check(Packages.reason("INSTALL_FAILED_NO_MATCHING_ABIS",1).contains("架构"));
        check(Packages.reason("INSTALL_FAILED_INSUFFICIENT_STORAGE",1).contains("空间"));
        check(Packages.reason("INSTALL_FAILED_MISSING_SPLIT",1).contains("分包"));
        check(Packages.reason("INSTALL_FAILED_UPDATE_INCOMPATIBLE",1).contains("签名"));
        check(Packages.reason("Cancelled",3).contains("取消"));
        check(Packages.added(new String[]{"a","b"},new String[]{"b","c"}).equals(Collections.singleton("c")));
        for(int delay:new int[]{1,2,3,5}){
            long duration=delay*1000L;
            check(Motion.seconds(duration)==delay);
            check(Motion.seconds(duration-999)==delay);
            check(Motion.seconds(duration-1000)==delay-1);
            check(Motion.fraction(duration,duration)==1);
            check(Motion.fraction(duration/2,duration)==.5f);
            check(Motion.fraction(-1,duration)==0);
        }
        check(Motion.seconds(-10)==0);
        check(Motion.duration(200,0)<Motion.duration(200,1));
        check(Motion.duration(200,2)>Motion.duration(200,1));
        check(Motion.alpha(0)==255&&Motion.alpha(36)<Motion.alpha(22));
        check(!Motion.dismiss(40,320,1));
        check(Motion.dismiss(110,320,1));
        check(Motion.dismiss(225,1200,2));
        for(int width:new int[]{120,248,320,398,600}){
            check(Motion.stopX(width,23,-.2f)==23);
            check(Motion.stopX(width,23,3.2f)==width-23);
            for(int i=1;i<4;i++)check(Motion.stopX(width,23,i)>Motion.stopX(width,23,i-1));
        }
        check(Motion.foldTop(106,400,400)==106);
        check(Motion.foldTop(106,350,400)==56);
        check(Motion.foldTop(106,240,400)==0);
        check(Motion.lift(104,0)==104&&Motion.lift(104,1)==0);
        check(Motion.lift(104,.5f)==52);
        for(int i=1;i<=10;i++)check(Motion.lift(104,i/10f)<Motion.lift(104,(i-1)/10f));
        check(Motion.tint(0xffffff,0xff0000,13,180)==0xb4ffdede);
        check(Motion.tint(0x242424,0x00ff00,14,160)==0xa01f431f);
        check(Motion.shrink(0)==0&&Motion.shrink(.42f)==1);
        for(float density:new float[]{1,1.75f,2.625f,3,3.5f}){
            float start=Math.round(24*density),end=Math.round(16*density);
            boolean valid=true;
            float last=start;
            for(int i=0;i<=100;i++){
                float t=Motion.shrink(i/100f);
                float half=(160*density-end)*(1-t)+end*t;
                float r=Motion.successRadius(half,start,end,t);
                valid&=r<=half&&r<=last&&r>=end;
                last=r;
            }
            check(valid&&last==end);
        }
        check(GameStyle.detect("com.hypergryph.arknights",null)==GameStyle.ARKNIGHTS);
        check(GameStyle.detect("com.hypergryph.arknights.bilibili","明日方舟")==GameStyle.ARKNIGHTS);
        check(GameStyle.detect("com.YoStarEN.Arknights","Arknights")==GameStyle.ARKNIGHTS);
        check(GameStyle.detect("com.hypergryph.endfield","明日方舟")==GameStyle.ENDFIELD);
        check(GameStyle.detect("com.gryphline.endfield.gp","Arknights: Endfield")==GameStyle.ENDFIELD);
        check(GameStyle.detect(null,"明日方舟：终末地")==GameStyle.ENDFIELD);
        check(GameStyle.detect(null,"明日方舟：終末地")==GameStyle.ENDFIELD);
        check(GameStyle.detect(null,"アークナイツ：エンドフィールド")==GameStyle.ENDFIELD);
        check(GameStyle.detect(null,null)==GameStyle.NONE);
        check(GameStyle.detect("app.plume.install","轻羽")==GameStyle.NONE);
        check(GameStyle.width(320,12,520)==296);
        check(GameStyle.width(960,12,520)==520);
        check(GameStyle.width(16,12,520)==0);
        for(int speed=0;speed<=2;speed++)for(int cycle:new int[]{3600,4800}){
            int period=Motion.duration(cycle,speed);
            check(GameStyle.phase(period,period)==0);
            check(GameStyle.phase(123,period)==GameStyle.phase(10000L*period+123,period));
            check(GameStyle.phase(period-1,period)>.999f);
        }
        check(Motion.travel(.32f)==0&&Motion.travel(.94f)==1);
        check(Motion.caption(.64f)==0&&Motion.caption(1)==1);
        check(Motion.travel(.4f)>0&&Motion.shrink(.4f)<1);
        check(Motion.travel(.7f)<1&&Motion.caption(.7f)>0);
        for(int speed=0;speed<=2;speed++){
            int length=Motion.duration(Motion.SUCCESS_MS,speed);
            boolean smooth=true;
            for(int frame=1;frame<=length;frame++){
                float a=(frame-1f)/length,b=frame/(float)length;
                smooth&=Motion.shrink(a)<=Motion.shrink(b)&&Motion.travel(a)<=Motion.travel(b)&&Motion.caption(a)<=Motion.caption(b);
                smooth&=Motion.caption(b)<=Motion.travel(b)&&Motion.travel(b)<=Motion.shrink(b);
            }
            check(smooth);
        }
        check(Motion.fillRadius(0,21)==0);
        check(Motion.fillRadius(2,21)==1);
        check(Motion.fillRadius(42,21)==21);
        check(Motion.fillRadius(298,21)==21);
        for(float width:new float[]{168,240,298}){
            boolean valid=true;
            float last=0;
            for(int i=0;i<=100;i++){
                float length=width*i/100f,cap=Motion.fillRadius(length,21);
                valid&=cap>=last&&cap<=21&&cap*2<=length&&(i==0||cap>0);
                last=cap;
            }
            check(valid);
        }
        check(Packages.supportedName("installer.apk.1"));
        check(Packages.supportedName("base.APK"));
        check(Packages.supportedName("splits.apks"));
        check(!Packages.supportedName("installer.apk.10"));
        check(!Packages.supportedName("installer.zip"));
        check(Motion.highestPermission(true,true).equals("Root"));
        check(Motion.highestPermission(false,true).equals("Shizuku"));
        check(Motion.highestPermission(false,false).equals("系统"));
        check(Motion.sheetHeight(2400,200)==800);
        check(Motion.sheetHeight(3200,230)==1067);
        check(Motion.sheetHeight(1080,96)==360);
        check(Motion.sheetHeight(120,90)==30);
        check(Motion.sheetHeight(0,40)==0);
        System.out.println("PASS: "+checks+" checks");
    }
}
