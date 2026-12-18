package workspace;

import java.io.File;
import java.io.IOException;

/** Контракт файловых и сетевых примитивов для алгоритма загрузки. */
public interface DownloadPort {
    String existingResult() throws IOException;
    File groupedDirectory(File base) throws IOException;
    File fetch() throws IOException;
    String originalName(File file);
    String publish(File file, File target, String name) throws IOException;
    void finish() throws IOException;
}
