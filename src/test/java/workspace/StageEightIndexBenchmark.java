package workspace;
import java.nio.file.*;
import java.util.*;

/** Same directory and comparator, alternating uncached result and cached identical result. */
public final class StageEightIndexBenchmark {
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("orbita-sort-cache-");
        try{
            var order=FxWorkspace.fileComparator("Имя",false);
            var key=new DirectoryIndex.SortKey("","Имя",false);
            int before=0;
            for(int n:new int[]{1000,10000,50000,100000}){
                for(int i=before;i<n;i++)Files.createFile(dir.resolve("file-"+i+".txt"));
                before=n;
                var index=new DirectoryIndex();
                var expected=index.read(dir,"",order,true,key);
                for(int warm=0;warm<3;warm++)index.read(dir,"",order,false);
                long[] uncached=new long[20],cached=new long[20];
                for(int i=0;i<20;i++){
                    if(i%2==0){
                        long t=System.nanoTime();var a=index.read(dir,"",order,false);uncached[i]=System.nanoTime()-t;
                        t=System.nanoTime();var b=index.read(dir,"",order,false,key);cached[i]=System.nanoTime()-t;
                        if(!expected.equals(a)||!expected.equals(b))throw new AssertionError();
                    }else{
                        long t=System.nanoTime();var b=index.read(dir,"",order,false,key);cached[i]=System.nanoTime()-t;
                        t=System.nanoTime();var a=index.read(dir,"",order,false);uncached[i]=System.nanoTime()-t;
                        if(!expected.equals(a)||!expected.equals(b))throw new AssertionError();
                    }
                }
                System.out.printf(Locale.ROOT,"n=%d uncached_raw_ns=%s cached_raw_ns=%s%n",n,Arrays.toString(uncached),Arrays.toString(cached));
                Arrays.sort(uncached);Arrays.sort(cached);
                System.out.printf(Locale.ROOT,"n=%d uncached_median_ms=%.4f p95_ms=%.4f cached_median_ms=%.4f p95_ms=%.4f%n",n,(uncached[9]+uncached[10])/2e6,uncached[18]/1e6,(cached[9]+cached[10])/2e6,cached[18]/1e6);
            }
        }finally{try(var files=Files.newDirectoryStream(dir)){for(Path p:files)Files.deleteIfExists(p);}Files.deleteIfExists(dir);}
    }
}
