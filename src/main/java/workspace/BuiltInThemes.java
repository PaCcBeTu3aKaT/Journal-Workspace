package workspace;
import java.util.*;

final class BuiltInThemes {
    private BuiltInThemes() {}
    static final List<Theme> ALL=List.of(Theme.GRAPHITE,Theme.LIGHT,
        theme("Обсидиан","#080808","#000000","#1c1c1c","#eeeeee","#aaaaaa","#cccccc"),
        theme("Фарфор","#fafafa","#eeeeee","#e3e3e3","#252525","#515151","#555555"),
        theme("Пергамент","#f1ece0","#e6dfd0","#dcd2bf","#393126","#5d5140","#695134"),
        theme("Хвоя","#1b2520","#131c17","#2a3930","#e2ede4","#adbfaf","#95b99b"),
        theme("Олива","#25271c","#1b1d15","#363a27","#e7e8da","#bfc4aa","#bcc78b"),
        theme("Терракота","#2b211e","#201714","#40302a","#f1e3db","#c3aea3","#e0ad95"),
        theme("Слива","#25202b","#1c1722","#392e40","#ebe2ef","#c1b2c9","#c1a1cc"),
        theme("Ледник","#e9eff1","#dce5e9","#ccdde2","#253c43","#455d65","#345e69"),
        theme("Полночь","#191d28","#11151f","#2b3242","#e2e6f0","#adb9cd","#aab9db"));
    private static Theme theme(String name,String bg,String side,String surface,String text,String muted,String accent){return new Theme(1,name,bg,side,surface,text,muted,accent,6,14);}
}
