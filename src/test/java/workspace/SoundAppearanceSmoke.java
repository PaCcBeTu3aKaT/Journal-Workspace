package workspace;
import javafx.application.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.input.KeyCode;
import javafx.scene.robot.Robot;
import javafx.stage.*;
import java.util.concurrent.*;
import java.nio.file.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import static workspace.NotificationSounds.*;
public class SoundAppearanceSmoke extends Application {
 private static <T>T fx(Callable<T> a)throws Exception{FutureTask<T> t=new FutureTask<>(a);Platform.runLater(t);return t.get(10,TimeUnit.SECONDS);}
 private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 private static Scene dialog(){return Window.getWindows().stream().filter(w->w.isShowing()&&w.getScene()!=null&&w.getScene().lookup("#audio-master")!=null).findFirst().orElseThrow().getScene();}
 @Override public void start(Stage stage){SETTINGS.reset();SETTINGS.master(0);FxWorkspace app=new FxWorkspace();app.start(stage);Thread.ofPlatform().start(()->{try{Thread.sleep(1500);Platform.runLater(()->{try{var method=FxWorkspace.class.getDeclaredMethod("show",String.class);method.setAccessible(true);stage.setWidth(1440);stage.setHeight(900);method.invoke(app,"Настройки");((TextField)stage.getScene().lookup("#settings-search")).setText("Звуковой набор");stage.getScene().getRoot().applyCss();stage.getScene().getRoot().layout();}catch(Exception ex){throw new RuntimeException(ex);}});Thread.sleep(700);
  fx(()->{Scene s=dialog();Slider master=(Slider)s.lookup("#audio-master");master.setValue(36.8);check(master.getValue()==37,"integer snap");master.requestFocus();return null;});Thread.sleep(150);fx(()->{new Robot().keyPress(KeyCode.RIGHT);new Robot().keyRelease(KeyCode.RIGHT);return null;});Thread.sleep(200);
  fx(()->{Scene s=dialog();check(SETTINGS.master()==38,"keyboard one percent: "+SETTINGS.master());Slider v=(Slider)s.lookup("#audio-volume-startup");v.setValue(0);check(SETTINGS.gain(Event.STARTUP)==0,"mute by slider");v.setValue(51);check(SETTINGS.volume(Event.STARTUP)==51,"stored individual value");((ToggleButton)s.lookup("#audio-pack-synthpop")).fire();MenuButton options=(MenuButton)s.lookup("#audio-options-startup");Menu variants=(Menu)options.getItems().getFirst();variants.getItems().stream().filter(i->i.getText().equals("Ambient")).findFirst().orElseThrow().fire();check(SETTINGS.variant(Event.STARTUP)==Variant.AMBIENT,"override");check(SETTINGS.variant(Event.SHUTDOWN)==Variant.SYNTHPOP,"pack");((Button)s.lookup("#audio-all-off")).fire();check(SETTINGS.quiet(),"all off");((Button)s.lookup("#audio-all-on")).fire();check(!SETTINGS.quiet()&&SETTINGS.volume(Event.STARTUP)==51,"all on preserves individual setting");return null;});System.out.println("PASS exact slider, keyboard step, zero mute, pack and override");
  fx(()->{Scene s=dialog();((TextField)s.lookup("#audio-search")).setText("компиляция");check(s.lookup("#audio-volume-compile_success")!=null,"search across groups");((TextField)s.lookup("#audio-search")).clear();((ListView<Category>)s.lookup("#audio-category")).getSelectionModel().select(Category.CODE);check(s.lookup("#audio-volume-compile_error")!=null,"category");Slider group=(Slider)s.lookup("#audio-category-volume");group.setValue(40);check(SETTINGS.category(Category.CODE)==40,"group persisted");var img=s.snapshot(null);BufferedImage out=new BufferedImage((int)img.getWidth(),(int)img.getHeight(),BufferedImage.TYPE_INT_RGB);for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,img.getPixelReader().getArgb(x,y));ImageIO.write(out,"png",Path.of(System.getProperty("pw.audio.screen")).toFile());return null;});System.out.println("PASS search and category control");
  fx(()->{SETTINGS.master(0);dialog().getWindow().hide();stage.close();Platform.exit();return null;});
 }catch(Throwable t){t.printStackTrace();System.exit(1);}});}
 public static void main(String[] args){launch(args);}
}
