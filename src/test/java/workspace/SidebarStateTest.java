package workspace;
import java.util.*;
import java.util.prefs.Preferences;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SidebarStateTest {
 @Test void orderVisibilityAndWidthSurviveRestart()throws Exception {var p=Preferences.userRoot().node("pw-test-"+UUID.randomUUID());try{var s=new SidebarState(List.of("A","B","C"),p);s.move("C","A",false);s.hidden.add("B");s.width=SidebarState.clamp(78,true);s.collapsed=true;s.save(p);var next=new SidebarState(List.of("A","B","C","D"),p);assertEquals(List.of("C","A","D"),next.visible());assertEquals(64,next.width);assertTrue(next.collapsed);next.reset();assertEquals(List.of("A","B","C","D"),next.visible());assertFalse(next.collapsed);}finally{p.removeNode();}}
 @Test void malformedPreferencesAreNormalized()throws Exception {var p=Preferences.userRoot().node("pw-test-"+UUID.randomUUID());try{p.put("nav.order","B|B|old|A");p.put("nav.hidden","old|B");p.putDouble("nav.width",Double.NaN);var s=new SidebarState(List.of("A","B","C"),p);assertEquals(List.of("B","A","C"),s.order);assertEquals(List.of("A","C"),s.visible());assertEquals(218,s.width);assertEquals(218,SidebarState.clamp(300,true));assertEquals(360,SidebarState.clamp(999,false));}finally{p.removeNode();}}
}
