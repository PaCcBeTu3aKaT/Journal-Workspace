package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import static org.junit.jupiter.api.Assertions.*;

class WorkspaceSafetyTest {
    @TempDir Path temp;
    @Test void unicodeNameBoundedWithoutSplittingSurrogate() {
        String safe=WorkspaceRules.safeName("😀".repeat(101));
        assertTrue(safe.getBytes(StandardCharsets.UTF_8).length<=180);
        assertEquals(0,safe.codePoints().filter(c->c>=0xD800&&c<=0xDFFF).count());
    }
    @Test void truncatedNameCannotBecomeEmpty() {
        assertEquals("Без названия",WorkspaceRules.safeName(".".repeat(110)+"x"));
    }
    @Test void windowsReservedNamesWithExtension() {
        assertEquals("_NUL.txt",WorkspaceRules.safeName("NUL.txt"));
        assertEquals("_COM¹",WorkspaceRules.safeName("COM¹"));
    }
    @Test void searchIsIndependentOfSystemLocale() {
        Locale old=Locale.getDefault();
        try {Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertTrue(WorkspaceRules.matches("IT","Активно","FILE","Все предметы","Все статусы","file"));
        } finally { Locale.setDefault(old); }
    }
    @Test void zipCannotContainItself() throws Exception {
        Path folder=Files.createDirectory(temp.resolve("folder"));
        Files.writeString(folder.resolve("file.txt"),"text");
        assertThrows(IOException.class,()->Disk.zip(folder,folder.resolve("inside.zip")));
        try(var stream=Files.list(folder)){assertEquals(1,stream.count());}
    }
    @Test void zipNeverOverwritesExistingFile() throws Exception {
        Path folder=Files.createDirectory(temp.resolve("folder"));
        Files.writeString(folder.resolve("file.txt"),"text");
        Path archive=Files.writeString(temp.resolve("existing.zip"),"keep");
        assertThrows(FileAlreadyExistsException.class,()->Disk.zip(folder,archive));
        assertEquals("keep",Files.readString(archive));
    }
    @Test void downloadFailurePreservesPrimaryErrorAndRunsCleanup() {
        DownloadPort port=new DownloadPort(){
            public String existingResult(){return "";}
            public File groupedDirectory(File base){return base;}
            public File fetch()throws IOException{throw new IOException("network");}
            public String originalName(File file){return file.getName();}
            public String publish(File file,File target,String name){throw new AssertionError();}
            public void finish()throws IOException{throw new IOException("cleanup");}
        };
        IOException e=assertThrows(IOException.class,()->DownloadService.download(port,temp.toFile(),"Test","Task",false,false,false));
        assertEquals("network",e.getMessage());assertEquals("cleanup",e.getSuppressed()[0].getMessage());
    }
}
