package workspace;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.*;
import java.util.concurrent.*;
import java.nio.file.*;
import java.util.*;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.transport.RefSpec;

/** Tests actual new commands on a temporary local profile and bare repository. */
public final class StageTenContinuationSmoke extends Application {
    static <T>T fx(Callable<T> action)throws Exception{
        var task=new FutureTask<>(action);Platform.runLater(task);return task.get(15,TimeUnit.SECONDS);
    }
    static Object field(Object o,String name)throws Exception{
        var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
    }
    static void await(Callable<Boolean> action)throws Exception{
        for(int i=0;i<150;i++){if(fx(action))return;Thread.sleep(100);}
        throw new AssertionError("Timeout");
    }
    static Window window(String button){
        return Window.getWindows().stream().filter(w->w.isShowing()&&w.getScene()!=null&&w.getScene().getRoot().lookupAll(".button").stream().anyMatch(n->n instanceof Button b&&button.equals(b.getText()))).findFirst().orElse(null);
    }
    static Window title(String text){
        return Window.getWindows().stream().filter(w->w.isShowing()&&w instanceof Stage s&&text.equals(s.getTitle())).findFirst().orElse(null);
    }
    static Button button(Window w,String text){
        return (Button)w.getScene().getRoot().lookupAll(".button").stream().filter(n->n instanceof Button b&&text.equals(b.getText())).findFirst().orElseThrow();
    }
    static void invoke(FxWorkspace app,String method,Path path)throws Exception{
        var m=FxWorkspace.class.getDeclaredMethod(method,Path.class);m.setAccessible(true);m.invoke(app,path);
    }
    static void screen(Window w,String name)throws Exception{
        var img=w.getScene().snapshot(null);
        var out=new java.awt.image.BufferedImage((int)img.getWidth(),(int)img.getHeight(),java.awt.image.BufferedImage.TYPE_INT_RGB);
        var reader=img.getPixelReader();for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,reader.getArgb(x,y));
        javax.imageio.ImageIO.write(out,"png",Path.of("build",name).toFile());
    }
    @Override public void start(Stage stage){
        FxWorkspace app=new FxWorkspace();app.start(stage);
        Thread.ofPlatform().start(()->{try{
            await(()->field(app,"store")!=null&&!((boolean)field(app,"busy")));
            Path workspace=fx(()->((WorkspaceStore)field(app,"store")).root);
            Path file=Files.writeString(workspace.resolve("stage10-usage.txt"),"before");
            var versions=new VersionStore(workspace);var old=versions.save(file,"before");
            Files.writeString(file,"after");versions.save(file,"after");versions.remove(file,old);
            fx(()->{invoke(app,"fileVersions",file);return null;});
            await(()->window("Размер истории")!=null);
            fx(()->{button(window("Размер истории"),"Размер истории").fire();return null;});
            await(()->title("Хранилище версий")!=null);
            fx(()->{
                var w=title("Хранилище версий");
                var text=(TextArea)w.getScene().getRoot().lookup(".text-area");
                if(!text.getText().contains("Без ссылок в текущем индексе: 1"))throw new AssertionError(text.getText());
                screen(w,"stage10-continuation-version-usage.png");((Stage)w).close();return null;
            });
            System.out.println("PASS version storage usage via GUI");
            await(()->!((boolean)field(app,"busy")));
            Path tmp=Files.createTempDirectory("orbita-git-smoke-");
            try{
                Path bare=tmp.resolve("remote.git"),seedPath=Files.createDirectory(tmp.resolve("seed"));
                Path local=workspace.resolve("stage10-git");
                try(var remote=Git.init().setBare(true).setInitialBranch("main").setDirectory(bare.toFile()).call();var seed=LocalGit.init(seedPath)){
                    Files.writeString(seedPath.resolve("a.txt"),"fixture");seed.commit(List.of("a.txt"),"Fixture","User","u@example.test");
                    try(var g=Git.open(seedPath.toFile())){g.push().setRemote(bare.toString()).setRefSpecs(new RefSpec("refs/heads/main:refs/heads/main")).call();}
                    try(var cloned=Git.cloneRepository().setURI(bare.toString()).setDirectory(local.toFile()).setBranch("main").call()){}
                    Files.writeString(seedPath.resolve("a.txt"),"updated");var latest=seed.commit(List.of("a.txt"),"Update","User","u@example.test").id();
                    try(var g=Git.open(seedPath.toFile())){g.push().setRemote(bare.toString()).setRefSpecs(new RefSpec("refs/heads/main:refs/heads/main")).call();}
                    fx(()->{invoke(app,"gitFolder",local);return null;});
                    await(()->window("Удалённый Git")!=null);
                    fx(()->{button(window("Удалённый Git"),"Удалённый Git").fire();return null;});
                    await(()->title("Удалённый Git")!=null);
                    fx(()->{var w=title("Удалённый Git");screen(w,"stage10-continuation-git-remote.png");button(w,"Fetch").fire();return null;});
                    await(()->!((boolean)field(app,"busy")));
                    try(var g=Git.open(local.toFile())){
                        if(!latest.equals(g.getRepository().resolve("refs/remotes/origin/main").name()))throw new AssertionError("Fetch not persisted");
                    }
                    if(!"fixture".equals(Files.readString(local.resolve("a.txt"))))throw new AssertionError("Fetch modified working file");
                    System.out.println("PASS remote Git Fetch GUI, working file unchanged");
                }
            }finally{PreviewProcess.removeTree(tmp);}
            fx(()->{app.stop();stage.close();return null;});Platform.exit();
        }catch(Throwable e){e.printStackTrace();System.exit(1);}});
    }
}
