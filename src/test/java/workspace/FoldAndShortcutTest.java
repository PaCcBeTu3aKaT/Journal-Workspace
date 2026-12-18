package workspace;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class FoldAndShortcutTest {
 @Test void lexicalRanges(){String java="class A {\n String s=\"{\"; // }\n void f(){\n  int x=1;\n }\n}\n";assertEquals(List.of(new FoldRegions.Range(0,5),new FoldRegions.Range(2,4)),FoldRegions.scan(java,"java"));assertEquals(List.of(new FoldRegions.Range(0,3),new FoldRegions.Range(1,2)),FoldRegions.scan("def f():\n    if True:\n        print(1)\n    return 2\nprint(0)","py"));assertTrue(FoldRegions.scan(java,"txt").isEmpty());}
 @Test void defaultsAndConflicts(){var map=EditorShortcuts.defaults();assertEquals(EditorShortcuts.Command.values().length,EditorShortcuts.validate(map).size());map.put(EditorShortcuts.Command.RUN,"Ctrl+S");assertThrows(IllegalArgumentException.class,()->EditorShortcuts.validate(map));map.put(EditorShortcuts.Command.RUN,"Ctrl+C");assertThrows(IllegalArgumentException.class,()->EditorShortcuts.validate(map));map.put(EditorShortcuts.Command.RUN,"A");assertThrows(IllegalArgumentException.class,()->EditorShortcuts.validate(map));}
}
