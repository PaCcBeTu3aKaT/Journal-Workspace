package workspace;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
class WorkerReuseTest {
 @Test void excelReusesWorkerAndCloses()throws Exception{
    Path file=Path.of("src/test/resources/workspace/examples/table.xlsx");try{var a=PoiSpreadsheet.read(file);long pid=PoiSpreadsheet.pid();assertTrue(pid>0);var b=PoiSpreadsheet.read(file);assertEquals(pid,PoiSpreadsheet.pid());assertEquals(a,b);}finally{PoiSpreadsheet.close();}assertEquals(0,PoiSpreadsheet.pid());
 }
 @Test void pdfWarmupPerformsProtocolRequest()throws Exception{try{PreviewEngine.close();PreviewEngine.prewarm();assertTrue(PreviewEngine.pid()>0);var page=PdfPreview.raster(Path.of("src/test/resources/workspace/examples/example.pdf"),1,1000,"");assertTrue(page.png().length>0);}finally{PreviewEngine.close();PdfPreview.clearCache();}}
}
