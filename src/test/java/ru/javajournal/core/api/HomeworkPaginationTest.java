package ru.javajournal.core.api;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import ru.javajournal.core.model.*;
import java.util.*;
import java.io.IOException;
import static org.junit.jupiter.api.Assertions.*;
class HomeworkPaginationTest {
    private static final ObjectMapper J=new ObjectMapper();
    @Test void bothTypesAndExplicitDelete()throws Exception{
        var snapshot=TopAcademySource.collectHomework((type,status,page)->{if(page>1)return J.createArrayNode();if(status==3)return J.readTree("[{\"id\":\""+(type+1)+"\",\"status\":3}]");if(status==5&&type==0)return J.readTree("[{\"id\":\"1\",\"status\":5}]");return J.createArrayNode();});
        assertTrue(snapshot.complete());assertEquals(2,snapshot.items().size());assertEquals(HomeworkStatus.deleted,snapshot.items().getFirst().status());assertEquals(1,snapshot.items().getLast().type());
    }
    @Test void repeatedPagePreservesUnseenPrevious()throws Exception{
        var snapshot=TopAcademySource.collectHomework((type,status,page)->type==0&&status==3?J.readTree("[{\"id\":\"1\",\"status\":3}]"):J.createArrayNode());
        assertFalse(snapshot.complete());var old=new Homework("2","A","B","",null,"",HomeworkStatus.pending,null,"");assertEquals(Set.of("1","2"),new HashSet<>(snapshot.merge(List.of(old)).stream().map(Homework::id).toList()));
    }
    @Test void ambiguousDeletedQueryDoesNotDeleteLive()throws Exception{
        var snapshot=TopAcademySource.collectHomework((type,status,page)->page==1&&type==0&&(status==3||status==5)?J.readTree("[{\"id\":\"1\"}]"):J.createArrayNode());assertFalse(snapshot.complete());assertEquals(HomeworkStatus.pending,snapshot.items().getFirst().status());
    }
    @Test void transientFailurePartialButAuthFailurePropagates()throws Exception{
        assertFalse(TopAcademySource.collectHomework((type,status,page)->{throw new IOException("offline");}).complete());assertThrows(TopAcademySource.AuthException.class,()->TopAcademySource.collectHomework((type,status,page)->{throw new TopAcademySource.AuthException("expired");}));
    }
}
