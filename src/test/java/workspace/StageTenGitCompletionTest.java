package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.transport.RefSpec;
import static org.junit.jupiter.api.Assertions.*;

class StageTenGitCompletionTest {
    @TempDir Path root;

    private record Fixture(Path bare,Path source,String initial){}
    private Fixture fixture()throws Exception{
        Path bare=Files.createDirectory(root.resolve("remote.git"));
        Path source=Files.createDirectory(root.resolve("source"));
        try(var remote=Git.init().setBare(true).setInitialBranch("main").setDirectory(bare.toFile()).call();
            var seed=LocalGit.init(source)){
            Files.writeString(source.resolve("a.txt"),"initial");
            String id=seed.commit(List.of("a.txt"),"Initial","User","u@example.test").id();
            try(var g=Git.open(source.toFile())){
                g.push().setRemote(bare.toString()).setRefSpecs(new RefSpec("refs/heads/main:refs/heads/main")).call();
            }
            return new Fixture(bare,source,id);
        }
    }
    private String head(Path bare)throws Exception{
        try(var g=Git.open(bare.toFile())){return g.getRepository().resolve("refs/heads/main").name();}
    }
    @Test void cloneAndReviewedPush()throws Exception{
        var f=fixture();Path local=root.resolve("local");
        LocalGit.cloneInto(f.bare().toString(),"main",local);
        assertEquals("initial",Files.readString(local.resolve("a.txt")));
        assertThrows(IOException.class,()->LocalGit.cloneInto(f.bare().toString(),"main",local));
        assertEquals("initial",Files.readString(local.resolve("a.txt")));
        try(var g=LocalGit.open(local)){
            var remote=g.remotes().getFirst();
            Files.writeString(local.resolve("a.txt"),"changed");
            assertThrows(IOException.class,()->g.preparePush(remote,"main"));
            var id=g.commit(List.of("a.txt"),"Change","User","u@example.test").id();
            var plan=g.preparePush(remote,"main");
            assertEquals(f.initial(),plan.expectedRemote());assertEquals(id,plan.head());
            assertEquals(List.of(id),plan.commits().stream().map(LocalGit.Commit::id).toList());
            assertEquals(f.initial(),head(f.bare()));
            assertEquals(id,g.pushReviewed(plan));assertEquals(id,head(f.bare()));
            assertThrows(IOException.class,()->g.preparePush(remote,"main"));
        }
    }
    @Test void changedRemoteInvalidatesPlan()throws Exception{
        var f=fixture();Path local=root.resolve("local");LocalGit.cloneInto(f.bare().toString(),"main",local);
        try(var g=LocalGit.open(local);var other=LocalGit.open(f.source())){
            Files.writeString(local.resolve("a.txt"),"local");
            g.commit(List.of("a.txt"),"Local","User","u@example.test");
            var plan=g.preparePush(g.remotes().getFirst(),"main");
            Files.writeString(f.source().resolve("a.txt"),"remote");
            String otherId=other.commit(List.of("a.txt"),"Remote","User","u@example.test").id();
            try(var raw=Git.open(f.source().toFile())){raw.push().setRemote(f.bare().toString()).setRefSpecs(new RefSpec("refs/heads/main:refs/heads/main")).call();}
            assertThrows(IOException.class,()->g.pushReviewed(plan));
            assertEquals(otherId,head(f.bare()));assertEquals("local",Files.readString(local.resolve("a.txt")));
        }
    }
    @Test void outgoingHistoryRejectsKnownSecretEvenIfLaterDeleted()throws Exception{
        var f=fixture();Path local=root.resolve("local");LocalGit.cloneInto(f.bare().toString(),"main",local);
        try(var raw=Git.open(local.toFile())){
            Path secret=Files.writeString(local.resolve("credentials.json"),"fixture");
            raw.add().addFilepattern("credentials.json").call();
            raw.commit().setMessage("Known secret").setAuthor("Test","test@example.test").setCommitter("Test","test@example.test").call();
            Files.delete(secret);raw.rm().addFilepattern("credentials.json").call();
            raw.commit().setMessage("Remove").setAuthor("Test","test@example.test").setCommitter("Test","test@example.test").call();
        }
        try(var g=LocalGit.open(local)){
            assertThrows(IOException.class,()->g.preparePush(g.remotes().getFirst(),"main"));
            assertEquals(f.initial(),head(f.bare()));
        }
    }
    @Test void invalidCloneLeavesNoDestination()throws Exception{
        var f=fixture();Path destination=root.resolve("bad");
        assertThrows(Exception.class,()->LocalGit.cloneInto(f.bare().toString(),"missing",destination));
        assertFalse(Files.exists(destination));
        try(var list=Files.list(root)){assertFalse(list.anyMatch(p->p.getFileName().toString().startsWith(".orbita-clone-")));}
    }
}
