package workspace;
import java.nio.file.*;
import java.util.*;
public final class IndexedDirectoryBenchmark {
    public static void main(String[] args)throws Exception {
        Path dir=Files.createTempDirectory("orbita-index-bench-");var order=FxWorkspace.fileComparator("Имя",false);var index=new DirectoryIndex();
        try {int before=0;for(int n:new int[]{100,1000,10000,50000,100000}){for(int i=before;i<n;i++)Files.createFile(dir.resolve("file-"+i+".txt"));before=n;long[] full=new long[5],cached=new long[5],changed=new long[5];
            for(int i=0;i<5;i++){long start=System.nanoTime();if(index.read(dir,"",order,true).size()!=n)throw new AssertionError();full[i]=System.nanoTime()-start;start=System.nanoTime();if(index.read(dir,"",order,false).size()!=n)throw new AssertionError();cached[i]=System.nanoTime()-start;Path p=dir.resolve("file-0.txt");Files.writeString(p,"x"+i);index.changed(dir,Set.of(p));start=System.nanoTime();if(index.read(dir,"",order,false).size()!=n)throw new AssertionError();changed[i]=System.nanoTime()-start;}
            Arrays.sort(full);Arrays.sort(cached);Arrays.sort(changed);System.out.printf(Locale.ROOT,"INDEX %d full_ms %.2f cached_ms %.2f one_change_ms %.2f%n",n,full[2]/1e6,cached[2]/1e6,changed[2]/1e6);
        }}finally{try(var files=Files.newDirectoryStream(dir)){for(Path p:files)Files.deleteIfExists(p);}Files.deleteIfExists(dir);}
    }
}
