package workspace;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.scene.control.TableView;
import java.nio.file.*;
import java.util.concurrent.*;
/** Simulates a blocked demo sample directory before the app starts. */
public class DemoRecoverySmoke extends Application {
 public void start(Stage stage) throws Exception {
   Path root=Path.of(System.getProperty("user.home"),"Journal Workspace Demo");
   Path blocked=root.resolve("Введение в Python/Мои работы/Примеры файлов");
   Files.createDirectories(blocked.getParent());Files.writeString(blocked,"user content");
   new FxWorkspace().start(stage);
   Thread.ofPlatform().start(()->{try{
     boolean ready=false;
     for(int i=0;i<100&&!ready;i++){
       FutureTask<Boolean> f=new FutureTask<>(()->stage.getScene().getRoot().lookupAll(".table-view").stream().anyMatch(n->n instanceof TableView<?> t&&t.getItems().size()==4));
       Platform.runLater(f);ready=f.get(3,TimeUnit.SECONDS);if(!ready)Thread.sleep(100);
     }
     if(!ready||!Files.readString(blocked).equals("user content"))throw new AssertionError("demo startup or file preservation failed");
     System.out.println("PASS demo opens despite blocked sample directory");System.exit(0);
   }catch(Throwable ex){ex.printStackTrace();System.exit(1);}});
 }
 public static void main(String[] args){launch(args);}
}
