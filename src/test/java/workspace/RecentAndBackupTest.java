package workspace;

import java.nio.file.*;
import java.util.*;
import java.util.prefs.Preferences;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecentAndBackupTest {
    @TempDir Path temp;

    @Test void historyIsPerProfileAndKeepsOnlyRealFilesInTimestampOrder() throws Exception {
        var ws=new WorkspaceStore(temp.resolve("first"));
        Path a=Files.writeString(ws.root.resolve("a.py"),"a");
        Path b=Files.writeString(ws.root.resolve("b.java"),"b");
        ws.mark("recent",a,"9");
        ws.mark("recent",b,"10");
        ws.mark("recent",Files.createDirectory(ws.root.resolve("folder")),"100");
        assertEquals(List.of(b,a),new WorkspaceStore(ws.root).recentFiles());
        assertTrue(new WorkspaceStore(temp.resolve("second")).recentFiles().isEmpty());
        ws.mark("recent",a,"11");
        assertEquals(List.of(a,b),ws.recentFiles());
        Files.delete(b);
        assertEquals(List.of(a),ws.recentFiles());
        ws.mark("recent",a,null);
        assertTrue(ws.recentFiles().isEmpty());
    }

    @Test void privateRegistrationsCannotTravelWithWorkspaceDocuments() throws Exception {
        Preferences prefs=Preferences.userRoot().node("orbita-test/"+UUID.randomUUID());
        try {
            var ws=new WorkspaceStore(temp.resolve("profile"));
            var archive=new WorkspaceArchive(prefs,temp);
            Path folder=Files.createDirectory(ws.root.resolve("app"));
            var names=List.of("Orbita-OAuth.properties","oauth-desktop.properties","client_secret_123.json");
            for(String file:names){
                Files.writeString(folder.resolve(file),"test-only");
                assertFalse(SyncPaths.allowed("app/"+file));
            }
            Files.writeString(folder.resolve("ordinary.properties"),"keep");
            Path zip=temp.resolve("test.OrbitaZIP"),target=temp.resolve("restored");
            archive.create(zip,ws.root,true);
            archive.restoreWorkspace(zip,target);
            for(String file:names)assertFalse(Files.exists(target.resolve("app").resolve(file)));
            assertEquals("keep",Files.readString(target.resolve("app/ordinary.properties")));
        } finally {prefs.removeNode();}
    }
}
