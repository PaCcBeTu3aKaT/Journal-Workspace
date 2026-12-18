package workspace;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.Stage;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.lang.management.ManagementFactory;
import static workspace.StageTenContinuationSmoke.*;
/** Controlled workload; actual CPU/RSS and latency, no claimed Windows equivalence. */
public final class NotePerformanceProbe extends Application {
 private static long rss(){try{return Files.readAllLines(Path.of("/proc/self/status")).stream().filter(x->x.startsWith("VmRSS:")).mapToLong(x->Long.parseLong(x.replaceAll("[^0-9]",""))*1024).findFirst().orElse(-1);}catch(Exception e){return -1;}}
 private static long cpu(){return ProcessHandle.current().info().totalCpuDuration().orElse(java.time.Duration.ZERO).toNanos();}
 private static void route(FxWorkspace app,String page)throws Exception{var m=FxWorkspace.class.getDeclaredMethod("show",String.class);m.setAccessible(true);m.invoke(app,page);}
 public void start(Stage stage){FxWorkspace app=new FxWorkspace();app.start(stage);Thread.ofPlatform().start(()->{try{
  await(()->field(app,"store")!=null&&!((boolean)field(app,"busy")));
  Path root=fx(()->((WorkspaceStore)field(app,"store")).root);var store=AcademicStore.open(root);
  int seconds=Integer.getInteger("probe.seconds",60),runs=Integer.getInteger("probe.runs",2);var rt=Runtime.getRuntime();var os=ManagementFactory.getOperatingSystemMXBean();
  System.out.println("META,"+System.getProperty("os.name")+","+System.getProperty("java.version")+","+System.getProperty("javafx.runtime.version")+",processors="+rt.availableProcessors());
  System.out.println("mode,run,scenario,second,cpu_percent_available,rss_bytes,heap_used,heap_committed,threads,elapsed_ms");
  for(int n:new int[]{1000,10000,100000}){var note=new AcademicStore.Note("perf-"+n,"Perf "+n,"Строка текста. ".repeat(n/14+1).substring(0,n),"","","file-text",false,java.time.Instant.now().toString());store.put(note);long start=System.nanoTime();fx(()->{route(app,"Рабочий план");route(app,"Заметки");stage.getScene().getRoot().applyCss();stage.getScene().getRoot().layout();var list=(ListView<AcademicStore.Note>)stage.getScene().lookup("#notes-list");list.getSelectionModel().select(list.getItems().stream().filter(x->x.id().equals(note.id())).findFirst().orElseThrow());stage.getScene().getRoot().applyCss();stage.getScene().getRoot().layout();return null;});System.out.println("LATENCY,open,"+n+","+(System.nanoTime()-start)/1e6);}
  // Use same fixture and deterministic actions on both builds, with all prior data isolated.
  for(var mode:PerformancePolicy.Mode.values())for(int k=1;k<=runs;k++){
   final int run=k;fx(()->{PerformancePolicy.select(mode,java.util.prefs.Preferences.userNodeForPackage(FxWorkspace.class));route(app,"Заметки");stage.getScene().getRoot().applyCss();stage.getScene().getRoot().layout();return null;});Thread.sleep(1500);
   for(String scenario:List.of("idle","edit")){
    long prevCpu=cpu(),prevWall=System.nanoTime();for(int i=1;i<=seconds;i++){
     long action=System.nanoTime();if(scenario.equals("edit"))fx(()->{var ed=(NoteEditor)stage.getScene().lookup("#note-text");if(ed!=null){ed.appendText(" +");ed.select(ed.getDocumentEnd());}return null;});double ms=(System.nanoTime()-action)/1e6;
     Thread.sleep(1000);long now=System.nanoTime(),c=cpu();double percent=(c-prevCpu)*100.0/(now-prevWall)/rt.availableProcessors();prevWall=now;prevCpu=c;
     System.out.printf(Locale.ROOT,"%s,%d,%s,%d,%.3f,%d,%d,%d,%d,%.3f%n",mode,run,scenario,i,percent,rss(),rt.totalMemory()-rt.freeMemory(),rt.totalMemory(),ManagementFactory.getThreadMXBean().getThreadCount(),ms);
    }
   }
  }
  fx(()->{app.stop();stage.close();return null;});Platform.exit();
 }catch(Throwable e){e.printStackTrace();System.exit(1);}});}
}
