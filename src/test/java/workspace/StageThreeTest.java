package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.javajournal.core.model.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class StageThreeTest {
    @TempDir Path root;
    private Homework task(LocalDate date){return new Homework("id29","Python","Урок №29","",date,"",HomeworkStatus.pending,null,"");}
    @Test void matchesSubjectRootAndExplicitProjectWithoutTeacherOrWrongNumber()throws Exception{
        Path subject=Files.createDirectories(root.resolve("Python"));Path teacher=Files.createDirectories(subject.resolve("Материалы преподавателя"));
        Path common=Files.createDirectories(root.resolve("Проект"));Path other=Files.createDirectories(root.resolve("Java"));
        Path match=Files.writeString(subject.resolve("hw_29.py"),"ok");Path bound=Files.writeString(common.resolve("work.py"),"ok");
        Files.writeString(subject.resolve("hw_129.py"),"no");Files.writeString(teacher.resolve("hw_29.py"),"no");Files.writeString(other.resolve("hw_29.py"),"no");
        Path token=Files.writeString(common.resolve("token.txt"),"no");
        var result=AssignmentMatcher.find(root,task(null),List.of(common,teacher,token));
        assertEquals(List.of(bound,match),result.stream().map(AssignmentMatcher.Match::path).toList());
    }
    @Test void duplicateMatchingUsesBytesNotNameOrIndex()throws Exception{
        Path section=Files.createDirectories(root.resolve("Python/Материалы преподавателя"));Path incoming=Files.writeString(root.resolve("incoming.txt"),"abc");
        Path different=Files.writeString(section.resolve("incoming.txt"),"xyz");Path identical=Files.writeString(section.resolve("renamed.txt"),"abc");
        assertEquals(identical,AttachmentDuplicates.find(section,incoming,Disk.hash(incoming)));Files.delete(identical);
        assertNull(AttachmentDuplicates.find(section,incoming,Disk.hash(incoming)));assertEquals("xyz",Files.readString(different));
    }
    @Test void duplicateIsIndexedAndExistingDifferentContentPreserved()throws Exception{
        var store=new WorkspaceStore(root);var h=task(null);var a=new Homework.Attachment("https://example.test/1","material.txt");
        Path section=Files.createDirectories(root.resolve("Python/Материалы преподавателя"));Path existing=Files.writeString(section.resolve("material.txt"),"my edited material");
        Path duplicate=Files.writeString(section.resolve("copy.txt"),"# Демонстрационный материал\n# "+h.title()+"\nprint('Personal Workspace')\n");
        assertTrue(store.download(null,h,a,false,false,false).startsWith("Пропущено:"));assertEquals(duplicate,store.attachmentPath(h,a,false));
        assertEquals("my edited material",Files.readString(existing));assertEquals(duplicate,new WorkspaceStore(root).attachmentPath(h,a,false));
    }
    @Test void changedDeadlineIsNotSuppressedByOldPersonalReminder()throws Exception{
        var store=new AcademicStore(root);var day=LocalDate.of(2028,4,10);store.sync(List.of(task(day)));
        store.reminder(store.events().getFirst(),day.minusDays(1).atTime(10,0));
        assertEquals(1,store.dueReminders(day.minusDays(1).atTime(10,0)).size());
        assertTrue(store.dueReminders(day.atTime(8,0)).isEmpty());
        store.sync(List.of(task(day.plusDays(3))));
        assertEquals(List.of("official:id29"),store.dueReminders(day.plusDays(2).atTime(10,0)).stream().map(AcademicStore.Event::id).toList());
    }
    @Test void explicitReminderEditAndReenableRearms()throws Exception{
        var s=new AcademicStore(root);var day=LocalDate.of(2028,4,10);var e=s.reminder(null,day.atTime(9,0));
        assertEquals(1,s.dueReminders(day.atTime(9,0)).size());s.put(e.completed(true));assertTrue(s.dueReminders(day.atTime(10,0)).isEmpty());
        s.put(e.completed(false));assertEquals(1,s.dueReminders(day.atTime(10,0)).size());
        assertTrue(new AcademicStore(root).dueReminders(day.atTime(10,1)).isEmpty());
    }
    @Test void partialServerListPreservesDeadlineAndPersonalPlan()throws Exception{
        var s=new AcademicStore(root);var day=LocalDate.of(2028,4,10);var h=task(day);s.sync(List.of(h));s.plan(s.events().getFirst(),day.minusDays(2));
        var snapshot=new ru.javajournal.core.api.TopAcademySource.HomeworkSnapshot(List.of(),false);s.sync(snapshot.merge(List.of(h)));assertEquals(2,s.events().size());
        s.sync(new ru.javajournal.core.api.TopAcademySource.HomeworkSnapshot(List.of(),true).merge(List.of(h)));assertEquals(1,s.events().size());assertEquals(AcademicStore.Kind.PLAN,s.events().getFirst().kind());
    }
}
