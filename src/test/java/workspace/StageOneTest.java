package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.javajournal.core.model.*;
import ru.javajournal.core.service.WorkSubmission;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class StageOneTest {
    @TempDir Path temp;
    private static Homework task(HomeworkStatus status){return new Homework("42","Subject","Task","",null,"",status,null,"");}
    @Test void accessDependsOnConnectionAndStatusNotDescriptionOrDueDate(){
        for(var s:List.of(HomeworkStatus.pending,HomeworkStatus.overdue,HomeworkStatus.returned,HomeworkStatus.deleted)){
            assertTrue(SubmissionAccess.assess(task(s),true,false).enabled(),s.name());
            assertFalse(SubmissionAccess.assess(task(s),false,false).enabled());
            assertFalse(SubmissionAccess.assess(task(s),true,true).enabled());
        }
        for(var s:List.of(HomeworkStatus.done,HomeworkStatus.review))assertFalse(SubmissionAccess.assess(task(s),true,false).enabled());
        assertFalse(SubmissionAccess.assess(null,true,false).enabled());
        assertFalse(SubmissionAccess.canPlan(task(HomeworkStatus.deleted)));
        assertTrue(SubmissionAccess.canPlan(task(HomeworkStatus.returned)));
    }
    @Test void exactZipSnapshotAndSeparateReceipt()throws Exception{
        new WorkspaceStore(temp);Path source=Files.writeString(temp.resolve("work.txt"),"original");
        var form=new WorkSubmission.Form("42",0,List.of(source),"ответ",0,30,5,List.of(1,7),"");
        try(var prepared=WorkSubmission.prepare(form)){
            var attempt=SubmissionHistory.capture(temp,form,prepared);Path snapshot=attempt.directory().resolve("upload.bin");
            assertEquals(-1,Files.mismatch(prepared.path(),snapshot));
            assertFalse(Files.exists(attempt.directory().resolve("receipt.json")));
            Files.writeString(source,"changed");
            assertEquals(-1,Files.mismatch(prepared.path(),snapshot));
            attempt.accepted(new WorkSubmission.Result("server-42",false));
            var receipt=CloudOAuth.JSON.readValue(attempt.directory().resolve("receipt.json").toFile(),SubmissionHistory.Receipt.class);
            assertEquals("server-42",receipt.serverId());assertFalse(receipt.reviewSaved());assertEquals(1,SubmissionHistory.unobserved(temp,"42").size());SubmissionHistory.observe(temp,"42");assertTrue(SubmissionHistory.unobserved(temp,"42").isEmpty());
            var meta=CloudOAuth.JSON.readValue(attempt.directory().resolve("snapshot.json").toFile(),SubmissionHistory.Snapshot.class);
            assertEquals(Disk.hash(snapshot),meta.sha256());assertEquals(30,meta.minutes());assertEquals("ответ",meta.answer());
        }
    }
    @Test void textOnlySnapshotAndReturnedCache()throws Exception{
        var store=new WorkspaceStore(temp);var form=new WorkSubmission.Form("42",0,List.of(),"answer",0,30,5,"");
        try(var prepared=WorkSubmission.prepare(form)){
            var attempt=SubmissionHistory.capture(temp,form,prepared);
            assertFalse(Files.exists(attempt.directory().resolve("upload.bin")));
        }
        store.saveHomework(List.of(task(HomeworkStatus.returned)));
        assertEquals(HomeworkStatus.returned,store.cachedHomework().getFirst().status());
    }
    @Test void snapshotIsExcludedFromSettingsOnlyBackup()throws Exception{
        Path root=temp.resolve("profile"),home=Files.createDirectory(temp.resolve("home"));new WorkspaceStore(root);
        var form=new WorkSubmission.Form("42",0,List.of(),"answer",0,30,5,"");
        Path relative;
        try(var prepared=WorkSubmission.prepare(form)){var attempt=SubmissionHistory.capture(root,form,prepared);relative=root.relativize(attempt.directory().resolve("snapshot.json"));}
        var prefs=java.util.prefs.Preferences.userRoot().node("test-stage-one-"+UUID.randomUUID());
        try{
            var engine=new WorkspaceArchive(prefs,home);Path settings=temp.resolve("settings.zip"),full=temp.resolve("full.zip");engine.create(settings,root,false);engine.create(full,root,true);
            assertTrue(engine.verify(settings));assertTrue(engine.verify(full));
            try(var archive=new java.util.zip.ZipFile(settings.toFile())){assertFalse(archive.stream().anyMatch(e->e.getName().contains("submission-history")));}
            Path restored=temp.resolve("restored");engine.restoreWorkspace(full,restored,false,true);assertTrue(Files.isRegularFile(restored.resolve(relative)));
        }finally{prefs.removeNode();}
    }
}
