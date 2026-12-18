package workspace;

import javafx.application.*;
import javafx.scene.control.*;
import javafx.scene.control.ScrollPane;
import javafx.stage.Stage;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.concurrent.*;

/** Large directories keep their chosen view; a path beyond the viewport remains selectable. */
public final class TilePagingSmoke extends Application {
    private static <T>T fx(Callable<T> action)throws Exception{FutureTask<T> t=new FutureTask<>(action);Platform.runLater(t);return t.get(15,TimeUnit.SECONDS);}
    private static Object field(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
    private static void invoke(Object o,String name,Class<?> type,Object value)throws Exception{Method m=o.getClass().getDeclaredMethod(name,type);m.setAccessible(true);m.invoke(o,value);}
    private static void require(boolean value,String msg){if(!value)throw new AssertionError(msg);}
    private static void waitFor(Callable<Boolean> action)throws Exception{for(int i=0;i<100;i++){if(fx(action))return;Thread.sleep(100);}throw new AssertionError("Timeout");}
    @Override public void start(Stage stage){FxWorkspace app=new FxWorkspace();app.start(stage);Thread.ofPlatform().start(()->{try{
        waitFor(()->field(app,"store")!=null&&!((boolean)field(app,"busy")));
        Path root=fx(()->((WorkspaceStore)field(app,"store")).root);Path dir=Files.createDirectory(root.resolve("Paging smoke"));
        for(int i=0;i<401;i++)Files.writeString(dir.resolve(String.format("entry-%04d.txt",i)),"x");
        fx(()->{Field mode=FxWorkspace.class.getDeclaredField("tileMode");mode.setAccessible(true);mode.setBoolean(app,true);invoke(app,"show",String.class,"Директории");invoke(app,"newTab",Path.class,dir);return null;});
        waitFor(()->((java.util.List<?>)field(app,"visibleEntries")).size()==401);
        fx(()->{require((boolean)field(app,"tileMode"),"Tile view forced to list");VirtualFileTiles<?> tiles=(VirtualFileTiles<?>)field(app,"tiles");require(tiles.liveCount()>0&&tiles.liveCount()<120,"Viewport bound: "+tiles.liveCount());ScrollPane scroll=(ScrollPane)field(app,"tileScroll");invoke(app,"selectPath",Path.class,dir.resolve("entry-0400.txt"));require(scroll.getVvalue()>.8,"Path not scrolled into view");require(tiles.getChildren().stream().anyMatch(n->dir.resolve("entry-0400.txt").equals(n.getUserData())&&((ToggleButton)n).isSelected()),"Later tile not selected");System.out.println("PASS large directory keeps tile mode, bounded viewport and offscreen selection");app.stop();stage.close();Platform.exit();return null;});
    }catch(Throwable e){e.printStackTrace();System.exit(1);}});}
    public static void main(String[] args){launch(args);}
}
