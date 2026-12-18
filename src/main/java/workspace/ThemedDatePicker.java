package workspace;
import javafx.scene.control.DatePicker;
import javafx.scene.layout.StackPane;
import javafx.scene.Node;
import java.time.LocalDate;
/** Native DatePicker keyboard behavior, workspace icon in its existing arrow button. */
final class ThemedDatePicker extends DatePicker {
 ThemedDatePicker(LocalDate date){super(date);getStyleClass().add("jw-date-picker");skinProperty().addListener((o,a,b)->javafx.application.Platform.runLater(this::installIcon));}
 private void installIcon(){Node n=lookup(".arrow-button");if(n instanceof StackPane p){Node arrow=p.lookup(".arrow");if(arrow!=null){arrow.setVisible(false);arrow.setManaged(false);}Node icon=Icons.icon("calendar",16);icon.setMouseTransparent(true);p.getChildren().add(icon);}}
}
