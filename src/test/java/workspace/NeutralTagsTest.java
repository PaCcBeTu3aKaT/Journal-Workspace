package workspace;
import java.nio.file.*;import java.util.*;import org.junit.jupiter.api.Test;import org.junit.jupiter.api.io.TempDir;import static org.junit.jupiter.api.Assertions.*;
class NeutralTagsTest {
 @TempDir Path temp;
 @Test void migrateLegacyStatusLabelsWithoutLosingColorOrCustomLabels()throws Exception{var store=new WorkspaceStore(temp);Path a=Files.writeString(temp.resolve("a.txt"),"a"),b=Files.writeString(temp.resolve("b.txt"),"b");store.mark("tag",b,"custom:#abcdef:Мой тег");var index=temp.resolve(".journal/index.properties");Properties props=new Properties();try(var in=Files.newInputStream(index)){props.load(in);}String key="tag."+Disk.key("a.txt");props.setProperty(key,"a.txt");props.setProperty("value."+key,"Выполнено");try(var out=Files.newOutputStream(index)){props.store(out,"");}var reopened=new WorkspaceStore(temp);assertEquals("custom:#8bb59b:Зелёная",reopened.marks("tag").get(a));assertEquals("custom:#abcdef:Мой тег",reopened.marks("tag").get(b));try(var in=Files.newInputStream(index)){props.clear();props.load(in);}assertEquals("Выполнено",props.getProperty("legacy.value."+key));assertEquals("a",Files.readString(a));}
}
