package workspace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class VersionsGitTest {
    @TempDir Path temp;
    @Test void binaryHistoryRestoresAndFollowsRename()throws Exception{
        WorkspaceStore ws=new WorkspaceStore(temp);Path a=temp.resolve("example.pptx");byte[] before={0,1,2,-1},after={3,4,0};Files.write(a,before);var store=new VersionStore(temp);var v=store.save(a,"Первый");assertEquals(v,store.save(a,"Без изменений"));Files.write(a,after);store.save(a,"Второй");Path b=temp.resolve("new.pptx");Files.move(a,b);ws.moved(a,b);assertEquals(2,store.list(b).size());store.restore(b,v);assertArrayEquals(before,Files.readAllBytes(b));assertEquals(3,store.list(b).size());Path copy=temp.resolve("copy.pptx");store.export(b,v,copy);assertArrayEquals(before,Files.readAllBytes(copy));try(var files=Files.list(temp.resolve(".journal/versions/objects"))){assertEquals(2,files.count());}
    }
    @Test void gitCommitBinarySelectAndBranches()throws Exception{
        Path root=Files.createDirectory(temp.resolve("repo")),ppt=root.resolve("work.pptx"),other=root.resolve("other.txt");Files.write(ppt,new byte[]{1,2,0});Files.writeString(other,"new");try(LocalGit git=LocalGit.init(root)){var c=git.commit(List.of("work.pptx"),"presentation","Student","student@example.test");assertEquals(1,git.history().size());assertEquals(c.id(),git.history().getFirst().id());assertEquals(List.of("other.txt"),git.changes().stream().map(LocalGit.Change::path).toList());git.commit(List.of("other.txt"),"text","Student","student@example.test");git.createBranch("alternate");git.checkout("alternate");Files.write(ppt,new byte[]{3,4,0});assertThrows(IOException.class,()->git.checkout("main"));git.commit(List.of("work.pptx"),"edit","Student","student@example.test");git.checkout("main");assertArrayEquals(new byte[]{1,2,0},Files.readAllBytes(ppt));Files.delete(ppt);git.commit(List.of("work.pptx"),"remove","Student","student@example.test");assertTrue(git.changes().isEmpty());}
    }
    @Test void sqliteNativeDriverLoadsAndTransactionsWork()throws Exception{
        try(var c=java.sql.DriverManager.getConnection("jdbc:sqlite:"+temp.resolve("db.sqlite"));var s=c.createStatement()){s.execute("create table files (path text primary key, hash text)");c.setAutoCommit(false);s.execute("insert into files values ('work.pptx','abc')");c.rollback();try(var r=s.executeQuery("select count(*) from files")){assertTrue(r.next());assertEquals(0,r.getInt(1));}}
    }
}
