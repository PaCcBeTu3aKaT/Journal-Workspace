package workspace;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import java.nio.file.Path;
import java.util.*;
/** Desktop file exchange. A private token distinguishes internal transfers from imports. */
final class SystemClipboard {
    private static final DataFormat TOKEN = new DataFormat("application/x-journal-workspace-transfer");
    private static final String INSTANCE = UUID.randomUUID().toString();
    record Snapshot(List<Path> files, boolean internal) { Snapshot { files=List.copyOf(files); } }
    static void publish(List<Path> files) {
        ClipboardContent content=new ClipboardContent();
        if(!files.isEmpty()) {content.putFiles(files.stream().map(Path::toFile).toList());content.put(TOKEN,INSTANCE);}
        if(!Clipboard.getSystemClipboard().setContent(content)&&!files.isEmpty()) throw new IllegalStateException("Не удалось записать системный буфер обмена");
    }
    static Snapshot read(){Clipboard clipboard=Clipboard.getSystemClipboard();return new Snapshot(clipboard.hasFiles()?clipboard.getFiles().stream().map(f->f.toPath().toAbsolutePath().normalize()).toList():List.of(),INSTANCE.equals(clipboard.getContent(TOKEN)));}
    static boolean hasFiles(){return Clipboard.getSystemClipboard().hasFiles();}
}
