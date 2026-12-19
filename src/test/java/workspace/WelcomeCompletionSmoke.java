package workspace;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import java.nio.file.*;
import java.util.prefs.Preferences;
import static workspace.StageTenContinuationSmoke.*;

public final class WelcomeCompletionSmoke extends Application {
 @Override public void start(Stage stage) {
    System.setProperty("jw.demo","false");FxWorkspace app=new FxWorkspace();app.start(stage);
    Thread.ofPlatform().start(()->{try{
        await(()->stage.getScene().lookup("#login-view")!=null);
        fx(()->{stage.getScene().getRoot().applyCss();stage.getScene().getRoot().layout();
            UiAccountCompletionSmoke.check(((BorderPane)stage.getScene().getRoot()).getLeft()==null,"startup leaked workspace sidebar");
            UiAccountCompletionSmoke.shot(stage,"11-real-first-start");
            ((RadioButton)stage.getScene().lookup("#login-public")).fire();
            ((Button)stage.getScene().lookup("#login-local")).fire();return null;});
        await(()->field(app,"store")!=null&&!((boolean)field(app,"busy")));
        Path guest=fx(()->{var store=(WorkspaceStore)field(app,"store");
            UiAccountCompletionSmoke.check((boolean)field(app,"foreignComputer"),"temporary mode not installed");
            UiAccountCompletionSmoke.check(store.root.getFileName().toString().startsWith("session-")&&store.root.getParent().getFileName().toString().equals("Temporary"),"guest root incorrect: "+store.root);
            UiAccountCompletionSmoke.check(Preferences.userNodeForPackage(FxWorkspace.class).get("lastProfileRoot","").isEmpty(),"guest remembered");
            UiAccountCompletionSmoke.check(stage.getScene().lookup("#login-view")==null&&((BorderPane)stage.getScene().getRoot()).getLeft()!=null,"workspace did not replace welcome");
            UiAccountCompletionSmoke.shot(stage,"12-real-guest-workspace");
            var exit=FxWorkspace.class.getDeclaredMethod("leaveProfile",boolean.class);exit.setAccessible(true);exit.invoke(app,true);return store.root;});
        await(()->stage.getScene().lookup("#login-view")!=null&&!((boolean)field(app,"busy")));
        fx(()->{
            UiAccountCompletionSmoke.check(((BorderPane)stage.getScene().getRoot()).getLeft()==null,"logout leaked workspace sidebar");
            UiAccountCompletionSmoke.check(stage.getScene().lookup("#login-local")!=null,"missing local option after logout");
            UiAccountCompletionSmoke.check(!Files.exists(guest),"guest files remain");
            System.out.println("PASS return to provider selection on logout");
            app.stop();stage.close();return null;});
        System.out.println("PASS real first-run welcome and public-computer local workspace; no stored last profile");
        Platform.exit();
    }catch(Throwable failure){failure.printStackTrace();System.exit(1);}});
 }
}
