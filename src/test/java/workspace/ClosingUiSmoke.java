package workspace;

import javafx.application.*;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.scene.robot.Robot;
import javafx.stage.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

public class ClosingUiSmoke extends Application {
 private static <T>T fx(Callable<T> action)throws Exception{FutureTask<T> task=new FutureTask<>(action);Platform.runLater(task);return task.get(12,TimeUnit.SECONDS);}
 private static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
 private static void screenshot(Scene scene,Path path)throws Exception{var image=scene.snapshot(null);BufferedImage out=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_RGB);for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,image.getPixelReader().getArgb(x,y));ImageIO.write(out,"png",path.toFile());}
 @Override public void start(Stage stage)throws Exception{
  AppearanceFonts.load();UiLanguage.select(UiLanguage.MODERN);Theme theme=Theme.GRAPHITE;Path cwd=Files.createTempDirectory("jw-closing-ui");
  BorderPane root=new BorderPane();root.setStyle(theme.css());root.getStylesheets().addAll(getClass().getResource("jw.css").toExternalForm(),theme.radiusStylesheet());
  Button anchor=new Button("Меню");ComboBox<String> choices=new ComboBox<>();choices.getItems().addAll("Все статусы","Активно");choices.setValue("Все статусы");UiLanguage.choices(choices,v->v);Label label=UiLanguage.localized(new Label(),"Файл");root.setTop(new HBox(8,anchor,choices,label));
  TerminalView terminal=new TerminalView(theme,List.of("/bin/sh","-c","printf '\\033[32mREADY\\033[0m\\n'; read value; printf '\\033[34mRESULT:%s\\033[0m\\n' \"$value\"; sleep 1"),cwd);root.setCenter(terminal);stage.setScene(new Scene(root,1000,600));stage.show();stage.toFront();stage.requestFocus();MotionEngine motion=new MotionEngine();PopupMotion popups=new PopupMotion(stage,()->theme,motion);
  Thread.ofPlatform().start(()->{try{
   Thread.sleep(500);fx(()->{UiLanguage.select(UiLanguage.HISTORICAL);require(choices.getValue().equals("Все статусы"),"locale changed raw choice");require(label.getText().equals("Файлъ"),"live label");UiLanguage.select(UiLanguage.MODERN);require(label.getText().equals("Файл"),"live reset");return null;});System.out.println("PASS live locale preserves raw filter value");
   fx(()->{Canvas canvas=(Canvas)((ScrollPane)terminal.getCenter()).getContent();var bounds=canvas.localToScreen(canvas.getBoundsInLocal());Robot robot=new Robot();robot.mouseMove(bounds.getMinX()+40,bounds.getMinY()+40);robot.mouseClick(MouseButton.PRIMARY);return null;});Thread.sleep(350);fx(()->{Canvas canvas=(Canvas)((ScrollPane)terminal.getCenter()).getContent();require(canvas.isFocused(),"terminal canvas focus: "+stage.getScene().getFocusOwner());return null;});for(KeyCode key:List.of(KeyCode.A,KeyCode.B,KeyCode.C,KeyCode.ENTER)){fx(()->{new Robot().keyType(key);return null;});Thread.sleep(120);}Thread.sleep(1600);
   fx(()->{Robot robot=new Robot();robot.keyPress(KeyCode.CONTROL);robot.keyPress(KeyCode.SHIFT);return null;});Thread.sleep(100);fx(()->{new Robot().keyType(KeyCode.C);return null;});Thread.sleep(100);fx(()->{Robot robot=new Robot();robot.keyRelease(KeyCode.SHIFT);robot.keyRelease(KeyCode.CONTROL);return null;});Thread.sleep(200);fx(()->{String value=Clipboard.getSystemClipboard().getString();require(value!=null&&value.contains("RESULT:abc"),"terminal GUI input/copy: "+value);screenshot(stage.getScene(),Path.of(System.getProperty("jw.closing.screens"),"closing-terminal.png"));return null;});System.out.println("PASS terminal GUI Robot typing, ANSI output and system clipboard");
   AnimatedContextMenu menu=fx(()->{var m=new AnimatedContextMenu(new MenuItem("Пункт"));m.show(anchor,Side.BOTTOM,0,0);return m;});Thread.sleep(300);fx(()->{require(menu.isShowing(),"menu not shown");menu.hide();require(menu.closing(),"menu dismiss transition absent");return null;});Thread.sleep(250);fx(()->{require(!menu.isShowing(),"menu did not close");return null;});System.out.println("PASS themed context menu dismissal animation");
   fx(()->{terminal.close();popups.close();motion.close();stage.close();Platform.exit();return null;});
  }catch(Throwable failure){failure.printStackTrace();System.exit(1);}});
 }
 public static void main(String[] args){launch(args);}
}
