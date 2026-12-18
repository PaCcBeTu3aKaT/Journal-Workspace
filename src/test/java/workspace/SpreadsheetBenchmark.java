package workspace;
import java.nio.file.*;
import java.util.*;
public final class SpreadsheetBenchmark {
 public static void main(String[] args)throws Exception{
    Path file=Path.of(args[0]).toAbsolutePath();long[] cold=new long[5],warm=new long[10];try{
        for(int i=0;i<5;i++){PoiSpreadsheet.close();long t=System.nanoTime();PoiSpreadsheet.read(file);cold[i]=System.nanoTime()-t;for(int j=0;j<2;j++){t=System.nanoTime();PoiSpreadsheet.read(file);warm[i*2+j]=System.nanoTime()-t;}}
        System.out.println("EXCEL_COLD_MS "+Arrays.toString(Arrays.stream(cold).mapToDouble(x->x/1e6).toArray()));System.out.println("EXCEL_WARM_MS "+Arrays.toString(Arrays.stream(warm).mapToDouble(x->x/1e6).toArray()));
        Arrays.sort(cold);Arrays.sort(warm);System.out.printf(Locale.ROOT,"EXCEL median cold_ms %.2f warm_ms %.2f%n",cold[2]/1e6,(warm[4]+warm[5])/2e6);
    }finally{PoiSpreadsheet.close();}
 }
}
