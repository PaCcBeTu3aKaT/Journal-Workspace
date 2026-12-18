package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class StageFourFiveTest {
    @TempDir Path temp;

    @Test void undoRejectsAncestorSymlinkIntoProtectedData() throws Exception {
        var ws=new WorkspaceStore(temp);
        Path dir=Files.createDirectory(temp.resolve("ordinary"));
        Path file=Files.writeString(dir.resolve("file.txt"),"same");
        var history=new OperationHistory();
        history.created(file);
        Files.delete(file);Files.delete(dir);
        Path protectedFile=Files.writeString(temp.resolve(".journal/file.txt"),"same");
        try { Files.createSymbolicLink(dir,temp.resolve(".journal")); }
        catch (IOException|UnsupportedOperationException|SecurityException ex) { assumeTrue(false,"Symlinks unavailable"); }
        assertThrows(IOException.class,()->history.undo(ws));
        assertEquals("same",Files.readString(protectedFile));
        assertTrue(history.canUndo());
    }

    private Path zip(String name,String... entries)throws IOException {
        Path file=temp.resolve(name);
        try(var out=new ZipOutputStream(Files.newOutputStream(file))){
            for(String entry:entries){out.putNextEntry(new ZipEntry(entry));if(!entry.endsWith("/"))out.write(7);out.closeEntry();}
        }return file;
    }
    @Test void archiveRejectsFileDirectoryCollisionWithoutChangingOriginal() throws Exception {
        Path archive=zip("original.zip","a");
        String hash=Disk.hash(archive);
        Path file=Files.writeString(temp.resolve("source.txt"),"content");
        assertThrows(IOException.class,()->ArchiveEditing.rewrite(archive,Map.of(),Set.of(),List.of(new ArchiveEditing.Input(file,"a/b"))));
        assertEquals(hash,Disk.hash(archive));
    }
    @Test void archiveRejectsPortableDirectoryCollisionWithoutChangingOriginal() throws Exception {
        Path archive=zip("original.zip","A/x");
        String hash=Disk.hash(archive);
        Path file=Files.writeString(temp.resolve("source.txt"),"content");
        assertThrows(IOException.class,()->ArchiveEditing.rewrite(archive,Map.of(),Set.of(),List.of(new ArchiveEditing.Input(file,"a/y"))));
        assertEquals(hash,Disk.hash(archive));
    }
    @Test void explicitDirectoryAfterImplicitDirectoryIsValid() throws Exception {
        var tree=new ArchivePaths();tree.add("a/x",false);tree.add("a/",true);tree.add("a/y",false);
        assertThrows(IOException.class,()->tree.add("a/",true));
    }
    @Test void parallelNoteFolderWritersDoNotLoseEntries() throws Exception {
        Files.createDirectory(temp.resolve(".journal"));
        try(var executor=Executors.newFixedThreadPool(8)){
            List<Future<?>> writes=new ArrayList<>();
            for(int i=0;i<32;i++){String name="Folder "+i;writes.add(executor.submit(()->{new NoteFolders(temp).add(name);return null;}));}
            for(var write:writes)write.get();
        }
        assertEquals(32,new NoteFolders(temp).all().size());
    }

    @Test void damagedLocalRevisionCacheIsRecoveredFromVerifiedRemote() throws Exception {
        Path pc=Files.createDirectory(temp.resolve("pc"));
        var remote=new WorkSyncTest.Remote(temp.resolve("cloud"));
        Path file=Files.writeString(pc.resolve("work.txt"),"one");
        new WorkSync(pc,"test",remote).sync();
        Path manifest;
        try(var paths=Files.walk(pc.resolve(".journal"))){manifest=paths.filter(p->p.getFileName().toString().matches("r-[0-9a-f]{64}\\.json")).findFirst().orElseThrow();}
        Files.writeString(manifest,"damaged");
        int before=remote.downloads;
        assertEquals(0,new WorkSync(pc,"test",remote).sync().uploaded());
        assertEquals(before+1,remote.downloads);
        assertEquals("one",Files.readString(file));
        assertNotEquals("damaged",Files.readString(manifest));
    }
    @Test void corruptRemoteRevisionNeverBecomesLocalCache() throws Exception {
        Path pc=Files.createDirectory(temp.resolve("pc")),mac=Files.createDirectory(temp.resolve("mac"));
        var remote=new WorkSyncTest.Remote(temp.resolve("cloud"));
        Files.writeString(pc.resolve("work.txt"),"one");
        new WorkSync(pc,"test",remote).sync();
        Path manifest;
        try(var files=Files.list(remote.folder)){manifest=files.filter(p->p.getFileName().toString().startsWith("r-")).findFirst().orElseThrow();}
        String good=Files.readString(manifest);Files.writeString(manifest,"damaged");
        var sync=new WorkSync(mac,"test",remote);
        assertThrows(IOException.class,sync::sync);
        assertFalse(Files.exists(mac.resolve("work.txt")));
        Files.writeString(manifest,good);
        assertEquals(1,sync.sync().downloaded());
        assertEquals("one",Files.readString(mac.resolve("work.txt")));
    }
    @Test void conflictingFileAndFolderStopBeforeAnyDownload() throws Exception {
        Path pc=Files.createDirectory(temp.resolve("pc")),mac=Files.createDirectory(temp.resolve("mac"));
        var remote=new WorkSyncTest.Remote(temp.resolve("cloud"));
        Files.writeString(pc.resolve("a.txt"),"remote");Files.writeString(pc.resolve("z"),"file");
        new WorkSync(pc,"test",remote).sync();
        Files.createDirectory(mac.resolve("z"));Files.writeString(mac.resolve("z/local.txt"),"local");
        assertThrows(IOException.class,()->new WorkSync(mac,"test",remote).sync());
        assertFalse(Files.exists(mac.resolve("a.txt")));
        assertEquals("local",Files.readString(mac.resolve("z/local.txt")));
    }
    @Test void scannerHandlesMoreThanFormer2000FileLimit() throws Exception {
        for(int i=0;i<2001;i++)Files.writeString(temp.resolve("file"+i+".txt"),"");
        assertEquals(2001,SyncPaths.scan(temp).size());
    }
    @Test void paginatedListingHandlesMoreThan100Pages() throws Exception {
        var result=CloudDrive.collectPages(cursor->{
            int i=cursor.isBlank()?0:Integer.parseInt(cursor);
            return new FileProvider.Page(List.of(new FileProvider.Entry("id"+i,"name"+i,false,0,"","",false)),i==120?"":Integer.toString(i+1));
        });
        assertEquals(121,result.size());
    }
    @Test void paginatedListingRejectsRepeatedCursorOrObject() {
        assertThrows(IOException.class,()->CloudDrive.collectPages(cursor->new FileProvider.Page(List.of(),"same")));
        var item=new FileProvider.Entry("id","name",false,0,"","",false);
        assertThrows(IOException.class,()->CloudDrive.collectPages(cursor->new FileProvider.Page(List.of(item),cursor.isBlank()?"next":"")));
    }
}
