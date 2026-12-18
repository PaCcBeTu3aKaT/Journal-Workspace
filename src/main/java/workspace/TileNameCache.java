package workspace;

import javafx.scene.text.Font;
import javafx.scene.text.Text;
import java.util.*;

/** FX-thread-only bounded cache; layout is invalidated by font size or available width. */
final class TileNameCache {
    private record Key(String name, boolean folder, double width, double size) {}
    private static final Map<Key, String> CACHE = new LinkedHashMap<>(512, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key, String> e) { return size() > 2048; }
    };
    private static final Text METER = new Text();
    static String fit(String name, boolean folder, double width, double size) {
        return CACHE.computeIfAbsent(new Key(name, folder, width, size), k -> {
            METER.setFont(Font.font("PT Sans", size));
            return FileNameLayout.fit(name, folder, width, value -> {
                METER.setText(value);
                return METER.getLayoutBounds().getWidth();
            });
        });
    }
    static void clear() { CACHE.clear(); METER.setText(""); }
}
