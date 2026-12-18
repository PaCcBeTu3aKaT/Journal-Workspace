package workspace;

import javafx.application.*;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.net.*;
import java.io.*;
import com.sun.net.httpserver.HttpServer;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/** Exercises real queue, transport cancellation, local persistence, retry and profile filtering. */
public class DownloadCenterSmoke extends Application {
 private static <T> T fx(Callable<T> r)throws Exception{FutureTask<T> t=new FutureTask<>(r);Platform.runLater(t);return t.get(10,TimeUnit.SECONDS);}
 private static void waitFor(Callable<Boolean> r)throws Exception{for(int i=0;i<100;i++){if(fx(r))return;Thread.sleep(60);}throw new AssertionError("Timeout");}
 @Override public void start(Stage stage)throws Exception{
  AppearanceFonts.load();Path root=Files.createTempDirectory("jw-download-test"),other=Files.createDirectory(root.resolve("other"));AtomicInteger attempts=new AtomicInteger();CountDownLatch streaming=new CountDownLatch(1),release=new CountDownLatch(1);
  HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());server.createContext("/repos/example/demo/contents/slow.bin",e->{e.sendResponseHeaders(200,32768);try(var out=e.getResponseBody()){out.write(new byte[4096]);out.flush();streaming.countDown();release.await(10,TimeUnit.SECONDS);out.write(new byte[28672]);}catch(Exception ignored){}finally{e.close();}});server.createContext("/repos/example/demo/contents/file.txt",e->{int n=attempts.incrementAndGet();byte[] b=(n==1?"temporary failure":"hello").getBytes();e.sendResponseHeaders(n==1?503:200,b.length);try(var out=e.getResponseBody()){out.write(b);}});server.start();GitHubClient client=new GitHubClient(URI.create("http://127.0.0.1:"+server.getAddress().getPort()),null);var repo=GitHubClient.Repo.parse("example/demo");var center=DownloadCenter.INSTANCE;var profile=new SimpleObjectProperty<>(root);var view=center.view(profile,p->{});view.setStyle(Theme.GRAPHITE.css());view.getStylesheets().setAll(getClass().getResource("jw.css").toExternalForm());stage.setScene(new Scene(view,1000,620));stage.show();
  Thread.ofPlatform().start(()->{try{
   var slow=fx(()->center.submit("GitHub","slow.bin",root,()->client.download(repo,"main",new GitHubClient.Entry("slow.bin","slow.bin","file",32768),root,root),p->{},true));
   if(!streaming.await(5,TimeUnit.SECONDS))throw new AssertionError("server not streaming");
   var retry=fx(()->center.submit("GitHub","file.txt",root,()->client.download(repo,"main",new GitHubClient.Entry("file.txt","file.txt","file",5),root,root),p->{},true));
   if(!fx(()->retry.state.get()==DownloadCenter.State.QUEUED))throw new AssertionError("not queued");
   fx(()->{center.cancel(slow);return null;});waitFor(()->slow.state.get()==DownloadCenter.State.CANCELLED&&retry.state.get()==DownloadCenter.State.FAILED);if(Files.exists(root.resolve("slow.bin")))throw new AssertionError("partial published");try(var stream=Files.list(root)){if(stream.anyMatch(p->p.getFileName().toString().endsWith(".part")))throw new AssertionError("partial not cleaned");}System.out.println("PASS download queue order, streaming cancel and cleanup");
   fx(()->{center.retry(retry);return null;});waitFor(()->retry.state.get()==DownloadCenter.State.DONE);if(!Files.readString(root.resolve("file.txt")).equals("hello"))throw new AssertionError("retry bytes");System.out.println("PASS download retry and actual bytes");
   var academy=fx(()->center.submit("Академия ТОП","Пример.txt",root,()->{Path p=Files.writeString(root.resolve("Пример.txt"),"demo");DownloadCenter.report(4,4);return p;},p->{},false));waitFor(()->academy.state.get()==DownloadCenter.State.DONE);var another=fx(()->center.submit("GitHub","other.txt",other,()->Files.writeString(other.resolve("other.txt"),"other"),p->{},true));waitFor(()->another.state.get()==DownloadCenter.State.DONE);fx(()->{ListView<?> list=(ListView<?>)view.lookup("#downloads-list");if(list.getItems().size()!=3)throw new AssertionError("profile leak");profile.set(other);if(list.getItems().size()!=1)throw new AssertionError("profile switching");profile.set(root);return null;});System.out.println("PASS common download center and profile separation");
   fx(()->{var img=stage.getScene().snapshot(null);BufferedImage out=new BufferedImage((int)img.getWidth(),(int)img.getHeight(),BufferedImage.TYPE_INT_RGB);for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,img.getPixelReader().getArgb(x,y));ImageIO.write(out,"png",Path.of(System.getProperty("jw.download.screen")).toFile());return null;});
   fx(()->{stage.close();return null;});release.countDown();client.close();server.stop(0);Platform.exit();
  }catch(Throwable e){e.printStackTrace();release.countDown();server.stop(0);System.exit(1);}});
 }
 public static void main(String[] args){launch(args);}
}
