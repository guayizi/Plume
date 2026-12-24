package android.content;
import android.net.Uri;
import java.util.Set;
// Only the exact MIME, category and two schemes used by Defaults.
public class IntentFilter {
    public String action,type,scheme,category;
    public IntentFilter(String value){action=value;}
    public void addCategory(String value){category=value;}
    public void addDataType(String value){type=value;}
    public void addDataScheme(String value){scheme=value;}
    public int match(String a,String mime,String s,Uri uri,Set<String> cats,String tag){
        return action.equals(a)&&type.equals(mime)&&cats.contains(category)
            &&(scheme==null||scheme.equals(s))?1:-1;
    }
}
