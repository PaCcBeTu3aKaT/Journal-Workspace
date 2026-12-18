package workspace;
import org.junit.jupiter.api.Test;import org.junit.jupiter.api.io.TempDir;import java.nio.file.*;import java.time.*;import java.util.*;import ru.javajournal.core.model.*;import static org.junit.jupiter.api.Assertions.*;
class HomeworkCacheTest {
 @TempDir Path temp;
 @Test void fullCacheRoundTrip()throws Exception {var store=new WorkspaceStore(temp);var h=new Homework("1","Java","Тест","Описание",LocalDate.of(2028,4,10),"Преподаватель",HomeworkStatus.done,12,"Комментарий","https://example.org/a","","Материалы.zip","","Ответ",1,List.of(new Homework.Attachment("https://example.org/a","Материалы.zip")),List.of());store.saveHomework(List.of(h));assertEquals(List.of(h),new WorkspaceStore(temp).cachedHomework());}
}
