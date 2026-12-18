package workspace;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.*;
import java.nio.file.*;
import java.time.*;
import java.util.concurrent.*;

/** Tests the actual reminder management dialog in an isolated JavaFX profile. */
public class StageThreeSmoke extends Application {
    private static <T>T fx(Callable<T> action)throws Exception{var task=new FutureTask<>(action);Platform.runLater(task);return task.get(12,TimeUnit.SECONDS);}
    private static Object field(Object o,String name)throws Exception{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private static void waitFor(Callable<Boolean> action)throws Exception{for(int i=0;i<100;i++){if(fx(action))return;Thread.sleep(100);}throw new AssertionError("Timeout");}
    private static void require(boolean value,String text){if(!value)throw new AssertionError(text);}
    private static Window window(String id){return Window.getWindows().stream().filter(w->w.isShowing()&&w.getScene()!=null&&w.getScene().lookup(id)!=null).findFirst().orElse(null);}
    private static Button button(Scene s,String title){return (Button)s.getRoot().lookupAll(".button").stream().filter(n->n instanceof Button b&&title.equals(b.getText())).findFirst().orElseThrow();}
    private static void snap(Scene s)throws Exception{var image=s.snapshot(null);var out=new java.awt.image.BufferedImage((int)image.getWidth(),(int)image.getHeight(),java.awt.image.BufferedImage.TYPE_INT_RGB);var reader=image.getPixelReader();for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,reader.getArgb(x,y));javax.imageio.ImageIO.write(out,"png",Path.of("build/stage-three-reminders.png").toFile());}
    @Override public void start(Stage stage){FxWorkspace app=new FxWorkspace();app.start(stage);Thread.ofPlatform().start(()->{try{
        waitFor(()->field(app,"store")!=null&&!((boolean)field(app,"busy")));
        var root=((WorkspaceStore)field(app,"store")).root;var store=AcademicStore.open(root);
        var reminder=store.reminder(null,LocalDate.now().plusDays(3).atTime(10,0));
        fx(()->{var show=app.getClass().getDeclaredMethod("show",String.class);show.setAccessible(true);show.invoke(app,"Настройки");stage.getScene().getRoot().applyCss();stage.getScene().getRoot().layout();((TextField)stage.getScene().lookup("#settings-search")).setText("Личные напоминания");return null;});Thread.sleep(350);
        fx(()->{Button b=button(stage.getScene(),"Личные напоминания");Platform.runLater(b::fire);return null;});
        waitFor(()->window("#personal-reminders-list")!=null);
        fx(()->{var w=window("#personal-reminders-list");var list=(ListView<AcademicStore.Event>)w.getScene().lookup("#personal-reminders-list");list.getSelectionModel().select(list.getItems().stream().filter(e->e.id().equals(reminder.id())).findFirst().orElseThrow());snap(w.getScene());button(w.getScene(),"Включить / отключить").fire();return null;});
        require(store.events().stream().anyMatch(e->e.id().equals(reminder.id())&&e.done()),"disable reminder");
        fx(()->{var w=window("#personal-reminders-list");var list=(ListView<AcademicStore.Event>)w.getScene().lookup("#personal-reminders-list");list.getSelectionModel().select(list.getItems().stream().filter(e->e.id().equals(reminder.id())).findFirst().orElseThrow());button(w.getScene(),"Включить / отключить").fire();return null;});
        require(store.events().stream().anyMatch(e->e.id().equals(reminder.id())&&!e.done()),"enable reminder");
        fx(()->{var w=window("#personal-reminders-list");var list=(ListView<AcademicStore.Event>)w.getScene().lookup("#personal-reminders-list");list.getSelectionModel().select(list.getItems().stream().filter(e->e.id().equals(reminder.id())).findFirst().orElseThrow());Platform.runLater(()->button(w.getScene(),"Изменить").fire());return null;});
        waitFor(()->Window.getWindows().stream().anyMatch(w->w.isShowing()&&w instanceof Stage st&&"Изменить напоминание".equals(st.getTitle())));
        fx(()->{var w=Window.getWindows().stream().filter(x->x.isShowing()&&x instanceof Stage st&&"Изменить напоминание".equals(st.getTitle())).findFirst().orElseThrow();var pane=(DialogPane)w.getScene().getRoot();var fields=pane.lookupAll(".text-field").stream().filter(n->n instanceof TextField&&!(n.getParent() instanceof DatePicker)).map(n->(TextField)n).toList();var time=fields.stream().filter(t->"10:00".equals(t.getText())).findFirst().orElseThrow();time.setText("11:45");((Button)pane.lookupButton(ButtonType.OK)).fire();return null;});
        waitFor(()->store.events().stream().anyMatch(e->e.id().equals(reminder.id())&&e.time().equals("11:45")));
        fx(()->{var w=window("#personal-reminders-list");((Button)((DialogPane)w.getScene().getRoot()).lookupButton(ButtonType.CLOSE)).fire();return null;});
        require(new AcademicStore(root).events().stream().anyMatch(e->e.id().equals(reminder.id())&&e.time().equals("11:45")),"persist reminder");
        System.out.println("PASS settings reminder dialog, disable, enable, edit time and persistence");
        fx(()->{app.stop();stage.close();Platform.exit();return null;});
    }catch(Throwable e){e.printStackTrace();System.exit(1);}});}
    public static void main(String[] args){launch(args);}
}
