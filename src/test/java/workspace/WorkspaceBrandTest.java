package workspace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
class WorkspaceBrandTest {
 @TempDir Path home;
 @Test void newProfilesUseNewName(){assertEquals(home.resolve("Орбита Demo"), WorkspaceBrand.defaultRoot(home,true));assertEquals(home.resolve("Орбита"),WorkspaceBrand.defaultRoot(home,false));}
 @Test void existingProfileIsNeverMovedOrMerged() throws Exception {Path old=Files.createDirectory(home.resolve("Journal Workspace Demo"));Files.writeString(old.resolve("notes.txt"),"keep");Files.createDirectory(home.resolve("Personal Workspace Demo"));assertEquals(old,WorkspaceBrand.defaultRoot(home,true));assertEquals("keep",Files.readString(old.resolve("notes.txt")));}
 @Test void previousPersonalWorkspaceIsRetained()throws Exception {Path old=Files.createDirectory(home.resolve("Personal Workspace"));assertEquals(old,WorkspaceBrand.defaultRoot(home,false));}
}
