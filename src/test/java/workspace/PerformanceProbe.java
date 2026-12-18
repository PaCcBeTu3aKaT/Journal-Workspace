package workspace;

import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.scene.Parent;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.lang.management.ManagementFactory;

/** Synthetic desktop workload. Report RSS separately from used JVM heap. */
public final class PerformanceProbe {
    static <T>T fx(Callable<T> action)throws Exception{var task=new FutureTask<>(action);Platform.runLater(task);return task.get(30,TimeUnit.SECONDS);}
    static Object field(Object o,String n)throws Exception{var f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
    static void invoke(Object o,String n,Class<?> t,Object a)throws Exception{var m=o.getClass().getDeclaredMethod(n,t);m.setAccessible(true);m.invoke(o,a);}
    static void waitFor(Callable<Boolean> action)throws Exception{for(int i=0;i<300;i++){if(fx(action))return;Thread.sleep(20);}throw new IllegalStateException("Timed out waiting for workspace");}
    static void report(String key,double number){System.out.printf(Locale.ROOT,"BENCH %s %.2f%n",key,number);}
    static void memory(String suffix)throws Exception{Runtime r=Runtime.getRuntime();report("heap_MiB_"+suffix,(r.totalMemory()-r.freeMemory())/1048576d);Path p=Path.of("/proc/self/status");if(Files.isRegularFile(p))for(String line:Files.readAllLines(p))if(line.startsWith("VmRSS:"))report("rss_MiB_"+suffix,Long.parseLong(line.split("\\s+")[1])/1024d);}
    public static void main(String[] args)throws Exception{
        long start=System.nanoTime();Platform.startup(()->{});Stage[] stage=new Stage[1];FxWorkspace app=fx(()->{stage[0]=new Stage();var a=new FxWorkspace();a.start(stage[0]);return a;});
        try{report("show_ms",(System.nanoTime()-start)/1e6);waitFor(()->field(app,"store")!=null&&!((boolean)field(app,"busy")));report("ready_ms",(System.nanoTime()-start)/1e6);
            var os=(com.sun.management.OperatingSystemMXBean)ManagementFactory.getOperatingSystemMXBean();Thread.sleep(500);long cpu=os.getProcessCpuTime(),wall=System.nanoTime();Thread.sleep(3000);report("idle_cpu_pct_one_core",100d*(os.getProcessCpuTime()-cpu)/(System.nanoTime()-wall));memory("idle");
            String[] pages={"Задания","Заметки","Директории","Настройки"};long[] samples=new long[20];for(int i=0;i<samples.length;i++){String page=pages[i%pages.length];samples[i]=fx(()->{long t=System.nanoTime();invoke(app,"show",String.class,page);Parent root=stage[0].getScene().getRoot();root.applyCss();root.layout();return System.nanoTime()-t;});}Arrays.sort(samples);report("switch_median_ms",samples[10]/1e6);report("switch_p95_ms",samples[18]/1e6);
            Path root=fx(()->((WorkspaceStore)field(app,"store")).root);Path dir=Files.createDirectory(root.resolve("Benchmark"));for(int i=0;i<10000;i++)Files.createFile(dir.resolve(String.format(Locale.ROOT,"file-%05d.txt",i)));
            long t=System.nanoTime();fx(()->{var f=FxWorkspace.class.getDeclaredField("tileMode");f.setAccessible(true);f.setBoolean(app,true);invoke(app,"show",String.class,"Директории");invoke(app,"newTab",Path.class,dir);return null;});waitFor(()->((List<?>)field(app,"visibleEntries")).size()==10000);report("open_10000_ms",(System.nanoTime()-t)/1e6);Thread.sleep(500);report("tile_nodes",fx(()->((javafx.scene.layout.Pane)field(app,"tiles")).getChildren().size()));memory("10000_files");
        }finally{fx(()->{app.stop();stage[0].close();Platform.exit();return null;});}
    }
}
