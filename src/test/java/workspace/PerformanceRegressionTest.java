package workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class PerformanceRegressionTest {
    @org.junit.jupiter.api.Test void documentSamplesSeparatePreparationAndPlacement(){
        var mode=PerformancePolicy.Mode.ECONOMY;
        PerformanceMetrics.document(mode,".pdf",1_000_000_000L,1_250_000_000L,1_500_000_000L);
        PerformanceMetrics.document(mode,".pdf",2_000_000_000L,2_100_000_000L,2_200_000_000L);
        PerformanceMetrics.textLayer(mode,3_000_000_000L,3_125_000_000L);
        String report=PerformanceMetrics.summary(mode);
        org.junit.jupiter.api.Assertions.assertTrue(report.contains("Последнее открытие PDF: 0.200 с"),report);
        org.junit.jupiter.api.Assertions.assertTrue(report.contains("Подготовка документа: 0.100 с"),report);
        org.junit.jupiter.api.Assertions.assertTrue(report.contains("Размещение в окне: 0.100 с"),report);
        org.junit.jupiter.api.Assertions.assertTrue(report.contains("Текстовый слой PDF (последний отдельный замер): 0.125 с"),report);
    }

    @TempDir Path root;
    @Test void incrementalDirectoryIndex() throws Exception {
        var index=new DirectoryIndex(); var order=FxWorkspace.fileComparator("Имя",false);
        Path a=Files.writeString(root.resolve("a.txt"),"a"), b=Files.writeString(root.resolve("b.txt"),"bb");
        assertEquals(2,index.read(root,"",order,true).size());
        Files.writeString(a,"modified"); Files.delete(b); Path c=Files.writeString(root.resolve("c.txt"),"c");
        index.changed(root,Set.of(a,b,c)); var updated=index.read(root,"",order,false);
        assertEquals(List.of(a,c),updated.stream().map(FxWorkspace.FileEntry::path).toList());
        assertEquals(8,updated.getFirst().size()); assertEquals(1,index.read(root,"C.TXT",order,false).size());
        Files.delete(c); index.changed(root,null); assertEquals(1,index.read(root,"",order,false).size());
        Files.writeString(c,"restored"); assertEquals(2,index.read(root,"",order,true).size());
    }
    @Test void rasterThenTextLayerWithoutSecondRaster() throws Exception {
        Path pdf=root.resolve("example.pdf");try(var in=getClass().getResourceAsStream("/workspace/examples/example.pdf")){Files.copy(Objects.requireNonNull(in),pdf);}
        PdfPreview.clearCache(); try {
            var raster=PdfPreview.raster(pdf,1,1000,""); assertFalse(raster.textReady()); assertTrue(raster.png().length>0);
            var complete=PdfPreview.enrich(pdf,raster,1000,""); assertSame(raster.png(),complete.png()); assertTrue(complete.textReady()); assertFalse(complete.text().isBlank()); assertFalse(complete.glyphs().isEmpty());
            assertSame(complete,PdfPreview.read(pdf,1,1000));
            Files.setLastModifiedTime(pdf,FileTime.fromMillis(raster.stamp().modified().toMillis()+10000)); assertThrows(java.io.IOException.class,()->PdfPreview.enrich(pdf,raster,1000,""));
        }finally{PdfPreview.clearCache();PreviewEngine.close();}
    }
}
