package android.content.pm;
import android.content.*;
import java.util.List;
public abstract class PackageManager {
    public static final int MATCH_DEFAULT_ONLY=65536;
    public abstract ResolveInfo resolveActivity(Intent intent,int flags);
    public abstract int getPreferredActivities(List<IntentFilter> filters,List<ComponentName> components,String pkg);
}
