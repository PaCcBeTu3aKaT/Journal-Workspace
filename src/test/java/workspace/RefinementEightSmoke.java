package workspace;

import javafx.application.*;
import javafx.geometry.Point2D;
import javafx.scene.control.*;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.robot.Robot;
import javafx.stage.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class RefinementEightSmoke extends Application {
    private static <T>T fx(Callable<T> action)throws Exception{FutureTask<T> t=new FutureTask<>(action);Platform.runLater(t);return t.get(15,TimeUnit.SECONDS);}
    private static Object field(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
    private static void invoke(Object o,String name,Class<?> type,Object value)throws Exception{Method m=o.getClass().getDeclaredMethod(name,type);m.setAccessible(true);m.invoke(o,value);}
    private static void require(boolean value,String msg){if(!value)throw new AssertionError(msg);}
    private static void waitFor(Callable<Boolean> action)throws Exception{for(int i=0;i<100;i++){if(fx(action))return;Thread.sleep(100);}throw new AssertionError("Timeout");}
    @SuppressWarnings("unchecked") @Override public void start(Stage stage){FxWorkspace app=new FxWorkspace();app.start(stage);Thread.ofPlatform().start(()->{try{
        waitFor(()->field(app,"store")!=null&&!((boolean)field(app,"busy")));
        Path root=fx(()->((WorkspaceStore)field(app,"store")).root);Path dir=Files.createDirectory(root.resolve("Detach smoke"));
        fx(()->{stage.setMaximized(false);stage.setX(20);stage.setY(20);stage.setWidth(920);stage.setHeight(590);invoke(app,"show",String.class,"Директории");invoke(app,"newTab",Path.class,dir);stage.getScene().getRoot().applyCss();stage.getScene().getRoot().layout();return null;});Thread.sleep(400);
        if("Headless".equals(System.getProperty("glass.platform"))){
            fx(()->{
                var surface=(javafx.scene.layout.StackPane)field(app,"fileView");
                require(FxWorkspace.blankTabDropTarget(surface,surface),"Empty surface is not a valid tab target");
                var tile=new ToggleButton("test tile");
                surface.getChildren().add(tile);
                try{require(!FxWorkspace.blankTabDropTarget(tile,surface),"A file tile must reject tab drops");}
                finally{surface.getChildren().remove(tile);}
                require(!FxWorkspace.blankTabDropTarget(new Label("outside"),surface),"Outside node accepted");
                var tabs=(List<?>)field(app,"directoryTabs");
                var tab=tabs.get(1);
                invoke(app,"detachTab",tab.getClass(),tab);
                return null;
            });
            waitFor(()->((List<?>)field(app,"windows")).size()==2);
            fx(()->{
                List<FxWorkspace> windows=(List<FxWorkspace>)field(app,"windows");
                FxWorkspace detached=windows.stream().filter(w->w!=app).findFirst().orElseThrow();
                require(dir.equals(field(detached,"current")),"Detached path lost");
                require(((List<?>)field(app,"directoryTabs")).size()==1,"Original tab not removed");
                System.out.println("PASS blank-area target guard and tab detachment with path retention (direct invocation)");
                System.out.println("UNVERIFIED native mouse drag outside or inside the window under Headless Glass");
                ((Stage)field(detached,"stage")).close();return null;
            });
        }else{
        Point2D start=fx(()->{HBox tabs=(HBox)field(app,"tabsBar");var node=((HBox)tabs.getChildren().get(1)).getChildren().getFirst();var b=node.localToScreen(node.getBoundsInLocal());return new Point2D(b.getCenterX(),b.getCenterY());});
        fx(()->{var r=new Robot();r.mouseMove(start);r.mousePress(MouseButton.PRIMARY);return null;});Thread.sleep(150);
        fx(()->{new Robot().mouseMove(start.getX()+20,start.getY()+20);return null;});Thread.sleep(180);fx(()->{new Robot().mouseMove(start.getX(),stage.getY()+stage.getHeight()+35);return null;});Thread.sleep(300);
        fx(()->{new Robot().mouseRelease(MouseButton.PRIMARY);return null;});
        waitFor(()->((List<?>)field(app,"windows")).size()==2);
        fx(()->{List<FxWorkspace> windows=(List<FxWorkspace>)field(app,"windows");FxWorkspace detached=windows.stream().filter(w->w!=app).findFirst().orElseThrow();require(dir.equals(field(detached,"current")),"Detached path lost");require(((List<?>)field(app,"directoryTabs")).size()==1,"Original tab not removed");require(((List<?>)field(detached,"directoryTabs")).size()==1,"Detached tab count");System.out.println("PASS real mouse tab detach and path retention");((Stage)field(detached,"stage")).close();return null;});
        // A drop inside the blank local file area should also detach the tab.
        Path inside=Files.createDirectory(root.resolve("Detach inside"));
        fx(()->{invoke(app,"newTab",Path.class,inside);stage.toFront();stage.getScene().getRoot().applyCss();stage.getScene().getRoot().layout();return null;});
        Thread.sleep(400);
        Point2D insideStart=fx(()->{HBox tabs=(HBox)field(app,"tabsBar");var node=((HBox)tabs.getChildren().get(1)).getChildren().getFirst();var b=node.localToScreen(node.getBoundsInLocal());return new Point2D(b.getCenterX(),b.getCenterY());});
        Point2D insideTarget=fx(()->{var n=(javafx.scene.Node)field(app,"fileView");var b=n.localToScreen(n.getBoundsInLocal());return new Point2D(b.getMinX()+b.getWidth()*.75,b.getMinY()+b.getHeight()*.6);});
        fx(()->{var r=new Robot();r.mouseMove(insideStart);r.mousePress(MouseButton.PRIMARY);return null;});Thread.sleep(150);
        fx(()->{new Robot().mouseMove(insideStart.getX()+20,insideStart.getY()+20);return null;});Thread.sleep(180);
        fx(()->{new Robot().mouseMove(insideTarget);return null;});Thread.sleep(300);
        fx(()->{new Robot().mouseRelease(MouseButton.PRIMARY);return null;});
        waitFor(()->((List<?>)field(app,"windows")).size()==2);
        fx(()->{
            List<FxWorkspace> windows=(List<FxWorkspace>)field(app,"windows");
            FxWorkspace detached=windows.stream().filter(w->w!=app).findFirst().orElseThrow();
            require(inside.equals(field(detached,"current")),"Inner drop lost path");
            require(((List<?>)field(app,"directoryTabs")).size()==1,"Inner drop did not remove original tab");
            System.out.println("PASS real mouse tab detach into blank directory area");
            ((Stage)field(detached,"stage")).close();return null;
        });
        }
        fx(()->{TableView<?> table=(TableView<?>)field(app,"tasks");require(table.getColumns().stream().anyMatch(c->c.getText().equals("Оценка")),"Grade column missing");System.out.println("PASS separate numeric grade column");app.stop();stage.close();Platform.exit();return null;});
    }catch(Throwable e){e.printStackTrace();System.exit(1);}});}
    public static void main(String[] args){launch(args);}
}
