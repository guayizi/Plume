package android.content;
public class ComponentName {
    private final String name;
    public ComponentName(String pkg,String cls){name=pkg+"/"+cls;}
    public int hashCode(){return name.hashCode();}
    public boolean equals(Object o){return o instanceof ComponentName&&name.equals(((ComponentName)o).name);}
}
