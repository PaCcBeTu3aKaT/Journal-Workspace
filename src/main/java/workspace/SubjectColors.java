package workspace;

import java.util.Locale;
import java.util.prefs.Preferences;
import javafx.scene.Node;
import javafx.scene.control.Label;

/** Profile preferences use the subject name because the current Academy model exposes no subject ID. */
final class SubjectColors {
    enum Mode { NEUTRAL, ACCENT, TILE }
    private static final String[] PALETTE = {"#77b6a4", "#e4ad70", "#a9a0dc", "#82aede", "#d79ab4", "#a5bf78", "#d1a26d", "#7dbac8", "#bd9bd5", "#d38b82", "#9ba9d0", "#c2bb79"};
    private static String key(String subject) { return "subject.color." + Disk.key(subject).substring(0, 32); }
    static Mode mode(Preferences prefs) {
        try { return Mode.valueOf(prefs.get("subject.mode", "ACCENT")); }
        catch (IllegalArgumentException ex) { return Mode.ACCENT; }
    }
    static String raw(Preferences prefs, String subject) {
        String saved = prefs.get(key(subject), "");
        if (saved.matches("#[0-9a-fA-F]{6}")) return saved;
        return automatic(subject);
    }
    static String automatic(String subject) { return PALETTE[Math.floorMod(subject.toLowerCase(Locale.ROOT).hashCode(), PALETTE.length)]; }
    static void set(Preferences prefs, String subject, String color) {
        if (color == null) { prefs.remove(key(subject)); return; }
        if (!color.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Некорректный цвет");
        prefs.put(key(subject), color);
    }
    static String readable(String color, String surface, String foreground) {
        if (Theme.contrast(color, surface) >= 4.5) return color;
        int a = Integer.parseInt(color.substring(1),16), b = Integer.parseInt(foreground.substring(1),16);
        for (int i=1;i<=20;i++) {
            double fraction=i/20.0; int c=0;
            for(int shift:new int[]{16,8,0}) c|=((int)Math.round(((a>>shift)&255)*(1-fraction)+((b>>shift)&255)*fraction))<<shift;
            String result=String.format(Locale.ROOT,"#%06x",c);
            if(Theme.contrast(result,surface)>=4.5) return result;
        }
        return foreground;
    }
    static void accent(Preferences prefs, Theme theme, String subject, Label text, Node icon) {
        if(subject==null||subject.isBlank()||mode(prefs)==Mode.NEUTRAL)return;
        String c=readable(raw(prefs,subject),theme.surface(),theme.text());
        if(text!=null)text.setStyle("-fx-text-fill:"+c+";");
        if(icon!=null)icon.setStyle("-jw-text:"+c+";");
    }
    static String tile(Preferences prefs, Theme theme, String subject) {
        if(mode(prefs)!=Mode.TILE||subject==null||subject.isBlank()) return "";
        int a=Integer.parseInt(theme.surface().substring(1),16),b=Integer.parseInt(raw(prefs,subject).substring(1),16);
        for(double f=.15;f>.01;f-=.02){int c=0;for(int s:new int[]{16,8,0})c|=((int)Math.round(((a>>s)&255)*(1-f)+((b>>s)&255)*f))<<s;String v=String.format(Locale.ROOT,"#%06x",c);if(Theme.contrast(theme.text(),v)>=4.5&&Theme.contrast(theme.muted(),v)>=4.5)return "-jw-surface:"+v+";-jw-opaque:"+v+";";}
        return "";
    }
}
