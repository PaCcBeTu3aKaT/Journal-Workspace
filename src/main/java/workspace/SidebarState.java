package workspace;

import java.util.*;
import java.util.prefs.Preferences;

/** Stable navigation IDs and user preferences, independent of JavaFX. */
final class SidebarState {
    static final double COMPACT=64, STANDARD=218, MAX=360;
    final List<String> defaults;
    final List<String> order;
    final Set<String> hidden;
    double width;
    boolean collapsed;
    SidebarState(List<String> defaults, Preferences prefs) {
        this.defaults=List.copyOf(defaults);
        order=new ArrayList<>(new LinkedHashSet<>(Arrays.asList(prefs.get("nav.order", "").split("\\|"))));
        order.retainAll(defaults);
        for(String key:defaults)if(!order.contains(key))order.add(key);
        hidden=new HashSet<>(Arrays.asList(prefs.get("nav.hidden", "").split("\\|")));
        hidden.retainAll(defaults);
        width=clamp(prefs.getDouble("nav.width", STANDARD), false);
        collapsed=prefs.getBoolean("nav.collapsed",false);
    }
    static double clamp(double value, boolean snap) {
        if(!Double.isFinite(value))return STANDARD;
        value=Math.clamp(value, COMPACT, MAX);
        return snap ? (value<(COMPACT+STANDARD)/2?COMPACT:STANDARD):value;
    }
    List<String> visible(){return order.stream().filter(k->!hidden.contains(k)).toList();}
    void move(String key,String before,boolean after) {
        if(key.equals(before)||!order.contains(key)||!order.contains(before))return;
        order.remove(key);order.add(order.indexOf(before)+(after?1:0),key);
    }
    void reset(){order.clear();order.addAll(defaults);hidden.clear();width=STANDARD;collapsed=false;}
    void save(Preferences p){p.put("nav.order",String.join("|",order));p.put("nav.hidden",String.join("|",order.stream().filter(hidden::contains).toList()));p.putDouble("nav.width",width);p.putBoolean("nav.collapsed",collapsed);}
}
