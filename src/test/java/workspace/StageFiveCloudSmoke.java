package workspace;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Exercises actual cloud explorer navigation against an isolated in-memory provider. */
public class StageFiveCloudSmoke extends Application {
    private static <T> T fx(Callable<T> action)throws Exception {
        var task=new FutureTask<>(action);Platform.runLater(task);return task.get(10,TimeUnit.SECONDS);
    }
    private static Object field(Object o,String name)throws Exception {
        var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
    }
    private static void invoke(Object o,String name,Class<?>[] types,Object... args)throws Exception {
        var m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(o,args);
    }
    private static void waitFor(Callable<Boolean> action)throws Exception{
        for(int i=0;i<100;i++){if(fx(action))return;Thread.sleep(100);}
        throw new AssertionError("Timeout");
    }
    private static void require(boolean value,String text){if(!value)throw new AssertionError(text);}
    private static final class Provider implements FileProvider {
        final Entry folder=new Entry("child","Папка",true,0,"","",false);
        final Entry file=new Entry("file","Работа.txt",false,4,"","",false);
        volatile boolean failChild=true, failMove=true,many;
        final AtomicInteger moves=new AtomicInteger();
        public String rootId(){return "root";}
        public String label(){return "Тестовый диск";}
        public Page list(String parent,String cursor,boolean trash)throws IOException {
            if(parent.equals("child")&&failChild)throw new IOException("Тестовая ошибка сети");
            if(many&&parent.equals("root")){
                return new Page(java.util.stream.IntStream.range(0,400).mapToObj(i->new Entry("item-"+i,String.format("Файл %03d.txt",i),false,i,"","",false)).toList(),"");
            }
            return new Page(parent.equals("root")?List.of(folder,file):List.of(),"");
        }
        public Entry mkdir(String p,String n)throws IOException{throw new IOException("Unexpected");}
        public void rename(Entry e,String n)throws IOException{throw new IOException("Unexpected");}
        public void upload(Path f,String p,String n)throws IOException{throw new IOException("Unexpected");}
        public void download(Entry e,Path f)throws IOException{throw new IOException("Unexpected");}
        public void trash(Entry e)throws IOException{throw new IOException("Unexpected");}
        public void restore(Entry e)throws IOException{throw new IOException("Unexpected");}
        public void copy(Entry e,String p,String n)throws IOException{throw new IOException("Unexpected");}
        public void move(Entry e,String p,String n)throws IOException{moves.incrementAndGet();if(failMove)throw new IOException("Тестовый отказ");}
    }
    @Override public void start(Stage stage) {
        var p=new Provider();var errors=new AtomicInteger();
        var explorer=new CloudExplorer(p,stage,()->true,e->errors.incrementAndGet());
        explorer.setStyle(Theme.GRAPHITE.css());explorer.getStylesheets().addAll(getClass().getResource("jw.css").toExternalForm(),Theme.GRAPHITE.radiusStylesheet());stage.setScene(new Scene(explorer,740,520));stage.show();
        Thread.ofPlatform().start(()->{try{
            waitFor(()->Boolean.TRUE.equals(field(explorer,"listingReady")));
            fx(()->{
                var grid=(javafx.scene.control.ToggleButton)explorer.lookup("#cloud-tiles");
                grid.fire();
                require(explorer.lookupAll(".file-tile").size()==2,"cloud tile count");
                ((javafx.scene.control.ToggleButton)explorer.lookup("#cloud-list-mode")).fire();
                require(explorer.lookupAll(".file-surface").size()==1,"shared file surface");
                require(explorer.lookupAll(".file-tile").isEmpty(),"list removes tile nodes");
                System.out.println("PASS cloud grid and list switch");
                return null;
            });
            fx(()->{var list=(ListView<FileProvider.Entry>)field(explorer,"entries");list.getSelectionModel().select(p.folder);invoke(explorer,"open",new Class<?>[0]);return null;});
            waitFor(()->errors.get()==1);
            fx(()->{
                var list=(ListView<?>)field(explorer,"entries");
                require(list.getItems().isEmpty(),"old folder entries visible");
                require(!Boolean.TRUE.equals(field(explorer,"listingReady")),"failed folder marked ready");
                require(((Label)field(explorer,"address")).getText().contains("Папка"),"wrong breadcrumb");
                ((Button)field(explorer,"up")).fire();return null;
            });
            waitFor(()->Boolean.TRUE.equals(field(explorer,"listingReady")));
            fx(()->{var list=(ListView<FileProvider.Entry>)field(explorer,"entries");list.getSelectionModel().select(p.file);invoke(explorer,"copy",new Class<?>[]{boolean.class},true);list.getSelectionModel().select(p.folder);p.failChild=false;invoke(explorer,"open",new Class<?>[0]);return null;});
            waitFor(()->Boolean.TRUE.equals(field(explorer,"listingReady")));
            fx(()->{invoke(explorer,"paste",new Class<?>[0]);return null;});
            waitFor(()->errors.get()==2);
            fx(()->{require(field(explorer,"clipboard")==p.file,"cut lost on failure");p.failMove=false;invoke(explorer,"paste",new Class<?>[0]);return null;});
            waitFor(()->p.moves.get()==2&&field(explorer,"clipboard")==null&&Boolean.TRUE.equals(field(explorer,"listingReady")));
            System.out.println("PASS cloud explorer failed navigation, safe breadcrumb, preserved cut, successful retry (local fixture)");
            fx(()->{p.many=true;((Button)field(explorer,"up")).fire();return null;});
            waitFor(()->Boolean.TRUE.equals(field(explorer,"listingReady"))&&((ListView<?>)field(explorer,"entries")).getItems().size()==400);
            fx(()->{
                ((ToggleButton)explorer.lookup("#cloud-tiles")).fire();explorer.applyCss();explorer.layout();
                var tiles=(VirtualFileTiles<?>)field(explorer,"tiles");
                require(tiles.liveCount()>0&&tiles.liveCount()<100,"cloud grid must be virtualized, live "+tiles.liveCount());
                tiles.reveal(399);explorer.layout();return null;
            });Thread.sleep(150);
            fx(()->{
                var tiles=(VirtualFileTiles<?>)field(explorer,"tiles");require(tiles.visibleNodes().containsKey(399),"last remote file is available by continuous scroll");
                require(tiles.liveCount()<100,"virtualization after scrolling");return null;
            });
            System.out.println("PASS 400 cloud items, continuous virtual tiles and last item reachable");

            fx(()->{explorer.close();stage.close();Platform.exit();return null;});
        }catch(Throwable ex){ex.printStackTrace();System.exit(1);}});
    }
    public static void main(String[] args){launch(args);}
}
