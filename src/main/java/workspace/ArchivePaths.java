package workspace;

import java.io.IOException;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Validates the portable hierarchy, including directories implicit in ZIP names. */
final class ArchivePaths {
    private record Node(String spelling, boolean directory, boolean explicit) {}
    private final Map<String, Node> nodes = new HashMap<>();

    void add(String name, boolean directory) throws IOException {
        ArchivePreview.validate(name);
        String[] parts = name.split("/");
        String path = "";
        for (int i = 0; i < parts.length; i++) {
            path = path.isEmpty() ? parts[i] : path + "/" + parts[i];
            boolean leaf = i == parts.length - 1;
            boolean dir = !leaf || directory;
            String key = Normalizer.normalize(path, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
            Node prior = nodes.get(key);
            if (prior != null && (!prior.spelling().equals(path) || prior.directory() != dir
                    || leaf && prior.explicit())) {
                throw new IOException("Конфликт путей ZIP: " + path);
            }
            if (prior == null || leaf) nodes.put(key, new Node(path, dir, leaf));
        }
    }
}
