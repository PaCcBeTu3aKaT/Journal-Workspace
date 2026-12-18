package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.eclipse.jgit.api.Git;
import static org.junit.jupiter.api.Assertions.*;

class StageTenContinuationTest {
    @TempDir Path root;

    private Path pdf(String name,int color)throws Exception {
        Path path=root.resolve(name);
        try(var doc=new PDDocument()){
            var page=new PDPage();doc.addPage(page);
            try(var c=new PDPageContentStream(doc,page)){
                c.beginText();c.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),12);
                c.newLineAtOffset(40,700);c.showText("Identical text");c.endText();
                c.setNonStrokingColor(new java.awt.Color(color));c.addRect(80,300,100,100);c.fill();
            }
            doc.save(path.toFile());
        }
        return path;
    }
    @Test void pdfDetectsGraphicChangeWithoutTextChange()throws Exception {
        var a=pdf("a.pdf",0xff0000);var b=pdf("b.pdf",0x0000ff);var same=pdf("same.pdf",0xff0000);
        String original=Disk.hash(a);
        String diff=VersionDiff.compare(a,a,b);
        assertTrue(diff.contains("- Страница 1 / изображение"),diff);
        assertTrue(diff.contains("+ Страница 1 / изображение"),diff);
        assertFalse(diff.contains("- Страница 1 / текст"),diff);
        assertTrue(VersionDiff.compare(a,a,same).contains("Извлечённое содержимое одинаково"));
        assertEquals(original,Disk.hash(a));
    }
    @Test void usageDeduplicatesAndReportsOnlyUnreferencedObjects()throws Exception{
        var store=new VersionStore(root);
        Path a=Files.writeString(root.resolve("a.txt"),"shared"),b=Files.writeString(root.resolve("b.txt"),"shared");
        var oldA=store.save(a,"old");var oldB=store.save(b,"old");
        Files.writeString(a,"new-a");store.save(a,"new");Files.writeString(b,"new-b");store.save(b,"new");
        store.remove(a,oldA);
        var first=store.storageUsage();assertEquals(3,first.referencedObjects());assertEquals(0,first.unreferencedObjects());assertEquals(16,first.referencedBytes());
        store.remove(b,oldB);
        var second=store.storageUsage();assertEquals(2,second.referencedObjects());assertEquals(1,second.unreferencedObjects());assertEquals(6,second.reclaimableBytes());
        assertTrue(Files.isRegularFile(root.resolve(".journal/versions/objects").resolve(oldA.hash())));
        assertEquals("new-a",Files.readString(a));assertEquals("new-b",Files.readString(b));
    }
    @Test void usageRefusesMissingReferencedObject()throws Exception{
        var store=new VersionStore(root);var f=Files.writeString(root.resolve("a.txt"),"content");
        var saved=store.save(f,"saved");
        Files.delete(root.resolve(".journal/versions/objects").resolve(saved.hash()));
        assertThrows(IOException.class,store::storageUsage);
        assertEquals("content",Files.readString(f));
    }
    @Test void remoteFetchAndFastForwardPreserveLocalChanges()throws Exception{
        Path bare=Files.createDirectory(root.resolve("bare.git"));
        Path source=Files.createDirectory(root.resolve("source"));
        Path local=root.resolve("local");
        try(var remote=Git.init().setBare(true).setInitialBranch("main").setDirectory(bare.toFile()).call();
            var seed=LocalGit.init(source)){
            Path file=Files.writeString(source.resolve("a.txt"),"first");
            String first=seed.commit(List.of("a.txt"),"First","User","u@example.test").id();
            try(var g=Git.open(source.toFile())){
                g.push().setRemote(bare.toString()).setRefSpecs(new org.eclipse.jgit.transport.RefSpec("refs/heads/main:refs/heads/main")).call();
            }
            try(var cloned=Git.cloneRepository().setURI(bare.toString()).setDirectory(local.toFile()).setBranch("main").call()){
                // Clone only builds a fixture, not a feature claim.
            }
            Files.writeString(file,"second");Files.writeString(source.resolve("incoming.txt"),"server");
            String second=seed.commit(List.of("a.txt","incoming.txt"),"Second","User","u@example.test").id();
            try(var g=Git.open(source.toFile())){g.push().setRemote(bare.toString()).setRefSpecs(new org.eclipse.jgit.transport.RefSpec("refs/heads/main:refs/heads/main")).call();}
            try(var g=LocalGit.open(local)){
                var selected=g.remotes().getFirst();assertEquals(second,g.fetchBranch(selected,"main"));
                assertEquals(first,g.history().getFirst().id());assertEquals("first",Files.readString(local.resolve("a.txt")));
                Files.writeString(local.resolve("a.txt"),"unsaved");
                assertThrows(IOException.class,()->g.pullFastForward(selected,"main"));assertEquals("unsaved",Files.readString(local.resolve("a.txt")));
                Files.writeString(local.resolve("a.txt"),"first");
                Files.createDirectories(local.resolve(".git/info"));Files.writeString(local.resolve(".git/info/exclude"),"incoming.txt\n");
                Path ignored=Files.writeString(local.resolve("incoming.txt"),"local ignored");
                assertThrows(IOException.class,()->g.pullFastForward(selected,"main"));
                assertEquals("local ignored",Files.readString(ignored));Files.delete(ignored);
                assertEquals(second,g.pullFastForward(selected,"main"));assertEquals("second",Files.readString(local.resolve("a.txt")));
                Files.writeString(local.resolve("a.txt"),"local");
                String localCommit=g.commit(List.of("a.txt"),"Local","User","u@example.test").id();
                Files.writeString(file,"third");seed.commit(List.of("a.txt"),"Third","User","u@example.test");
                try(var fixture=Git.open(source.toFile())){fixture.push().setRemote(bare.toString()).setRefSpecs(new org.eclipse.jgit.transport.RefSpec("refs/heads/main:refs/heads/main")).call();}
                assertThrows(IOException.class,()->g.pullFastForward(selected,"main"));
                assertEquals(localCommit,g.history().getFirst().id());assertEquals("local",Files.readString(local.resolve("a.txt")));
                assertThrows(IOException.class,()->g.fetchBranch(new LocalGit.Remote("origin","https://example.com/a/b"),"main"));
            }
        }
    }
}
