package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class EditorFilesTest {
    @TempDir Path root;
    @Test void preservesBomAndCrLf() throws Exception {
        Path p=Files.writeString(root.resolve("пример.py"),"\ufeffa\r\nb\r\n");
        var s=EditorFiles.read(root,p);assertEquals("a\nb\n",s.text());
        var saved=EditorFiles.save(root,p,s,"а\nб\n");assertEquals("\ufeffа\r\nб\r\n",Files.readString(p));assertEquals("а\nб\n",saved.text());
    }
    @Test void doesNotOverwriteExternallyEditedFile() throws Exception {
        Path p=Files.writeString(root.resolve("file.txt"),"original");var s=EditorFiles.read(root,p);Files.writeString(p,"external");
        assertThrows(EditorFiles.Conflict.class,()->EditorFiles.save(root,p,s,"draft"));assertEquals("external",Files.readString(p));
        EditorFiles.save(root,p,EditorFiles.read(root,p),"draft");assertEquals("draft",Files.readString(p));
    }
    @Test void refusesMissingFileAndProtectedDirectory() throws Exception {
        Path p=Files.writeString(root.resolve("file.txt"),"original");var s=EditorFiles.read(root,p);Files.delete(p);assertThrows(IOException.class,()->EditorFiles.save(root,p,s,"draft"));assertFalse(Files.exists(p));
        Path internal=Files.createDirectory(root.resolve(".journal"));Path data=Files.writeString(internal.resolve("secret.txt"),"internal");assertThrows(IOException.class,()->EditorFiles.read(root,data));
    }
    @Test void rejectsBinaryInvalidUtf8AndLargeFiles() throws Exception {
        Path p=root.resolve("test.txt");Files.write(p,new byte[]{0,1,2});assertThrows(IOException.class,()->EditorFiles.read(root,p));Files.write(p,new byte[]{(byte)0xff});assertThrows(IOException.class,()->EditorFiles.read(root,p));
        Files.write(p,new byte[EditorFiles.LIMIT+1]);assertThrows(IOException.class,()->EditorFiles.read(root,p));
    }
    @Test void doesNotFollowSymbolicLinks() throws Exception {
        Path p=Files.writeString(root.resolve("file.txt"),"safe");Path link=root.resolve("link.txt");try{Files.createSymbolicLink(link,p);}catch(UnsupportedOperationException|IOException e){org.junit.jupiter.api.Assumptions.assumeTrue(false,"Symbolic links unsupported: "+e);}
        assertThrows(IOException.class,()->EditorFiles.read(root,link));
        Path folder=Files.createDirectory(root.resolve("folder"));Files.writeString(folder.resolve("file.txt"),"safe");Path alias=root.resolve("alias");Files.createSymbolicLink(alias,folder);assertThrows(IOException.class,()->EditorFiles.read(root,alias.resolve("file.txt")));
    }
    @Test void javaProcessOutputsAndReportsExit()throws Exception{
        Path p=Files.writeString(root.resolve("Test.java"),"class Test { public static void main(String[] args) { System.out.println(\"hello from Java\"); }}");var runner=new EditorProcess();runner.start(EditorFiles.command(p),root);try{awaitDone(runner);String result=runner.drain();assertTrue(result.contains("hello from Java"),result);assertTrue(result.contains("Код завершения: 0"),result);}finally{runner.stop();}
    }
    @Test void stopsProcessEvenDuringStartup()throws Exception{
        Path p=Files.writeString(root.resolve("Test.java"),"class Test { public static void main(String[] args) throws Exception { Thread.sleep(60000); }}");var runner=new EditorProcess();runner.start(EditorFiles.command(p),root);runner.stop();awaitDone(runner);
    }
    static void awaitDone(EditorProcess p)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);while(!p.done()&&System.nanoTime()<end)Thread.sleep(25);assertTrue(p.done(),"process did not finish");}
}
