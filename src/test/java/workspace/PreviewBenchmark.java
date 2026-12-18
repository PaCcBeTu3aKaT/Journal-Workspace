package workspace;
import java.nio.file.*;import java.util.*;
/** Identical PDF rendering workload, bypassing page cache, with explicit cold process. */
public final class PreviewBenchmark {
 public static void main(String[] args)throws Exception{Path sample=Path.of(args[0]).toAbsolutePath();Path out=Files.createTempDirectory("orbita-preview-bench-");try{var cmd=List.of(sample.toString(),"1","1400",out.toString());for(int i=0;i<5;i++){if(i==0)PreviewEngine.close();long start=System.nanoTime();String result=PreviewEngine.pdf(cmd,25,out.resolve("page.png"),24L*1024*1024);if(!result.contains("JW_PAGES="))throw new IllegalStateException("No PDF result");System.out.printf(Locale.ROOT,"PDF %s %d: %.1f ms; PID %d%n",i==0?"cold":"warm",i+1,(System.nanoTime()-start)/1e6,PreviewEngine.pid());} }finally{PreviewEngine.close();PreviewProcess.removeTree(out);}}
}
