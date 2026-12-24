package android.content.pm;
public class ResolveInfo {
    public ActivityInfo activityInfo;
    public int match;
    public CharSequence loadLabel(PackageManager pm){return activityInfo.packageName;}
}
