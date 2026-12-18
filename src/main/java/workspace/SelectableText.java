package workspace;
import javafx.scene.control.*;
import javafx.scene.input.*;
/** Keep read-only content selectable; native selection, keyboard and clipboard retained. */
final class SelectableText {
 static void install(TextInputControl text){text.setFocusTraversable(true);text.setMouseTransparent(false);text.addEventFilter(MouseEvent.MOUSE_PRESSED,e->{if(e.getButton()==MouseButton.PRIMARY)text.requestFocus();});ContextMenu menu=new AnimatedContextMenu(UiComponents.menu("Копировать",text::copy),UiComponents.menu("Выделить всё",text::selectAll));menu.setOnShowing(e->menu.getItems().getFirst().setDisable(text.getSelection().getLength()==0));text.setContextMenu(menu);}
}
