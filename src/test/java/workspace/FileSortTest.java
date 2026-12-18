package workspace;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class FileSortTest{
 @Test void foldersFirstAndSortOrders(){var folder=new FxWorkspace.FileEntry(Path.of("zzz"),true,0,9);var a=new FxWorkspace.FileEntry(Path.of("a.txt"),false,7,5);var b=new FxWorkspace.FileEntry(Path.of("b.java"),false,2,8);var entries=new ArrayList<>(List.of(b,a,folder));entries.sort(FxWorkspace.fileComparator("Имя",false));assertEquals(List.of(folder,a,b),entries);entries.sort(FxWorkspace.fileComparator("Размер",false));assertEquals(List.of(folder,b,a),entries);entries.sort(FxWorkspace.fileComparator("Дата изменения",true));assertEquals(List.of(folder,b,a),entries);entries.sort(FxWorkspace.fileComparator("Тип",false));assertEquals(List.of(folder,b,a),entries);entries.sort(FxWorkspace.fileComparator("Имя",true));assertEquals(List.of(folder,b,a),entries);}
}
