package workspace;
import java.util.*;import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class SheetFormulasTest {
 @Test void recalculatesArithmeticAndRangesWithoutTrustingStaleCache(){String[][] values={{"10","8","text"},{"999","",""},{"","",""}};var f=new SheetFormulas(values,Map.of("A2","SUM(A1:B1)","B2","ROUND(AVERAGE(A1:B1)*1.5,0)","C2","$A$2+B2","A3","COUNT(A1:C1)"),Set.of("C1"));assertEquals("18",f.evaluate("A2").value());assertEquals("14",f.evaluate("B2").value());assertEquals("32",f.evaluate("C2").value());assertEquals("2",f.evaluate("A3").value());}
 @Test void preservesCachedValueAndDoesNotExecuteUnsupportedOrCyclicFormulas(){String[][] values={{"42","",""},{"","",""}};var f=new SheetFormulas(values,Map.of("A1","[external.xlsx]Sheet1!A1","B1","C1","C1","B1","A2","WEBSERVICE(\"https://example.com\")","B2","1/0"));assertEquals(new SheetFormulas.Result("42",false),f.evaluate("A1"));assertFalse(f.evaluate("B1").calculated());assertFalse(f.evaluate("A2").calculated());assertFalse(f.evaluate("B2").calculated());}
}
