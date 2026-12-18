package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.javajournal.core.model.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RefinementEightTest {
    @TempDir Path temp;
    @Test void profileHasStableIndependentIdAndMultipleLinks()throws Exception{
        Files.createDirectory(temp.resolve(".journal"));var profile=OrbitaProfile.open(temp);var linked=profile.bind(CloudOAuth.Provider.GOOGLE,"id1","Первый").bind(CloudOAuth.Provider.GOOGLE,"id2","Второй").bind(CloudOAuth.Provider.YANDEX,"id3","Третий");linked.save(temp);var loaded=OrbitaProfile.open(temp);assertEquals(profile.id(),loaded.id());assertEquals(3,loaded.accounts().size());assertEquals("id1",loaded.primaryId());assertEquals("id3",loaded.primary(CloudOAuth.Provider.YANDEX,"id3").primaryId());assertThrows(IllegalArgumentException.class,()->loaded.primary(CloudOAuth.Provider.GOOGLE,"missing"));
    }
    @Test void matcherExcludesWrongNumbersAndSecretsAndTeacherMaterials()throws Exception{
        Path own=WorkspaceRules.section(temp.toFile(),"Python",true).toPath();Files.createDirectories(own);Path teacher=WorkspaceRules.section(temp.toFile(),"Python",false).toPath();Files.createDirectories(teacher);for(String n:List.of("hw_29.py","hw_129.py","token_hw_29.py","string_utils.py","random.py"))Files.writeString(own.resolve(n),"test");Files.writeString(teacher.resolve("hw_29.py"),"test");var task=new Homework("42","Python","Урок №29 Модули","Создать string_utils.py",null,"",HomeworkStatus.pending,null,"");var matches=AssignmentMatcher.find(temp,task,List.of(own.resolve("random.py")));assertEquals(List.of("random.py","string_utils.py","hw_29.py"),matches.stream().map(m->m.path().getFileName().toString()).toList());
    }
    @Test void cloudNamesAndExportFormats()throws Exception{assertTrue(CloudDrive.README.contains("НЕ УДАЛЯЙТЕ"));assertNotEquals(CloudDrive.SYSTEM_NAME,CloudDrive.WORK_NAME);assertEquals("Таблица.xlsx",CloudDrive.exportName(new FileProvider.Entry("id","Таблица",false,-1,"","application/vnd.google-apps.spreadsheet",false)));assertThrows(java.io.IOException.class,()->CloudDrive.validateName("../file"));}
}
