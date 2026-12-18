package workspace;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.*;
import java.nio.file.*;
import java.util.*;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.transport.RefSpec;
import static workspace.StageTenContinuationSmoke.*;

public final class StageTenGitCompletionSmoke extends Application {
    @Override public void start(Stage stage){
        FxWorkspace app=new FxWorkspace();app.start(stage);
        Thread.ofPlatform().start(()->{try{
            await(()->field(app,"store")!=null&&!((boolean)field(app,"busy")));
            Path workspace=fx(()->((WorkspaceStore)field(app,"store")).root);
            Path tmp=Files.createTempDirectory("orbita-git-completion-");
            try{
                Path bare=tmp.resolve("remote.git"),seedPath=Files.createDirectory(tmp.resolve("seed"));
                Path folder=Files.createDirectory(workspace.resolve("git-projects")),local=folder.resolve("new-project");
                try(var remote=Git.init().setBare(true).setInitialBranch("main").setDirectory(bare.toFile()).call();
                    var seed=LocalGit.init(seedPath)){
                    Files.writeString(seedPath.resolve("a.txt"),"fixture");
                    String old=seed.commit(List.of("a.txt"),"Initial","User","u@example.test").id();
                    try(var g=Git.open(seedPath.toFile())){g.push().setRemote(bare.toString()).setRefSpecs(new RefSpec("refs/heads/main:refs/heads/main")).call();}
                    Platform.runLater(()->{try{invoke(app,"gitClone",folder);}catch(Exception e){throw new RuntimeException(e);}});
                    await(()->title("Клонировать репозиторий")!=null);
                    fx(()->{
                        var w=title("Клонировать репозиторий");
                        for(var node:w.getScene().getRoot().lookupAll(".text-field")){
                            if(node instanceof TextField f){
                                if(f.getPromptText().startsWith("HTTPS"))f.setText(bare.toString());
                                else if(f.getPromptText().contains("новой папки"))f.setText("new-project");
                            }
                        }
                        screen(w,"stage10-git-clone.png");button(w,"Клонировать").fire();return null;
                    });
                    try{await(()->!((boolean)field(app,"busy"))&&Files.isRegularFile(local.resolve("a.txt")));}catch(AssertionError timeout){fx(()->{System.out.println("Clone diagnostic: "+((Label)field(app,"status")).getText());for(var w:Window.getWindows())if(w.isShowing()&&w.getScene()!=null){System.out.println("Window: "+(w instanceof Stage st?st.getTitle():w.getClass().getName()));System.out.println(w.getScene().getRoot().lookupAll(".label").stream().filter(n->n instanceof Label).map(n->((Label)n).getText()).toList());}return null;});throw timeout;}
                    if(!"fixture".equals(Files.readString(local.resolve("a.txt"))))throw new AssertionError("clone contents");
                    String next;
                    try(var g=LocalGit.open(local)){
                        Files.writeString(local.resolve("a.txt"),"updated");
                        next=g.commit(List.of("a.txt"),"Reviewed update","User","u@example.test").id();
                    }
                    for(int step=0;step<2;step++){
                        fx(()->{invoke(app,"gitRemote",local);return null;});
                        await(()->title("Удалённый Git")!=null);
                        fx(()->{button(title("Удалённый Git"),"Push").fire();return null;});
                        await(()->title("Подтверждение Push")!=null);
                        if(!old.equals(remote.getRepository().resolve("refs/heads/main").name()))throw new AssertionError("Push before confirmation");
                        final boolean send=step==1;
                        fx(()->{
                            var w=title("Подтверждение Push");var text=(TextArea)w.getScene().getRoot().lookup(".text-area");
                            if(!text.getText().contains(next)||!text.getText().contains("Reviewed update"))throw new AssertionError("Missing review");
                            screen(w,"stage10-git-review.png");
                            if(send)button(w,"Отправить коммиты").fire();else ((Stage)w).close();
                            return null;
                        });
                        await(()->!((boolean)field(app,"busy"))&&title("Подтверждение Push")==null);
                        if(!send&&!old.equals(remote.getRepository().resolve("refs/heads/main").name()))throw new AssertionError("Cancel modified remote");
                    }
                    if(!next.equals(remote.getRepository().resolve("refs/heads/main").name()))throw new AssertionError("Confirmed Push not persisted");
                    System.out.println("PASS clone, reviewed Push, cancelled Push, confirmed local remote update via GUI");
                }
            }finally{PreviewProcess.removeTree(tmp);}
            fx(()->{app.stop();stage.close();return null;});Platform.exit();
        }catch(Throwable e){e.printStackTrace();System.exit(1);}});
    }
}
