package android.net;
public class Uri {
    private String scheme;
    public static Uri parse(String value){
        Uri uri=new Uri();uri.scheme=value.substring(0,value.indexOf(':'));return uri;
    }
    public String getScheme(){return scheme;}
}
