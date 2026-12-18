package workspace;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class AutomationRulesTest {
 @TempDir Path temp;
 @Test void previewCopyAndSkipConflicts()throws Exception{new WorkspaceStore(temp);Path dest=Files.createDirectory(temp.resolve("destination"));Path file=Files.writeString(temp.resolve("work.pdf"),"data");AutomationRules rules=new AutomationRules(temp);var enabled=new AutomationRules.Rule("test-1",true,"pdf",AutomationRules.Action.COPY,"destination");var disabled=new AutomationRules.Rule("test-2",false,"*",AutomationRules.Action.NOTIFY,"");rules.save(List.of(enabled,disabled));assertEquals(1,rules.run(file,true).completed());assertFalse(Files.exists(dest.resolve("work.pdf")));assertEquals(1,rules.run(file,false).completed());assertEquals("data",Files.readString(dest.resolve("work.pdf")));Files.writeString(file,"changed");assertEquals(0,rules.run(file,false).completed());assertEquals("data",Files.readString(dest.resolve("work.pdf")));assertFalse(rules.history().isEmpty());assertThrows(Exception.class,()->rules.save(List.of(new AutomationRules.Rule("escape",true,"*",AutomationRules.Action.COPY,".."))));assertEquals(List.of(enabled,disabled),rules.read());}
}
