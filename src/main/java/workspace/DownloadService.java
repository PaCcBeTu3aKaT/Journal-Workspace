package workspace;

import java.io.File;
import java.io.IOException;
import java.util.Objects;

/** Download orchestration, independent of UI and HTTP implementation. */
public final class DownloadService {
    private DownloadService() {}
    public static String download(DownloadPort port, File root, String subject, String title,
                                  boolean mine, boolean rename, boolean group) throws IOException {
        String existing = Objects.requireNonNull(port.existingResult());
        if (!existing.isEmpty()) return existing;
        File base = WorkspaceLayout.downloadDirectory(root, subject, title, mine, false);
        // Preserve the original exception if cleanup also fails.
        try (AutoCloseable cleanup = port::finish) {
            File target = group ? Objects.requireNonNull(port.groupedDirectory(base)) : base;
            File downloaded = Objects.requireNonNull(port.fetch());
            String original = Objects.requireNonNull(port.originalName(downloaded));
            return Objects.requireNonNull(port.publish(downloaded, target, WorkspaceRules.fileName(title, original, rename)));
        } catch (IOException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(e);
        }
    }
}
