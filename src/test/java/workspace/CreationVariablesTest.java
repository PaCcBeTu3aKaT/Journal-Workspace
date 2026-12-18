package workspace;
import java.nio.file.*;import java.util.*;import org.junit.jupiter.api.*;import org.junit.jupiter.api.io.TempDir;import static org.junit.jupiter.api.Assertions.*;
class CreationVariablesTest {
 @TempDir Path temp;
 @Test void literalVariablesAndNoOverwrite() throws Exception {Path root=Files.createDirectory(temp.resolve("root")), template=temp.resolve("sample.md");Files.writeString(template,"${project} ${author} ${date} ${unknown}");Files.writeString(root.resolve("sample.md"),"existing");Path output=CreationTemplates.fromTextTemplate(root,root,template,Map.of("project","$5\\test","author","Иван","date","2026-12-14"));assertEquals("$5\\test Иван 2026-12-14 ${unknown}",Files.readString(output));assertEquals("existing",Files.readString(root.resolve("sample.md")));assertEquals("${project} ${author} ${date} ${unknown}",Files.readString(template));assertFalse(CreationTemplates.supportsVariables(temp.resolve("file.docx")));}
}
