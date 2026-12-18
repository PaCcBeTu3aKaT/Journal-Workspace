package workspace;

import javafx.application.*;import javafx.scene.*;import javafx.scene.control.*;import javafx.scene.layout.*;import javafx.stage.*;import javafx.geometry.*;import java.awt.image.BufferedImage;import java.nio.file.*;import java.util.concurrent.*;import java.util.prefs.Preferences;import javax.imageio.ImageIO;
/** Real scene CSS loading, independent region and persistence; no network or user files. */
public class BackgroundSmoke extends Application {
 private static <T>T fx(Callable<T> r)throws Exception{FutureTask<T> t=new FutureTask<>(r);Platform.runLater(t);return t.get(10,TimeUnit.SECONDS);}
 private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static void snap(Scene scene,String name)throws Exception{var i=scene.snapshot(null);BufferedImage out=new BufferedImage((int)i.getWidth(),(int)i.getHeight(),BufferedImage.TYPE_INT_RGB);for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,i.getPixelReader().getArgb(x,y));ImageIO.write(out,"png",Path.of(System.getProperty("pw.screens"),name).toFile());}
 public void start(Stage stage)throws Exception{Path home=Path.of(System.getProperty("user.home"));BufferedImage sample=new BufferedImage(600,400,BufferedImage.TYPE_INT_RGB);for(int y=0;y<400;y++)for(int x=0;x<600;x++){int r=30+x*80/600,g=70+y*65/400,b=110+x*85/600;sample.setRGB(x,y,(r<<16)|(g<<8)|b);}Path input=home.resolve("sample.png");ImageIO.write(sample,"png",input.toFile());var engine=new BackgroundEngine(home,Preferences.userNodeForPackage(FxWorkspace.class));String id=engine.importImage(input);engine.save(BackgroundEngine.Area.WINDOW,new BackgroundEngine.Spec(id,3,10,90,70,100,50,50));engine.save(BackgroundEngine.Area.SIDEBAR,new BackgroundEngine.Spec(id,0,50,100,50,120,0,50));engine.unified(true);engine.controlsOpacity(BackgroundEngine.Area.WINDOW,55);Files.delete(input);FxWorkspace app=new FxWorkspace();app.start(stage);Thread.ofPlatform().start(()->{try{Scene scene=stage.getScene();BorderPane root=(BorderPane)scene.getRoot();long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);boolean loaded=false;while(System.nanoTime()<end&&!loaded){loaded=fx(()->{root.applyCss();root.layout();return root.getBackground()!=null&&!root.getBackground().getImages().isEmpty();});if(!loaded)Thread.sleep(150);}if(!loaded)System.err.println(fx(()->"ROOT STYLE "+root.getStyle()+" classes "+root.getStyleClass()+" background "+root.getBackground()));require(loaded,"global background CSS missing");
  fx(()->{UiAccountCompletionSmoke.show(app,"Директории");return null;});
  long tilesDeadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
  while(System.nanoTime()<tilesDeadline&&!fx(()->{root.applyCss();root.layout();return !scene.getRoot().lookupAll(".file-tile").isEmpty();}))Thread.sleep(150);
  fx(()->{
    root.applyCss();root.layout();
    var field=FxWorkspace.class.getDeclaredField("tileLayer");field.setAccessible(true);
    Region tileLayer=(Region)field.get(app);
    require(!tileLayer.getStyleClass().contains("file-surface"),"tile panel must not be painted as file surface");
    require(!root.getStyle().contains(";-jw-surface:rgba("),"photo must not override global theme surface");
    Region tile=(Region)scene.getRoot().lookupAll(".file-tile").stream().findFirst().orElseThrow();
    require(tile.getBackground()!=null&&!tile.getBackground().getFills().isEmpty(),"individual file tile missing fill");
    require(tile.getBackground().getFills().getFirst().getFill() instanceof javafx.scene.paint.Color fill&&fill.getOpacity()>.95,"individual tile must retain normal theme paint");
    snap(scene,"orbita-directory-photo-restored.png");
    return null;
  });
  System.out.println("PASS distinct directory tile surfaces with custom photo and 55% controls");
  fx(()->{Region side=(Region)scene.lookup(".sidebar");require(side.getBackground()==null||side.getBackground().getImages().isEmpty(),"unified mode must suppress individual image");engine.unified(false);var f=FxWorkspace.class.getDeclaredField("backgroundAppearance");f.setAccessible(true);((BackgroundAppearance)f.get(app)).reload();return null;});long sideDeadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);boolean sideLoaded=false;while(System.nanoTime()<sideDeadline&&!sideLoaded){sideLoaded=fx(()->{Region side=(Region)scene.lookup(".sidebar");return side.getBackground()!=null&&!side.getBackground().getImages().isEmpty();});if(!sideLoaded)Thread.sleep(150);}require(sideLoaded,"independent sidebar image missing");fx(()->{require(root.getBackground()==null||root.getBackground().getImages().isEmpty(),"individual mode must suppress unified photo");snap(scene,"pw-photo-background.png");return null;});System.out.println("PASS unified and individual modes render only active photos in real window");
  fx(()->{engine.save(BackgroundEngine.Area.WINDOW,null);engine.save(BackgroundEngine.Area.SIDEBAR,null);var f=FxWorkspace.class.getDeclaredField("backgroundAppearance");f.setAccessible(true);((BackgroundAppearance)f.get(app)).reload();root.applyCss();require(root.getBackground()==null||root.getBackground().getImages().isEmpty(),"global background removal");require(!root.getStyleClass().contains("photo-underlay"),"global class cleanup");return null;});System.out.println("PASS photo removal restores normal theme without original file");fx(()->{stage.close();Platform.exit();return null;});
 }catch(Throwable e){e.printStackTrace();System.exit(1);}});}
 public static void main(String[] args){launch(args);}
}
