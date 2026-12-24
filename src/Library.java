package app.plume.install;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class Library extends UI {
    static final class Entry {
        String title,detail,category,pkg;
        Uri uri;
        boolean duplicate;
        File[] files;
    }
    final List<Entry> all=new ArrayList<>(),visible=new ArrayList<>();
    final Set<Uri> chosen=new LinkedHashSet<>();
    final String[] filters={"全部","未安装","可更新","已安装","旧版本","重复包","无法读取"};
    TextView note,button;
    EditText search;
    ArrayAdapter<Entry> adapter;
    boolean extract,working;
    int filter;
    Entry target;
    Thread worker;
    protected void onCreate(Bundle b){
        super.onCreate(b);
        extract=getIntent().getBooleanExtra("extract",false);
        LinearLayout page=box(false);page.setBackgroundColor(bg);
        page.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(dp(18),dp(12)+i.getSystemWindowInsetTop(),dp(18),dp(14)+i.getSystemWindowInsetBottom());return i;
        });
        TextView back=label("‹   轻羽",16,blue,false);back.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        action(back,this::finish);page.addView(back,-1,dp(44));
        TextView title=label(extract?"应用提取":"安装包管理",29,ink,true);title.setGravity(Gravity.START);
        page.addView(title,-1,-2);gap(page,14);
        search=new EditText(this);search.setSingleLine();search.setTextSize(15);search.setTextColor(ink);
        search.setHintTextColor(muted);search.setHint(extract?"搜索应用或包名":"搜索文件或包名");
        search.setBackground(Visuals.glass(this,15,prefs.getInt("glass",27),prefs.getInt("blur",18)>0));search.setPadding(dp(14),0,dp(14),0);
        page.addView(search,-1,dp(48));
        if(!extract){
            LinearLayout actions=box(true);
            TextView folder=label("选择目录",15,blue,true),tab=label("全部  ﹀",15,blue,false);
            action(folder,()->{if(!working)pick(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),1);});
            action(tab,()->ChoicePopup.show(this,tab,filters,filter,i->{
                filter=i;tab.setText(filters[i]+"  ﹀");refresh();
            }));
            actions.addView(folder,new LinearLayout.LayoutParams(0,-1,1));actions.addView(tab,new LinearLayout.LayoutParams(0,-1,1));
            page.addView(actions,-1,dp(48));
        }
        note=label(extract?"正在读取应用…":"选择目录后扫描其中的安装包和子目录",13,muted,false);
        note.setPadding(0,dp(10),0,dp(10));page.addView(note,-1,-2);
        ListView list=new ListView(this);list.setDividerHeight(dp(6));
        adapter=new ArrayAdapter<Entry>(this,0,visible){
            public View getView(int position,View view,ViewGroup parent){
                Entry e=getItem(position);
                boolean checked=chosen.contains(e.uri);
                LinearLayout row=box(false);row.setPadding(dp(14),dp(13),dp(14),dp(13));
                row.setBackground(Visuals.glass(Library.this,16,checked?Math.min(36,prefs.getInt("glass",27)+7):prefs.getInt("glass",27),prefs.getInt("blur",18)>0));
                TextView name=label((checked?"✓   ":"")+e.title,16,ink,true);name.setGravity(Gravity.START);
                row.addView(name,-1,-2);gap(row,5);
                TextView info=label(e.detail+"\n"+e.category+(e.duplicate?"   ·   重复包":""),13,checked?blue:muted,false);
                info.setGravity(Gravity.START);row.addView(info,-1,-2);return row;
            }
        };
        list.setAdapter(adapter);list.setOnItemClickListener((p,v,i,id)->{
            Entry e=visible.get(i);
            if(extract){
                if(working||target!=null)return;
                target=e;
                boolean apk=e.files.length==1;
                pick(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(apk?MIME:"application/zip").putExtra(Intent.EXTRA_TITLE,e.pkg+(apk?".apk":".apks")),2);
            }else{
                if(!chosen.remove(e.uri))chosen.add(e.uri);
                refresh();
            }
        });
        page.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        button=label("选择文件",16,android.graphics.Color.WHITE,true);button.setBackground(round(primary(),22));
        action(button,()->{if(!chosen.isEmpty())install(chosen);});
        if(!extract){gap(page,10);page.addView(button,-1,dp(48));}
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void afterTextChanged(android.text.Editable e){refresh();}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
        });
        setContentView(page);
        if(b!=null&&b.getStringArray("files")!=null){
            target=new Entry();target.files=Arrays.stream(b.getStringArray("files")).map(File::new).toArray(File[]::new);
        }
        if(extract)load(null);
    }
    protected void onSaveInstanceState(Bundle b){
        if(target!=null)b.putStringArray("files",Arrays.stream(target.files).map(File::getPath).toArray(String[]::new));
        super.onSaveInstanceState(b);
    }
    void pick(Intent i,int code){
        try{startActivityForResult(i,code);}catch(Exception e){target=null;toast("系统文件选择器不可用");}
    }
    void refresh(){
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        for(Entry e:all)if((filter==0||filters[filter].equals(e.category)||filter==5&&e.duplicate)
            &&(e.title+" "+e.detail).toLowerCase(Locale.ROOT).contains(q))visible.add(e);
        adapter.notifyDataSetChanged();
        button.setEnabled(!chosen.isEmpty());button.setAlpha(chosen.isEmpty()?.45f:1);
        button.setText(chosen.isEmpty()?"点选文件可多选":"安装所选   ·   "+chosen.size());
    }
    protected void onActivityResult(int code,int result,Intent data){
        Entry selected=target;target=null;
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme()))return;
        if(code==1)load(uri);
        else if(code==2&&selected!=null){
            working=true;note.setText("正在导出…");
            new Thread(()->{
                String resultText;
                try{Batch.export(selected.files,getContentResolver().openOutputStream(uri,"wt"));resultText="已保存安装包，不包含应用数据";}
                catch(Exception ex){resultText="导出失败，请检查剩余空间和写入权限，目标文件可能不完整";}
                String msg=resultText;
                runOnUiThread(()->{working=false;if(!isDestroyed()){note.setText(msg);toast(msg);}});
            }).start();
        }
    }
    void load(Uri tree){
        working=true;all.clear();chosen.clear();refresh();
        note.setText(extract?"正在读取应用…":"正在扫描…");
        worker=new Thread(()->{
            List<Entry> entries=new ArrayList<>();
            String summary;
            try{
                if(extract){
                    PackageManager pm=getPackageManager();
                    for(ApplicationInfo a:pm.getInstalledApplications(0)){
                        if(Thread.interrupted())return;
                        if(a.sourceDir==null||!new File(a.sourceDir).canRead())continue;
                        Entry e=new Entry();e.title=a.loadLabel(pm).toString();e.pkg=e.detail=a.packageName;
                        List<File> files=new ArrayList<>();files.add(new File(a.sourceDir));
                        if(a.splitSourceDirs!=null)for(String f:a.splitSourceDirs)files.add(new File(f));
                        e.files=files.toArray(new File[0]);e.category=files.size()>1?"APKS  ·  "+files.size()+" 个分包":"APK";
                        entries.add(e);
                    }
                    entries.sort(Comparator.comparing(e->e.title));
                    summary=entries.size()+" 个应用  ·  点击导出，仅含安装文件";
                }else{
                    scan(entries,tree);summary="扫描完成  ·  "+entries.size()+" 个文件";
                }
            }catch(Exception ex){summary="读取中断，已列出 "+entries.size()+" 项，请检查目录权限";}
            String text=summary;
            runOnUiThread(()->{if(isDestroyed())return;working=false;all.addAll(entries);note.setText(text);refresh();});
        });worker.start();
    }
    void scan(List<Entry> entries,Uri tree)throws Exception{
        ArrayDeque<String> dirs=new ArrayDeque<>();Set<String> visited=new HashSet<>();
        Map<String,Entry> hashes=new HashMap<>();
        dirs.add(DocumentsContract.getTreeDocumentId(tree));
        while(!dirs.isEmpty()){
            String dir=dirs.remove();if(!visited.add(dir))continue;
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,dir);
            try(Cursor cursor=getContentResolver().query(children,new String[]{Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE},null,null,null)){
                if(cursor==null)throw new IOException();
                while(cursor.moveToNext()){
                    if(Thread.currentThread().isInterrupted())return;
                    String id=cursor.getString(0),name=cursor.getString(1);
                    if(Document.MIME_TYPE_DIR.equals(cursor.getString(2))){dirs.add(id);continue;}
                    if(!Packages.supportedName(name))continue;
                    Entry e=new Entry();e.uri=DocumentsContract.buildDocumentUriUsingTree(tree,id);e.title=name;
                    Packages p=newPackages();
                    try(InputStream in=getContentResolver().openInputStream(e.uri)){
                        p.read(in);
                        String key=android.util.Base64.encodeToString(p.digest,2);
                        Entry other=hashes.put(key,e);if(other!=null)other.duplicate=e.duplicate=true;
                        PackageManager pm=getPackageManager();
                        PackageInfo info=pm.getPackageArchiveInfo(p.parts.get(0).getPath(),0);
                        long installed=-1;
                        try{installed=version(pm.getPackageInfo(info.packageName,0));}catch(PackageManager.NameNotFoundException ignored){}
                        e.detail=info.packageName+"  ·  "+info.versionName+"  ·  "+android.text.format.Formatter.formatFileSize(this,p.source.length())
                            +(p.parts.size()>1?"  ·  "+p.parts.size()+" 个 APK":name.toLowerCase(Locale.ROOT).endsWith(".apk.1")?"  ·  APK.1":"");
                        e.category=Batch.category(installed,version(info));
                    }catch(Exception ex){e.category="无法读取";e.detail="请检查完整性或文件权限";}
                    finally{p.clear();}
                    entries.add(e);int count=entries.size();
                    runOnUiThread(()->note.setText("正在检查第 "+count+" 个文件…"));
                }
            }
        }
    }
    protected void onDestroy(){if(worker!=null)worker.interrupt();super.onDestroy();}
}
