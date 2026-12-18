package workspace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;
class Refinement07Test {
 @TempDir Path temp;
 @Test void zipUpdateAndRejectedDuplicateAreTransactional()throws Exception {
   Path zip=temp.resolve("sample.zip");try(var out=new ZipOutputStream(Files.newOutputStream(zip))){out.putNextEntry(new ZipEntry("folder/a.txt"));out.write("old".getBytes());out.closeEntry();}
   Path file=Files.writeString(temp.resolve("new.txt"),"new");ArchiveEditing.rewrite(zip,Map.of("folder/","renamed/"),Set.of(),List.of(new ArchiveEditing.Input(file,"renamed/new.txt")));
   try(var z=new ZipFile(zip.toFile())){assertNotNull(z.getEntry("renamed/a.txt"));assertNotNull(z.getEntry("renamed/new.txt"));assertNull(z.getEntry("folder/a.txt"));}
   byte[] snapshot=Files.readAllBytes(zip);assertThrows(Exception.class,()->ArchiveEditing.rewrite(zip,Map.of(),Set.of(),List.of(new ArchiveEditing.Input(file,"renamed/new.txt"))));assertArrayEquals(snapshot,Files.readAllBytes(zip));
   ArchiveEditing.rewrite(zip,Map.of(),Set.of("renamed/"),List.of());try(var z=new ZipFile(zip.toFile())){assertEquals(0,z.size());}
 }
 @Test void noteHistoryAndTrashSurviveReload()throws Exception{
   var store=new AcademicStore(temp);var n=new AcademicStore.Note("n","Test","first","","","file-text",false,"2026-12-14T01:00:00Z");store.put(n);var second=new AcademicStore.Note("n","Test","second","","","file-text",false,"2026-12-14T02:00:00Z");store.put(second);store.deleteNote("n");
   var history=new NoteVersions(temp);assertEquals("first",history.forNote("n").getLast().note().body());assertEquals("second",history.trash(new AcademicStore(temp).notes()).getFirst().note().body());store.put(second);assertTrue(history.trash(store.notes()).isEmpty());assertFalse(ChangeJournal.read(temp).isEmpty());
 }
 @Test void pdfBookmarksResolveToRealPages()throws Exception{
   Path file=temp.resolve("bookmarks.pdf");try(var doc=new org.apache.pdfbox.pdmodel.PDDocument()){
    doc.addPage(new org.apache.pdfbox.pdmodel.PDPage());var second=new org.apache.pdfbox.pdmodel.PDPage();doc.addPage(second);
    var tree=new org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline();doc.getDocumentCatalog().setDocumentOutline(tree);var bookmark=new org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem();bookmark.setTitle("Вторая страница");bookmark.setDestination(second);tree.addLast(bookmark);doc.save(file.toFile());}
   var list=PdfPreview.bookmarks(file);assertEquals(1,list.size());assertEquals(2,list.getFirst().page());assertEquals("Вторая страница",list.getFirst().title());
 }
 @Test void stageArchiveFolderForSystemDrag()throws Exception{
   Path file=temp.resolve("folder.zip");try(var out=new ZipOutputStream(Files.newOutputStream(file))){out.putNextEntry(new ZipEntry("nested/folder/file.txt"));out.write("data".getBytes());out.closeEntry();}
   Path target=Files.createDirectory(temp.resolve("staging"));var staged=ArchivePreview.stage(file,List.of("nested/folder/"),target);assertEquals(List.of(target.resolve("folder")),staged);assertEquals("data",Files.readString(staged.getFirst().resolve("file.txt")));
 }
}
