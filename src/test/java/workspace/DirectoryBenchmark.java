package workspace;
import java.nio.file.*;import java.util.*;
/** Wall-clock scan benchmark, not a GUI frame-rate test. */
public class DirectoryBenchmark {
 public static void main(String[] args)throws Exception{Path root=Files.createTempDirectory("jw-directory-benchmark-");try{int prev=0;for(int n:new int[]{100,1000,10000,50000}){for(int i=prev;i<n;i++)Files.createFile(root.resolve(String.format(Locale.ROOT,"file-%05d.txt",i)));prev=n;long[] times=new long[5];for(int i=0;i<times.length;i++){long start=System.nanoTime();var data=DirectoryListing.read(root,"",FxWorkspace.fileComparator("Имя",false));times[i]=System.nanoTime()-start;if(data.size()!=n)throw new AssertionError(data.size());}Arrays.sort(times);System.out.printf(Locale.ROOT,"%,d files: median %.1f ms (5 scans)%n",n,times[2]/1e6);}}finally{try(var files=Files.list(root)){for(Path p:files.toList())Files.deleteIfExists(p);}Files.deleteIfExists(root);}}
}
