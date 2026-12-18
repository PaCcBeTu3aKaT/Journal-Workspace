package workspace;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Slider;
import javafx.scene.input.*;
/** Snap on each drag event, not only on mouse release. Keyboard uses native tick navigation. */
final class DiscreteSlider extends Slider {
 DiscreteSlider(int min,int max,int value){super(min,max,value);setMajorTickUnit(1);setMinorTickCount(0);setBlockIncrement(1);setSnapToTicks(true);setShowTickMarks(true);setShowTickLabels(true);setPrefWidth(300);valueProperty().addListener((o,a,b)->{double v=Math.round(b.doubleValue());if(v!=b.doubleValue())setValue(v);});addEventFilter(MouseEvent.MOUSE_PRESSED,this::snap);addEventFilter(MouseEvent.MOUSE_DRAGGED,this::snap);addEventFilter(MouseEvent.MOUSE_RELEASED,e->{if(isValueChanging()){setValueChanging(false);e.consume();}});}
 private void snap(MouseEvent event){if(event.getButton()!=MouseButton.PRIMARY&&!event.isPrimaryButtonDown())return;Node track=lookup(".track");if(track==null)return;Bounds bounds=track.localToScreen(track.getBoundsInLocal());if(bounds==null||bounds.getWidth()<=0)return;double f=Math.max(0,Math.min(1,(event.getScreenX()-bounds.getMinX())/bounds.getWidth()));requestFocus();setValueChanging(true);adjustValue(Math.round(getMin()+(getMax()-getMin())*f));event.consume();}
}
