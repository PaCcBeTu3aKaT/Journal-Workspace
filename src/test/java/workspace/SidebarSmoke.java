package workspace;

import javafx.application.*;
import javafx.geometry.Point2D;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.robot.Robot;
import javafx.stage.Stage;
import java.util.concurrent.*;
import java.util.*;
import java.util.prefs.Preferences;
import java.nio.file.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

public class SidebarSmoke extends Application {
 private static <T>T fx(Callable<T> action)throws Exception{FutureTask<T> t=new FutureTask<>(action);Platform.runLater(t);return t.get(10,TimeUnit.SECONDS);}
 private static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
 private static Point2D center(Node n){var b=n.localToScreen(n.getBoundsInLocal());return new Point2D(b.getCenterX(),b.getCenterY());}
 private static void snap(Scene scene,String name)throws Exception{var i=scene.snapshot(null);BufferedImage out=new BufferedImage((int)i.getWidth(),(int)i.getHeight(),BufferedImage.TYPE_INT_RGB);for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,i.getPixelReader().getArgb(x,y));ImageIO.write(out,"png",Path.of(System.getProperty("pw.screens"),name).toFile());}
 private static void move(Point2D point)throws Exception{fx(()->{new Robot().mouseMove(point);return null;});Thread.sleep(100);}
 private static void press()throws Exception{fx(()->{new Robot().mousePress(MouseButton.PRIMARY);return null;});Thread.sleep(100);}
 private static void release()throws Exception{fx(()->{new Robot().mouseRelease(MouseButton.PRIMARY);return null;});Thread.sleep(200);}
 private static void key(KeyCode key,boolean press)throws Exception{fx(()->{Robot robot=new Robot();if(press)robot.keyPress(key);else robot.keyRelease(key);return null;});Thread.sleep(100);}
 @Override public void start(Stage stage){FxWorkspace app=new FxWorkspace();app.start(stage);Thread.ofPlatform().start(()->{try{
  Thread.sleep(1500);Scene scene=stage.getScene();SidebarController c=fx(()->{var f=FxWorkspace.class.getDeclaredField("sidebarController");f.setAccessible(true);return (SidebarController)f.get(app);});
  Point2D edge=fx(()->center(scene.lookup("#sidebar-resize")));move(edge);press();move(edge.add(-72,0));release();fx(()->{check(Math.abs(c.state.width-146)<4,"free resize: "+c.state.width);return null;});System.out.println("PASS sidebar free mouse resize");
  edge=fx(()->center(scene.lookup("#sidebar-resize")));move(edge);press();key(KeyCode.SHIFT,true);move(edge.add(-70,0));release();key(KeyCode.SHIFT,false);fx(()->{check(c.state.width==64,"Shift snap: "+c.state.width);check(((ToggleButton)scene.lookup("#nav-0")).getContentDisplay()==ContentDisplay.GRAPHIC_ONLY,"compact labels");snap(scene,"sidebar-compact.png");return null;});System.out.println("PASS sidebar Shift snap and compact mode");
  edge=fx(()->center(scene.lookup("#sidebar-resize")));move(edge);press();move(edge.add(82,0));key(KeyCode.ESCAPE,true);key(KeyCode.ESCAPE,false);release();fx(()->{check(c.state.width==64,"Escape width rollback");c.setWidth(218);return null;});System.out.println("PASS sidebar Escape resize cancellation");
  Thread.sleep(250);List<String> initial=fx(()->List.copyOf(c.state.order));Point2D first=fx(()->center(scene.lookup("#nav-0"))),third=fx(()->center(scene.lookup("#nav-2")));move(first);press();for(int i=1;i<=8;i++)move(first.interpolate(third.add(0,12),i/8.0));release();fx(()->{check(c.state.order.indexOf(initial.get(0))==2,"drag order: "+c.state.order);check(c.state.order.equals(new SidebarState(initial,Preferences.userNodeForPackage(FxWorkspace.class)).order),"stored order");return null;});System.out.println("PASS sidebar direct mouse reorder and persistence");
  List<String> reordered=fx(()->List.copyOf(c.state.order));Point2D current=fx(()->center(scene.lookup("#nav-0"))),target=fx(()->center(scene.lookup("#nav-4")));move(current);press();for(int i=1;i<=6;i++)move(current.interpolate(target.add(0,10),i/6.0));key(KeyCode.ESCAPE,true);key(KeyCode.ESCAPE,false);release();fx(()->{check(c.state.order.equals(reordered),"Escape reorder rollback");return null;});System.out.println("PASS sidebar Escape reorder cancellation");
  fx(()->{c.toggle();return null;});Thread.sleep(350);fx(()->{check(!c.host.isManaged(),"hidden width");return null;});key(KeyCode.CONTROL,true);key(KeyCode.SHIFT,true);key(KeyCode.B,true);key(KeyCode.B,false);key(KeyCode.SHIFT,false);key(KeyCode.CONTROL,false);Thread.sleep(350);fx(()->{check(c.host.isManaged()&&!c.state.collapsed,"shortcut restore");UiLanguage.select(UiLanguage.SOVIET);check(((ToggleButton)scene.lookup("#nav-4")).getText().equals("Каталоги"),"technical language");check(((ToggleButton)scene.lookup("#nav-4")).getUserData().equals("Директории"),"stable ID");snap(scene,"sidebar-soviet.png");UiLanguage.select(UiLanguage.MODERN);return null;});System.out.println("PASS sidebar hide/restore and independent Soviet language");
  fx(()->{stage.close();Platform.exit();return null;});
 }catch(Throwable t){t.printStackTrace();System.exit(1);}});}
 public static void main(String[] args){launch(args);}
}
