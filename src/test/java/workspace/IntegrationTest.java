package workspace;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class IntegrationTest {
    @TempDir Path root;
    @Test void documentBaseline() throws Exception {
        Path doc=Files.writeString(root.resolve("пример.md"),"один");
        Path hidden=Files.writeString(Files.createDirectory(root.resolve(".private")).resolve("hidden.txt"),"secret");
        Path ignored=Files.writeString(root.resolve("key.pem"),"secret");
        var store=new VersionStore(root);
        var errors=new java.util.concurrent.ConcurrentLinkedQueue<Exception>();
        try(var watcher=new VersionWatcher(root,errors::add,true)){
            for(int i=0;i<80&&store.list(doc).isEmpty();i++)Thread.sleep(100);
            assertTrue(errors.isEmpty(),errors.toString());
            assertEquals(List.of(doc),store.trackedPaths());
            Files.writeString(doc,"другое");
            for(int i=0;i<80&&store.list(doc).size()<2;i++)Thread.sleep(100);
            assertEquals(2,store.list(doc).size());
            assertEquals(List.of(doc),store.trackedPaths());
        }
    }
    @Test void externalPreview() throws Exception {
        Path doc=Files.writeString(root.resolve("выбрано.txt"),"пример");
        assertEquals(doc,FxWorkspace.selectedAttachment(doc));
        assertThrows(java.io.IOException.class,()->FxWorkspace.selectedAttachment(root));
        assertThrows(java.io.IOException.class,()->FxWorkspace.selectedAttachment(root.resolve("removed")));
        if(!TerminalTransport.windows()){
            Path link=Files.createSymbolicLink(root.resolve("link"),doc);
            assertThrows(java.io.IOException.class,()->FxWorkspace.selectedAttachment(link));
        }
    }
    @Test void shellInput() throws Exception {
        Assumptions.assumeTrue(Files.isExecutable(Path.of("/bin/sh")));
        try(var s=new TerminalSession(List.of("/bin/sh"),root,true)){
            assertTrue(s.send("echo $((316+101))\rexit\r"));
            for(int i=0;i<100&&!s.snapshot(0).done();i++)Thread.sleep(50);
            var view=s.snapshot(0);
            assertTrue(s.lineMode()&&view.done()&&view.error().isEmpty(),view.error());
            assertTrue(view.rows().stream().anyMatch(row->Arrays.stream(row).map(TerminalBuffer.Cell::text).collect(java.util.stream.Collectors.joining()).contains("417")));
        }
    }
}
