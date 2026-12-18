package workspace;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import java.nio.file.*;
import java.util.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
/** Layout and system clipboard checks for the structured Excel preview. */
public class PreviewAppearanceSmoke extends Application {
    @Override public void start(Stage stage) {
        try {
            AppearanceFonts.load();
            Path home=Files.createTempDirectory("jw-office-view-");
            DemoExamples.seed(new WorkspaceStore(home).root);
            var data=OfficePreview.read(home.resolve("Введение в Python/Мои работы/Примеры файлов/Таблица.xlsx"),".xlsx");
            var root=new VBox(OfficePreviewView.create(data));root.setStyle(BuiltInThemes.ALL.stream().filter(t->t.name().equals("Олива")).findFirst().orElse(Theme.GRAPHITE).css());
            root.getStylesheets().add(getClass().getResource("jw.css").toExternalForm());
            stage.setScene(new Scene(root,700,600));stage.show();
            var delay=new javafx.animation.PauseTransition(javafx.util.Duration.millis(450));
            delay.setOnFinished(e->{try{
                root.applyCss();root.layout();
                @SuppressWarnings("unchecked") var table=(TableView<List<String>>)root.lookup(".office-sheet");
                if(table==null||table.getItems().size()<24||table.getFixedCellSize()>0)throw new AssertionError("table rows");
                for(var n:table.lookupAll(".table-cell"))if(n instanceof TableCell<?,?> cell&&!cell.isEmpty()&&cell.getHeight()<cell.getFont().getSize()+10)throw new AssertionError("clipped cell: "+cell.getHeight());
                table.getSelectionModel().clearAndSelect(1,table.getColumns().get(1));table.getSelectionModel().select(1,table.getColumns().get(2));
                table.getOnKeyPressed().handle(new KeyEvent(KeyEvent.KEY_PRESSED,"","",KeyCode.C,false,true,false,false));
                if(!"Пример 1\t10".equals(Clipboard.getSystemClipboard().getString()))throw new AssertionError("spreadsheet clipboard: "+Clipboard.getSystemClipboard().getString());
                table.getSelectionModel().clearSelection();var img=stage.getScene().snapshot(null);var out=new BufferedImage((int)img.getWidth(),(int)img.getHeight(),BufferedImage.TYPE_INT_RGB);for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,img.getPixelReader().getArgb(x,y));ImageIO.write(out,"png",Path.of(System.getProperty("jw.office.screen")).toFile());
                System.out.println("PASS spreadsheet preview layout and clipboard");stage.close();Platform.exit();
            }catch(Throwable t){t.printStackTrace();System.exit(1);}});delay.play();
        }catch(Throwable t){t.printStackTrace();System.exit(1);}
    }
    public static void main(String[] args){launch(args);}
}
