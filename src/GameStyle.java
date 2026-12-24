package app.plume.install;

import java.util.Locale;

/** Artwork selection only. Never use this to authorize an installation. */
final class GameStyle {
    static final int NONE=0, ARKNIGHTS=1, ENDFIELD=2;
    static int detect(String pkg,String name){
        String id=(pkg==null?"":pkg).toLowerCase(Locale.ROOT);
        String title=(name==null?"":name).trim().toLowerCase(Locale.ROOT);
        if(id.contains("endfield")||title.contains("终末地")||title.contains("終末地")
            ||title.contains("endfield")||title.contains("エンドフィールド"))return ENDFIELD;
        if(id.contains("arknights")||id.contains("mrfz")||title.startsWith("明日方舟")
            ||title.startsWith("arknights")||title.startsWith("アークナイツ"))return ARKNIGHTS;
        return NONE;
    }
    static int width(int available,int margin,int maxWidth){
        return Math.min(maxWidth,Math.max(0,available-2*margin));
    }
    static float phase(long millis,int period){
        return (millis%period)/(float)period;
    }
}
