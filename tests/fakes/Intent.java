package android.content;
import android.net.Uri;
import java.util.*;
public class Intent {
    public static final String ACTION_VIEW="android.intent.action.VIEW";
    public static final String ACTION_INSTALL_PACKAGE="android.intent.action.INSTALL_PACKAGE";
    public static final String CATEGORY_DEFAULT="android.intent.category.DEFAULT";
    public final String action;
    private final Set<String> categories=new HashSet<>();
    private Uri data;
    private String type;
    public Intent(String action){this.action=action;}
    public Intent addCategory(String name){categories.add(name);return this;}
    public Intent setDataAndType(Uri uri,String mime){data=uri;type=mime;return this;}
    public Uri getData(){return data;}
    public String getType(){return type;}
    public Set<String> getCategories(){return categories;}
}
