package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.prefs.Preferences;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

class StageTenBackupCompletionTest {
    @TempDir Path root;

    @Test void snapshotFiltersKnownSecretHistoryAndOrphansButPreservesSharedVersions()throws Exception{
        Path ws=Files.createDirectory(root.resolve("workspace"));
        var store=new VersionStore(ws);
        Path a=Files.writeString(ws.resolve("a.txt"),"shared"),b=Files.writeString(ws.resolve("b.txt"),"shared");
        var aOld=store.save(a,"old");var bOld=store.pin(b,store.save(b,"old"),true);
        Files.writeString(a,"current-a");store.save(a,"current");store.remove(a,aOld);
        Files.writeString(b,"current-b");store.save(b,"current");
        Path secret=Files.writeString(ws.resolve("credentials.json"),"secret history");
        var secretVersion=store.save(secret,"secret");Files.delete(secret);
        Path c=Files.writeString(ws.resolve("c.txt"),"orphan");
        var orphan=store.save(c,"old");Files.writeString(c,"current-c");store.save(c,"current");store.remove(c,orphan);
        var prefs=Preferences.userRoot().node("orbita-backup-test-"+UUID.randomUUID());
        try{
            var engine=new WorkspaceArchive(prefs,root);Path archive=root.resolve("backup.zip");
            engine.create(archive,ws,true);assertTrue(engine.verify(archive));
            try(var z=new ZipFile(archive.toFile())){
                String prefix="workspace/.journal/versions/objects/";
                assertNotNull(z.getEntry(prefix+bOld.hash()));
                assertNull(z.getEntry(prefix+secretVersion.hash()));
                assertNull(z.getEntry(prefix+orphan.hash()));
            }
            Path restored=root.resolve("restored");engine.restoreWorkspace(archive,restored);
            var history=new VersionStore(restored);
            assertEquals(2,history.list(restored.resolve("b.txt")).size());
            assertTrue(history.list(restored.resolve("b.txt")).get(1).pinned());
            assertTrue(history.list(restored.resolve("credentials.json")).isEmpty());
            assertEquals("current-b",Files.readString(restored.resolve("b.txt")));
            assertEquals(List.of(secretVersion),store.list(secret));
            assertTrue(Files.isRegularFile(ws.resolve(".journal/versions/objects").resolve(orphan.hash())));
        }finally{prefs.removeNode();}
    }
    @Test void backupFailsBeforePublishingIfReferencedObjectDamaged()throws Exception{
        Path ws=Files.createDirectory(root.resolve("workspace"));
        Path f=Files.writeString(ws.resolve("work.txt"),"working file");
        var store=new VersionStore(ws);var saved=store.save(f,"version");
        Path obj=ws.resolve(".journal/versions/objects").resolve(saved.hash());
        Files.writeString(obj,"corrupt file");
        var prefs=Preferences.userRoot().node("orbita-backup-test-"+UUID.randomUUID());
        try{
            var engine=new WorkspaceArchive(prefs,root);Path archive=root.resolve("backup.zip");
            assertThrows(IOException.class,()->engine.create(archive,ws,true));
            assertFalse(Files.exists(archive));assertEquals("working file",Files.readString(f));
        }finally{prefs.removeNode();}
    }
    @Test void restoreRejectsMissingObjectEvenWhenArchiveChecksumsMatch()throws Exception{
        Path ws=Files.createDirectory(root.resolve("workspace"));
        Path f=Files.writeString(ws.resolve("work.txt"),"working file");
        var saved=new VersionStore(ws).save(f,"version");
        var prefs=Preferences.userRoot().node("orbita-backup-test-"+UUID.randomUUID());
        try{
            var engine=new WorkspaceArchive(prefs,root);Path archive=root.resolve("backup.zip"),bad=root.resolve("bad.zip");
            engine.create(archive,ws,true);
            String missing="workspace/.journal/versions/objects/"+saved.hash();
            try(var z=new ZipFile(archive.toFile());var out=new ZipOutputStream(Files.newOutputStream(bad))){
                var manifest=new Properties();
                try(var in=z.getInputStream(z.getEntry("manifest.properties"))){manifest.load(in);}
                manifest.remove(missing);
                for(var entry:Collections.list(z.entries())){
                    if(entry.getName().equals(missing)||entry.getName().equals("manifest.properties"))continue;
                    out.putNextEntry(new ZipEntry(entry.getName()));
                    try(var in=z.getInputStream(entry)){in.transferTo(out);}out.closeEntry();
                }
                out.putNextEntry(new ZipEntry("manifest.properties"));manifest.store(out,"fixture");out.closeEntry();
            }
            assertThrows(IOException.class,()->engine.verify(bad));
            Path restored=root.resolve("restore");assertThrows(IOException.class,()->engine.restoreWorkspace(bad,restored));
            assertFalse(Files.exists(restored));
        }finally{prefs.removeNode();}
    }
}
