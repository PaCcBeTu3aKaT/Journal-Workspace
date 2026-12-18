package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class StageSixEightTest {
    @TempDir Path root;
    @Test void concurrentVersionsAcrossInstances()throws Exception{
        new WorkspaceStore(root);
        var pool=Executors.newFixedThreadPool(8);
        try{
            var jobs=new ArrayList<Future<?>>();
            for(int i=0;i<32;i++){
                Path p=Files.writeString(root.resolve("file"+i+".txt"),"unique"+i);
                jobs.add(pool.submit(()->{new VersionStore(root).save(p,"Test");return null;}));
            }
            for(var job:jobs)job.get(20,TimeUnit.SECONDS);
        }finally{pool.shutdownNow();}
        for(int i=0;i<32;i++)assertEquals(1,new VersionStore(root).list(root.resolve("file"+i+".txt")).size());
    }
    @Test void textComparisonAndBinaryRejection()throws Exception{
        Path file=Files.writeString(root.resolve("a.txt"),"первый\nстарый\n");
        var store=new VersionStore(root);
        var old=store.save(file,"Old");
        Files.writeString(file,"первый\nновый\nдобавлен\n");
        var next=store.save(file,"New");
        String diff=store.compareText(file,old,next);
        assertTrue(diff.contains("- старый"));assertTrue(diff.contains("+ новый"));assertTrue(diff.contains("+ добавлен"));
        assertEquals("Текст одинаковый",store.compareText(file,old,old));
        assertEquals("первый\nновый\nдобавлен\n",Files.readString(file));
        assertTrue(VersionDiff.supported(root.resolve("a.docx")));
        assertFalse(VersionDiff.supported(root.resolve("a.psd")));
        assertThrows(IOException.class,()->VersionDiff.compare(root.resolve("a.docx"),file,file));
        Path other=Files.writeString(root.resolve("other.txt"),"different");var unrelated=store.save(other,"Other");
        assertThrows(IOException.class,()->store.compareText(file,old,unrelated));
    }
    @Test void watcherVersionsExternalSaveWithoutTouchingOtherFiles()throws Exception{
        Path file=Files.writeString(root.resolve("tracked.txt"),"before");
        Path other=Files.writeString(root.resolve("untracked.txt"),"other");
        var store=new VersionStore(root);store.save(file,"Manual");
        var errors=new java.util.concurrent.CopyOnWriteArrayList<IOException>();
        try(var watcher=new VersionWatcher(root,errors::add)){
            Files.writeString(file,"after");
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);
            while(store.list(file).size()<2&&System.nanoTime()<deadline)Thread.sleep(100);
            assertEquals(2,store.list(file).size());assertEquals("Автоматическая версия",store.list(file).getFirst().description());
            assertEquals("after",Files.readString(file));assertTrue(store.list(other).isEmpty());assertTrue(errors.isEmpty(),errors.toString());
        }
    }
    @Test void gitCommitDiffIsReadOnly()throws Exception{
        Path folder=Files.createDirectory(root.resolve("repo"));
        Path f=Files.writeString(folder.resolve("x.txt"),"old\n");
        try(LocalGit g=LocalGit.init(folder)){
            var a=g.commit(List.of("x.txt"),"First","Student","student@example.test");
            assertTrue(g.commitDiff(a.id()).contains("+old"));
            Files.writeString(f,"new\n");var b=g.commit(List.of("x.txt"),"Second","Student","student@example.test");
            Files.writeString(f,"unsaved\n");
            String diff=g.commitDiff(b.id());assertTrue(diff.contains("-old"));assertTrue(diff.contains("+new"));
            assertEquals("unsaved\n",Files.readString(f));assertFalse(g.changes().isEmpty());
            assertThrows(IOException.class,()->g.commitDiff("HEAD"));
        }
    }
    @Test void pagedCloudRejectsDuplicateEntriesAndCursor()throws Exception{
        var item=new FileProvider.Entry("a","A",false,1,"","",false);
        var page=new FileProvider.Page(List.of(item),"next");
        CloudExplorer.validatePage(page,Set.of(),Set.of(),"");
        assertThrows(IOException.class,()->CloudExplorer.validatePage(page,Set.of("a"),Set.of(),""));
        assertThrows(IOException.class,()->CloudExplorer.validatePage(page,Set.of(),Set.of("next"),"current"));
        assertThrows(IOException.class,()->CloudExplorer.validatePage(page,Set.of(),Set.of(),"next"));
    }
    private static final class TestDrive implements FileProvider{
        final Map<String,byte[]> files=new HashMap<>();boolean corrupt;
        public String rootId(){return "root";}public String label(){return "Test";}
        private Entry entry(String name){return new Entry(name,name,false,files.get(name).length,"","application/octet-stream",false);}
        public Page list(String parent,String cursor,boolean trash){return new Page(files.keySet().stream().map(this::entry).toList(),"");}
        public void download(Entry e,Path dest)throws IOException{Files.write(dest,files.get(e.name()),StandardOpenOption.CREATE_NEW);}
        public void upload(Path p,String parent,String name)throws IOException{if(files.containsKey(name))throw new IOException("Exists");byte[] value=Files.readAllBytes(p);if(corrupt)value[0]^=1;files.put(name,value);}
        public Entry mkdir(String p,String n)throws IOException{throw new IOException("Unexpected");}
        public void rename(Entry e,String n)throws IOException{throw new IOException("Unexpected");}
        public void trash(Entry e){throw new AssertionError("Must not delete source");}
        public void restore(Entry e)throws IOException{throw new IOException("Unexpected");}
        public void copy(Entry e,String p,String n)throws IOException{throw new IOException("Unexpected");}
        public void move(Entry e,String p,String n)throws IOException{throw new IOException("Unexpected");}
    }
    @Test void cloudCopyChecksReadBackAndNeverDeletesSource()throws Exception{
        var source=new TestDrive();var target=new TestDrive();byte[] value={1,2,3};source.files.put("work.pdf",value);
        var entry=source.entry("work.pdf");
        CloudTransfer.copy(source,entry,target,"root");
        assertArrayEquals(value,target.files.get("work.pdf"));assertArrayEquals(value,source.files.get("work.pdf"));
        assertThrows(IOException.class,()->CloudTransfer.copy(source,entry,target,"root"));
        var bad=new TestDrive();bad.corrupt=true;
        assertThrows(IOException.class,()->CloudTransfer.copy(source,entry,bad,"root"));
        assertArrayEquals(value,source.files.get("work.pdf"));
    }
    @Test void fastHelperCannotBypassOutputLimit()throws Exception{
        String java=Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").startsWith("Windows")?"java.exe":"java").toString();
        Path source=Files.writeString(root.resolve("Burst.java"),"class Burst { public static void main(String[] args) { System.out.print(\"x\".repeat(3*1024*1024)); }}");
        assertThrows(IOException.class,()->PreviewProcess.run(List.of(java,source.toString()),15,null));
    }
    @Test void unchangedDirectoryResultIsReusedAndInvalidated()throws Exception{
        var index=new DirectoryIndex();var key=new DirectoryIndex.SortKey("","Имя",false);
        var order=FxWorkspace.fileComparator("Имя",false);
        Path a=Files.writeString(root.resolve("a.txt"),"a"),b=Files.writeString(root.resolve("b.txt"),"bb");
        var first=index.read(root,"",order,true,key);
        assertSame(first,index.read(root,"",order,false,key));
        assertEquals(1,index.read(root,"b.txt",order,false,key).size());
        var descending=new DirectoryIndex.SortKey("","Имя",true);
        assertEquals(b,index.read(root,"",FxWorkspace.fileComparator("Имя",true),false,descending).getFirst().path());
        Files.writeString(a,"changed");index.changed(root,Set.of(a));
        assertEquals(7,index.read(root,"",order,false,key).getFirst().size());
        Files.delete(b);index.changed(root,null);
        assertEquals(1,index.read(root,"",order,false,key).size());
    }
    @Test void startupMetricsStayInOriginalMode()throws Exception{
        var prefs=java.util.prefs.Preferences.userRoot().node("orbita-metrics-test-"+UUID.randomUUID());
        var previous=PerformancePolicy.mode();
        try{
            PerformanceMetrics.begin();PerformancePolicy.select(PerformancePolicy.Mode.ECONOMY,prefs);
            PerformanceMetrics.startup("window");
            PerformancePolicy.select(PerformancePolicy.Mode.FAST,prefs);
            PerformanceMetrics.startup("profile");
            assertFalse(PerformanceMetrics.summary(PerformancePolicy.Mode.ECONOMY).contains("Подготовка профиля: нет замера"));
        }finally{PerformancePolicy.select(previous,prefs);prefs.removeNode();}
    }
}
