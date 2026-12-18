package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.javajournal.core.model.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class AcademicStoreTest {
    @TempDir Path temp;
    private static Homework task(LocalDate date,HomeworkStatus status){return new Homework("hw-1","Python","Лабораторная","Описание",date,"",status,null,"");}
    private static AcademicStore.Event event(String id,AcademicStore.Kind kind,LocalDate date){return new AcademicStore.Event(id,kind,"Личная задача",date.toString(),"","Python","calendar","#AABBCC","Описание",false,"","","");}
    @Test void deadlineAndPlanAreIndependent()throws Exception{
        var s=new AcademicStore(temp);LocalDate due=LocalDate.of(2026,12,17);s.sync(List.of(task(due,HomeworkStatus.pending)));var official=s.events().getFirst();var plan=s.plan(official,due.minusDays(2));assertEquals(2,s.events().size());assertEquals(due,official.day());assertNotEquals(plan.id(),official.id());
        s.plan(official,due.minusDays(3));assertEquals(2,s.events().size());assertEquals(due.minusDays(3),s.events().stream().filter(e->e.kind()==AcademicStore.Kind.PLAN).findFirst().orElseThrow().day());
        assertThrows(IllegalArgumentException.class,()->s.delete(official.id()));assertThrows(IllegalArgumentException.class,()->s.put(official.at(due.plusDays(2))));
        s.sync(List.of(task(due.plusDays(1),HomeworkStatus.done)));var reloaded=new AcademicStore(temp);assertEquals(2,reloaded.events().size());assertEquals(due.plusDays(1),reloaded.events().stream().filter(AcademicStore.Event::official).findFirst().orElseThrow().day());assertEquals(due.minusDays(3),reloaded.events().stream().filter(e->e.kind()==AcademicStore.Kind.PLAN).findFirst().orElseThrow().day());assertTrue(reloaded.events().stream().filter(AcademicStore.Event::official).findFirst().orElseThrow().done());
    }
    @Test void missingRemoteDeadlineRemoved()throws Exception{var s=new AcademicStore(temp);s.sync(List.of(task(LocalDate.now(),HomeworkStatus.pending)));s.sync(List.of());assertTrue(s.events().isEmpty());assertTrue(s.cachedHomework().isEmpty());}
    @Test void appearanceAndLinksDoNotChangeServerDeadline()throws Exception{var s=new AcademicStore(temp);var date=LocalDate.of(2028,2,29);s.sync(List.of(task(date,HomeworkStatus.pending)));var id=s.events().getFirst().id();s.customizeOfficial(id,"gamepad-2","#AABBCC","файл.txt","note-1");s.sync(List.of(task(date,HomeworkStatus.review)));var event=s.events().getFirst();assertEquals(date,event.day());assertEquals("gamepad-2",event.icon());assertEquals("note-1",event.noteId());assertEquals("файл.txt",event.file());}
    @Test void notesAndLocalEventsPersistAndAreProfileScoped()throws Exception{var a=Files.createDirectory(temp.resolve("A"));var b=Files.createDirectory(temp.resolve("B"));var s=new AcademicStore(a);s.put(new AcademicStore.Note("note","Конспект","# Python\nТекст","Python","hw-1","file-text",true,Instant.now().toString()));s.put(event("personal",AcademicStore.Kind.TASK,LocalDate.of(2028,2,29)));var reloaded=new AcademicStore(a);assertEquals("# Python\nТекст",reloaded.notes().getFirst().body());assertEquals(LocalDate.of(2028,2,29),reloaded.events().getFirst().day());assertTrue(new AcademicStore(b).events().isEmpty());assertTrue(new AcademicStore(b).notes().isEmpty());reloaded.delete("personal");assertTrue(new AcademicStore(a).events().isEmpty());}
    @Test void reminderIsDeliveredOnceAndReschedulingRearms()throws Exception{var s=new AcademicStore(temp);LocalDate day=LocalDate.of(2026,12,15);var e=new AcademicStore.Event("reminder",AcademicStore.Kind.REMINDER,"Срок",day.toString(),"","","bell","","",false,"","","","09:30");s.put(e);assertTrue(s.dueReminders(day.atTime(9,29)).isEmpty());assertEquals(1,s.dueReminders(day.atTime(9,30)).size());s=new AcademicStore(temp);assertTrue(s.dueReminders(day.atTime(11,0)).isEmpty());s.put(e.at(day.plusDays(1)));assertEquals(1,s.dueReminders(day.plusDays(1).atTime(10,0)).size());}
    @Test void officialCannotBeReplacedWithPersonalRecord()throws Exception{var s=new AcademicStore(temp);s.sync(List.of(task(LocalDate.now(),HomeworkStatus.pending)));assertThrows(IllegalArgumentException.class,()->s.put(event("official:hw-1",AcademicStore.Kind.TASK,LocalDate.now())));}
    @Test void simultaneousOfficialRemindersAndServerChanges()throws Exception{
        LocalDate due=LocalDate.of(2028,4,10);var s=new AcademicStore(temp);var tasks=new ArrayList<Homework>();for(int i=0;i<20;i++)tasks.add(new Homework("id-"+i,"Java","Задание "+i,"",due,"",HomeworkStatus.pending,null,""));s.sync(tasks);assertTrue(s.dueReminders(due.minusDays(1).atTime(9,59)).isEmpty());assertEquals(20,s.dueReminders(due.minusDays(1).atTime(10,0)).size());s=new AcademicStore(temp);assertTrue(s.dueReminders(due.atTime(8,0)).isEmpty());
        s.sync(List.of(new Homework("id-0","Java","Сдано","",due.plusDays(2),"",HomeworkStatus.review,null,""),new Homework("id-1","Java","Проверено","",due.plusDays(2),"",HomeworkStatus.done,12,""),new Homework("id-2","Java","Перенесено","",due.plusDays(2),"",HomeworkStatus.pending,null,"")));assertEquals(3,s.events().size());assertEquals("Сдано",s.events().stream().filter(e->e.id().equals("official:id-0")).findFirst().orElseThrow().status());assertEquals("Проверено · 12",s.events().stream().filter(e->e.id().equals("official:id-1")).findFirst().orElseThrow().status());assertEquals(List.of("official:id-2"),s.dueReminders(due.plusDays(1).atTime(10,0)).stream().map(AcademicStore.Event::id).toList());
    }
    @Test void personalProjectIntervalPersistsAndMoves()throws Exception{
        var s=new AcademicStore(temp);var e=new AcademicStore.Event("p",AcademicStore.Kind.PROJECT,"Проект","2028-04-10","","","folder","","",false,"","","","",new AcademicStore.Details("","Этап",35,"2028-04-14",""));s.put(e);assertTrue(e.occursOn(LocalDate.of(2028,4,12)));s.put(e.at(LocalDate.of(2028,4,12)));var restored=new AcademicStore(temp).events().getFirst();assertEquals("2028-04-16",restored.details().endDate());assertEquals(35,restored.details().progress());assertFalse(restored.occursOn(LocalDate.of(2028,4,17)));
    }
}
