package workspace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class FileOperationsTest {
 @TempDir Path temp;
 @Test void moveRootFileAndFolder() throws Exception {
  var store=new WorkspaceStore(temp);Path file=Files.writeString(temp.resolve("тест.txt"),"hello"),folder=Files.createDirectory(temp.resolve("Работа")),dest=Files.createDirectory(temp.resolve("Назначение"));Files.writeString(folder.resolve("data.txt"),"data");
  var result=FileOperations.transfer(store,dest,List.of(file,folder),true);
  assertEquals(2,result.completed().size());assertFalse(Files.exists(file));assertFalse(Files.exists(folder));assertEquals("hello",Files.readString(dest.resolve("тест.txt")));assertEquals("data",Files.readString(dest.resolve("Работа/data.txt")));
 }
 @Test void copyKeepsSourceAndCollision() throws Exception {
  var store=new WorkspaceStore(temp);Path file=Files.writeString(temp.resolve("x.txt"),"one"),dest=Files.createDirectory(temp.resolve("dest"));Files.writeString(dest.resolve("x.txt"),"two");
  assertEquals(1,FileOperations.transfer(store,dest,List.of(file),false).completed().size());assertEquals("one",Files.readString(file));assertEquals("two",Files.readString(dest.resolve("x.txt")));try(var ls=Files.list(dest)){assertEquals(2,ls.count());}
 }
 @Test void rootTrashAndRejection() throws Exception {
  var store=new WorkspaceStore(temp);Path a=Files.writeString(temp.resolve("a.txt"),"a"),b=Files.writeString(temp.resolve("b.txt"),"b"),bin=Files.createDirectory(temp.resolve("test-bin"));
  var r=FileOperations.trash(store,List.of(a,b),p->{if(p.equals(b))return false;Files.move(p,bin.resolve(p.getFileName()));return true;});
  assertEquals(List.of(a),r.completed());assertEquals(List.of(b),r.failed());assertTrue(Files.exists(bin.resolve("a.txt")));assertTrue(Files.exists(b));
 }
 @Test void metadataAndRecursiveMoveProtected() throws Exception {
  var store=new WorkspaceStore(temp);Path a=Files.createDirectory(temp.resolve("a")),b=Files.createDirectory(a.resolve("b"));assertEquals(List.of(a),FileOperations.transfer(store,b,List.of(a),true).failed());assertTrue(Files.exists(b));
  assertEquals(2,FileOperations.trash(store,List.of(temp,temp.resolve(".journal")),p->{fail("protected path reached backend");return true;}).failed().size());
 }
 @Test void partialMoveKeepsFailedItems() throws Exception {
  var store=new WorkspaceStore(temp);Path a=Files.writeString(temp.resolve("a.txt"),"a"),missing=temp.resolve("missing.txt"),dest=Files.createDirectory(temp.resolve("dest"));var r=FileOperations.transfer(store,dest,List.of(a,missing),true);assertEquals(List.of(a),r.completed());assertEquals(List.of(missing),r.failed());assertTrue(Files.exists(dest.resolve("a.txt")));
 }
}
