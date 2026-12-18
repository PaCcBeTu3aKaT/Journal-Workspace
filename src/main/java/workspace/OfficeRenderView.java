package workspace;
import javafx.geometry.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.nio.file.Path;
/** Fast, read-only Office preview; the OS handles full editing. */
final class OfficeRenderView extends BorderPane implements AutoCloseable {
    OfficeRenderView(Path path,Node view){setMinSize(0,0);setPrefSize(860,610);setCenter(view);}
    @Override public void close(){}
}
