package workspace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import java.util.prefs.Preferences;
import static org.junit.jupiter.api.Assertions.*;
class RefinementTwoTest {
 @TempDir Path temp;
 @Test void purgingDeletedNoteNeverPurgesLiveNotes() throws Exception {
  var store=new AcademicStore(temp);var versions=new NoteVersions(temp);
  var live=new AcademicStore.Note("live","Live","Text","","","file-text",false,"2026-12-14");
  var deleted=new AcademicStore.Note("deleted","Deleted","Text","","","file-text",false,"2026-12-14");
  store.put(live);store.put(deleted);store.deleteNote("deleted");versions.record(live,true);
  versions.purge(Set.of("live","deleted"),store.notes());
  assertEquals(List.of(live),store.notes());assertTrue(versions.forNote("deleted").isEmpty());assertFalse(versions.forNote("live").isEmpty());assertTrue(versions.trash(store.notes()).isEmpty());
 }
 @Test void unifiedBackgroundHidesButRetainsIndividualSettings() throws Exception {
  var prefs=Preferences.userRoot().node("pw-test-"+UUID.randomUUID());try{var engine=new BackgroundEngine(temp,prefs);var src=temp.resolve("sample.png");javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16,16,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",src.toFile());var spec=new BackgroundEngine.Spec(engine.importImage(src),0,0,100,100,100,50,50);engine.save(BackgroundEngine.Area.WINDOW,spec);engine.save(BackgroundEngine.Area.SIDEBAR,spec);engine.unified(true);assertEquals(Set.of(BackgroundEngine.Area.WINDOW),engine.activeSettings().keySet());engine.unified(false);assertEquals(Set.of(BackgroundEngine.Area.SIDEBAR),engine.activeSettings().keySet());assertTrue(engine.settings().containsKey(BackgroundEngine.Area.WINDOW));}finally{prefs.removeNode();}
 }
}
