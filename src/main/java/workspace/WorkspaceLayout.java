package workspace;

import java.io.File;
import java.io.IOException;

/** Physical directory layout shared by all presentations. */
public final class WorkspaceLayout {
    private WorkspaceLayout() {}
    public static void prepare(File root, String subject) throws IOException {
        Disk.directory(root, WorkspaceRules.section(root, subject, false));
        Disk.directory(root, WorkspaceRules.section(root, subject, true));
    }
    public static File downloadDirectory(File root, String subject, String title, boolean mine, boolean group) throws IOException {
        prepare(root, subject);
        File section = WorkspaceRules.section(root, subject, mine);
        return Disk.directory(root, group ? new File(section, WorkspaceRules.safeName(title)) : section);
    }
}
