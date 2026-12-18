package app.plume.install;

final class RootCommand {
    static String script(String source,int user) {
        if(user<0)throw new IllegalArgumentException("用户编号无效");
        String path="'"+source.replace("'","'\\''")+"'";
        return "set -e\n"+
            "export PATH=/system/bin:/system/xbin\n"+
            "[ \"$(id -u)\" = 0 ] || { echo '请在 Root 管理器中授权轻羽'; exit 1; }\n"+
            "umask 077\n"+
            "dir=$(mktemp -d /data/local/tmp/plume.XXXXXXXX) || exit 1\n"+
            "file=\"$dir/base.apk\"\n"+
            "trap 'rm -f \"$file\"; rmdir \"$dir\"' EXIT\n"+
            "cp "+path+" \"$file\" || { echo '复制安装包失败，请检查空间和 Root 权限'; exit 1; }\n"+
            "/system/bin/pm install -r --user "+user+" \"$file\"\n";
    }
}
